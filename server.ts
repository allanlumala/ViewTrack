import express from 'express';
import fs from 'node:fs';
import http from 'node:http';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { WebSocketServer, WebSocket } from 'ws';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);

const IS_PROD = process.env.NODE_ENV === 'production';

function resolvePort(): number {
  const argIdx = process.argv.indexOf('--port');
  if (argIdx >= 0 && process.argv[argIdx + 1]) {
    const parsed = Number(process.argv[argIdx + 1]);
    if (Number.isFinite(parsed) && parsed > 0) return parsed;
  }
  if (!IS_PROD) {
    return Number(process.env.DEFAULT_APP_PORT || 3000);
  }
  return Number(process.env.PORT || 3000);
}

const PORT = resolvePort();
const TRACCAR_BASE_URL = (
  process.env.TRACCAR_DEFAULT_URL?.trim() || 'https://demo.traccar.org'
).replace(/\/+$/, '');
const VIEWTRACK_API = 'https://go.viewtrack.workers.dev';
const HMR_DISABLED = process.env.DISABLE_HMR === 'true' || process.env.DISABLE_HMR === '1';

// Per-client session store mapping x-vt-client-id -> Cookie header + optional Basic auth
const clientSessions = new Map<string, { cookieHeader: string; basicAuth?: string }>();

function mergeSetCookies(existingCookieHeader: string, setCookieHeaders: string[]): string {
  const jar = new Map<string, string>();
  if (existingCookieHeader) {
    for (const part of existingCookieHeader.split(';')) {
      const trimmed = part.trim();
      if (!trimmed) continue;
      const eq = trimmed.indexOf('=');
      if (eq > 0) {
        jar.set(trimmed.slice(0, eq).trim(), trimmed.slice(eq + 1).trim());
      }
    }
  }
  for (const raw of setCookieHeaders) {
    const firstPart = raw.split(';')[0]?.trim();
    if (!firstPart) continue;
    const eq = firstPart.indexOf('=');
    if (eq > 0) {
      jar.set(firstPart.slice(0, eq).trim(), firstPart.slice(eq + 1).trim());
    }
  }
  return Array.from(jar.entries())
    .map(([k, v]) => `${k}=${v}`)
    .join('; ');
}

function getSetCookieArray(headers: Headers): string[] {
  const anyHeaders = headers as unknown as { getSetCookie?: () => string[] };
  if (typeof anyHeaders.getSetCookie === 'function') {
    return anyHeaders.getSetCookie();
  }
  const single = headers.get('set-cookie');
  return single ? [single] : [];
}

async function startServer() {
  const app = express();
  const server = http.createServer(app);

  app.get('/api/health', (_req, res) => {
    res.json({ status: 'ok' });
  });

  const resolveApkFile = (): { filePath: string; sizeBytes: number } | null => {
    const candidates = [
      path.resolve(__dirname, 'public', 'viewtrack.apk'),
      path.resolve(__dirname, 'dist', 'viewtrack.apk')
    ];
    for (const candidate of candidates) {
      try {
        const stat = fs.statSync(candidate);
        if (stat.isFile()) {
          return { filePath: candidate, sizeBytes: stat.size };
        }
      } catch {
        // File does not exist at this candidate path
      }
    }
    return null;
  };

  app.get('/api/apk-status', (_req, res) => {
    const apk = resolveApkFile();
    res.json({
      available: Boolean(apk),
      fileName: 'viewtrack.apk',
      sizeBytes: apk ? apk.sizeBytes : null,
      downloadUrl: '/viewtrack.apk'
    });
  });

  app.get('/viewtrack.apk', (_req, res) => {
    const apk = resolveApkFile();
    if (!apk) {
      res.status(404).json({
        error: 'APK file not uploaded yet. Place viewtrack.apk in the public/ folder and republish.'
      });
      return;
    }
    res.setHeader('Content-Type', 'application/vnd.android.package-archive');
    res.setHeader('Content-Disposition', 'attachment; filename="viewtrack.apk"');
    res.sendFile(apk.filePath);
  });

  // Raw body capture for proxying form-urlencoded and JSON cleanly
  app.use(
    '/api/traccar',
    express.raw({
      type: '*/*',
      limit: '2mb'
    })
  );

  app.all('/api/traccar/*', async (req, res) => {
    try {
      const pathNoQuery = req.originalUrl.split('?')[0] || '';
      const subPath = pathNoQuery.replace(/^\/api\/traccar\/?/, '');
      const queryIndex = req.originalUrl.indexOf('?');
      const queryString = queryIndex >= 0 ? req.originalUrl.slice(queryIndex) : '';
      const targetUrl = `${TRACCAR_BASE_URL}/api/${subPath}${queryString}`;

      const clientId = String(req.headers['x-vt-client-id'] || 'default');
      const session = clientSessions.get(clientId) || { cookieHeader: '' };

      const forwardHeaders: Record<string, string> = {
        Accept: 'application/json'
      };
      if (req.headers['content-type']) {
        forwardHeaders['Content-Type'] = String(req.headers['content-type']);
      }
      if (req.headers['authorization']) {
        forwardHeaders['Authorization'] = String(req.headers['authorization']);
        session.basicAuth = String(req.headers['authorization']);
      } else if (session.cookieHeader) {
        forwardHeaders['Cookie'] = session.cookieHeader;
      } else if (session.basicAuth && !subPath.startsWith('session') && !subPath.startsWith('server')) {
        forwardHeaders['Authorization'] = session.basicAuth;
      }

      const method = req.method.toUpperCase();
      const hasBody = !['GET', 'HEAD'].includes(method) && Buffer.isBuffer(req.body) && req.body.length > 0;

      const upstream = await fetch(targetUrl, {
        method,
        headers: forwardHeaders,
        body: hasBody ? new Uint8Array(req.body) : undefined,
        redirect: 'follow'
      });

      const setCookies = getSetCookieArray(upstream.headers);
      if (setCookies.length > 0) {
        session.cookieHeader = mergeSetCookies(session.cookieHeader, setCookies);
        clientSessions.set(clientId, session);
      } else if (req.headers['authorization']) {
        clientSessions.set(clientId, session);
      }

      if (method === 'DELETE' && subPath === 'session') {
        clientSessions.delete(clientId);
      }

      const text = await upstream.text();
      const contentType = upstream.headers.get('content-type') || 'application/json';
      res.status(upstream.status).set('Content-Type', contentType).send(text);
    } catch (err) {
      const message = err instanceof Error ? err.message : 'Traccar proxy connection error';
      res.status(502).json({ error: message });
    }
  });

  app.get('/api/subscription/check', async (req, res) => {
    try {
      const clientId = String(req.headers['x-vt-client-id'] || 'default');
      const session = clientSessions.get(clientId);
      const headerAuth = req.headers['authorization'] ? String(req.headers['authorization']) : '';
      const authHeader = headerAuth || session?.basicAuth || '';

      if (!authHeader || !authHeader.startsWith('Basic ')) {
        res.status(401).json({ error: 'Authentication required' });
        return;
      }

      if (headerAuth) {
        const nextSession = session || { cookieHeader: '' };
        nextSession.basicAuth = headerAuth;
        clientSessions.set(clientId, nextSession);
      }

      const upstream = await fetch(`${VIEWTRACK_API}/vt/check`, {
        method: 'GET',
        headers: {
          Accept: 'application/json',
          Authorization: authHeader
        },
        signal: AbortSignal.timeout(12_000)
      });

      const text = await upstream.text();
      const contentType = upstream.headers.get('content-type') || 'application/json';
      res.status(upstream.status).set('Content-Type', contentType).send(text);
    } catch (err) {
      const message = err instanceof Error ? err.message : 'Subscription server unreachable';
      res.status(502).json({ error: message });
    }
  });

  app.get('/api/drive-check', async (req, res) => {
    try {
      const folderId = String(req.query.folderId || '').trim();
      const apiKey = String(req.query.apiKey || '').trim();
      if (!/^[a-zA-Z0-9_-]{8,}$/.test(folderId)) {
        res.status(400).json({ error: 'Invalid Google Drive folder ID.' });
        return;
      }

      if (apiKey) {
        const params = new URLSearchParams({
          q: `'${folderId}' in parents and trashed = false`,
          fields: 'files(id,name,mimeType,webContentLink,webViewLink)',
          pageSize: '100',
          supportsAllDrives: 'true',
          includeItemsFromAllDrives: 'true',
          key: apiKey
        });
        const upstream = await fetch(`https://www.googleapis.com/drive/v3/files?${params.toString()}`, {
          headers: { Accept: 'application/json' }
        });
        if (!upstream.ok) {
          res.status(upstream.status).json({
            error: `Google Drive API error (${upstream.status}). Verify the folder ID and API key.`
          });
          return;
        }
        const data = (await upstream.json()) as {
          files?: Array<{
            id: string;
            name: string;
            mimeType?: string;
            webContentLink?: string;
            webViewLink?: string;
          }>;
        };
        const files = (data.files || [])
          .filter((item) => item.mimeType !== 'application/vnd.google-apps.folder')
          .map((item) => ({
            id: item.id,
            name: item.name,
            downloadUrl: item.webContentLink || `https://drive.google.com/uc?export=download&id=${item.id}`,
            viewUrl: item.webViewLink || `https://drive.google.com/file/d/${item.id}/view`
          }));
        res.json({ mode: 'api', files });
        return;
      }

      const url = `https://drive.google.com/embeddedfolderview?id=${encodeURIComponent(folderId)}#list`;
      const upstream = await fetch(url, {
        headers: {
          'User-Agent':
            'Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/125.0.0.0 Mobile Safari/537.36'
        },
        redirect: 'follow'
      });

      const body = await upstream.text();
      if (upstream.url.includes('accounts.google.com') || body.includes('ServiceLogin')) {
        res.status(403).json({
          error: "Google Drive folder is private. Share it as 'Anyone with the link' or add a Drive API key."
        });
        return;
      }
      if (!upstream.ok) {
        res.status(upstream.status).json({
          error: `Could not access Google Drive folder (HTTP ${upstream.status}).`
        });
        return;
      }
      res.json({ mode: 'html', html: body });
    } catch (err) {
      const message = err instanceof Error ? err.message : 'Unable to check Google Drive for updates.';
      res.status(502).json({ error: message });
    }
  });

  // WebSocket proxy for Traccar live socket
  const wss = new WebSocketServer({ noServer: true });
  server.on('upgrade', (request, socket, head) => {
    const reqUrl = new URL(request.url || '/', `http://${request.headers.host || 'localhost'}`);
    if (reqUrl.pathname !== '/ws/traccar') {
      if (HMR_DISABLED) {
        socket.destroy();
      }
      return;
    }
    wss.handleUpgrade(request, socket, head, (clientWs) => {
      const clientId = reqUrl.searchParams.get('clientId') || 'default';
      const session = clientSessions.get(clientId);

      const wsBase = TRACCAR_BASE_URL.replace(/^https:\/\//i, 'wss://').replace(/^http:\/\//i, 'ws://');
      const headers: Record<string, string> = {};
      if (session?.cookieHeader) {
        headers['Cookie'] = session.cookieHeader;
      } else if (session?.basicAuth) {
        headers['Authorization'] = session.basicAuth;
      }

      const upstreamWs = new WebSocket(`${wsBase}/api/socket`, { headers });

      upstreamWs.on('open', () => {
        if (clientWs.readyState === WebSocket.OPEN) {
          clientWs.send(JSON.stringify({ __vtStatus: 'connected' }));
        }
      });

      upstreamWs.on('message', (data) => {
        if (clientWs.readyState === WebSocket.OPEN) {
          clientWs.send(data.toString());
        }
      });

      upstreamWs.on('close', (_code, reason) => {
        if (clientWs.readyState === WebSocket.OPEN) {
          clientWs.close(1000, reason.toString() || 'Upstream closed');
        }
      });

      upstreamWs.on('error', () => {
        if (clientWs.readyState === WebSocket.OPEN) {
          clientWs.close(1011, 'Upstream socket error');
        }
      });

      clientWs.on('close', () => {
        if (upstreamWs.readyState === WebSocket.OPEN || upstreamWs.readyState === WebSocket.CONNECTING) {
          upstreamWs.close();
        }
      });
    });
  });

  if (IS_PROD) {
    const distDir = path.resolve(__dirname, 'dist');
    app.use(express.static(distDir));
    app.get('*', (_req, res) => {
      res.sendFile(path.join(distDir, 'index.html'));
    });
  } else {
    const { createServer: createViteServer } = await import('vite');
    const vite = await createViteServer({
      server: {
        middlewareMode: true,
        hmr: HMR_DISABLED ? false : { server }
      },
      appType: 'spa'
    });
    app.use(vite.middlewares);
  }

  server.listen(PORT, '0.0.0.0', () => {
    console.log(`ViewTrack server listening on http://0.0.0.0:${PORT}`);
  });
}

startServer();
