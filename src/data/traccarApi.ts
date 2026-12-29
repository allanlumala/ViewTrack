import {
  DriveReleaseFile,
  DriveUpdateCheckResult,
  TraccarDevice,
  TraccarGeofence,
  TraccarPosition,
  TraccarStopReport,
  TraccarSummaryReport,
  TraccarTripReport,
  TraccarUser,
  VehicleSymbol,
  VEHICLE_SYMBOL_META
} from '../types/viewtrack';
import {
  extractDriveFolderId,
  formatVersionName,
  parseEmbeddedFolderHtml,
  parseReleaseNumber,
  pickHighestRelease
} from '../domain/driveUpdateParser';

const CLIENT_ID_STORAGE_KEY = 'viewtrack.client_id.v1';

export function getClientId(): string {
  try {
    let id = sessionStorage.getItem(CLIENT_ID_STORAGE_KEY);
    if (!id) {
      id = `vt_${Date.now()}_${Math.random().toString(36).slice(2, 10)}`;
      sessionStorage.setItem(CLIENT_ID_STORAGE_KEY, id);
    }
    return id;
  } catch {
    return 'default';
  }
}

export class TraccarHttpError extends Error {
  status: number;
  body: string;

  constructor(status: number, body: string, message: string) {
    super(message);
    this.status = status;
    this.body = body;
  }
}

async function apiFetch<T>(
  path: string,
  options: RequestInit & { basicAuth?: string } = {}
): Promise<T> {
  const { basicAuth, headers: extraHeaders, ...rest } = options;
  const headers: Record<string, string> = {
    Accept: 'application/json',
    'x-vt-client-id': getClientId(),
    ...(extraHeaders as Record<string, string> | undefined)
  };
  if (basicAuth) {
    headers['Authorization'] = basicAuth;
  }

  const res = await fetch(`/api/traccar/${path}`, {
    ...rest,
    headers
  });

  const text = await res.text();
  if (!res.ok) {
    const cleanBody =
      text && !text.trimStart().startsWith('<') ? text.trim().slice(0, 180) : '';
    let msg: string;
    if (res.status === 401) {
      msg = 'Invalid username or password (401). Please check your credentials and try again.';
    } else if (res.status === 403) {
      msg = `Access denied (403)${cleanBody ? `: ${cleanBody}` : ''}`;
    } else if (res.status === 404) {
      msg = 'Traccar API not found at this URL (404). Check the server address.';
    } else {
      msg = `Traccar server error (${res.status})${cleanBody ? `: ${cleanBody}` : `: ${res.statusText}`}`;
    }
    throw new TraccarHttpError(res.status, cleanBody, msg);
  }

  if (!text) return undefined as T;
  return JSON.parse(text) as T;
}

export function buildBasicAuth(email: string, password: string): string {
  const bytes = new TextEncoder().encode(`${email.trim()}:${password}`);
  let bin = '';
  bytes.forEach((b) => {
    bin += String.fromCharCode(b);
  });
  return `Basic ${btoa(bin)}`;
}

export const traccarApi = {
  async createSession(email: string, password: string): Promise<TraccarUser> {
    const body = new URLSearchParams({
      email: email.trim(),
      password
    }).toString();
    return apiFetch<TraccarUser>('session', {
      method: 'POST',
      headers: {
        'Content-Type': 'application/x-www-form-urlencoded'
      },
      body
    });
  },

  async deleteSession(): Promise<void> {
    try {
      await apiFetch<void>('session', { method: 'DELETE' });
    } catch {
      // Ignore logout failure
    }
  },

  async getDevices(basicAuth?: string): Promise<TraccarDevice[]> {
    return apiFetch<TraccarDevice[]>('devices', { basicAuth });
  },

  async createDevice(
    name: string,
    uniqueId: string,
    symbol: VehicleSymbol,
    basicAuth?: string
  ): Promise<TraccarDevice> {
    return apiFetch<TraccarDevice>('devices', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      basicAuth,
      body: JSON.stringify({
        name: name.trim(),
        uniqueId: uniqueId.trim(),
        category: VEHICLE_SYMBOL_META[symbol].traccarCategory
      })
    });
  },

  async getLatestPositions(basicAuth?: string): Promise<TraccarPosition[]> {
    return apiFetch<TraccarPosition[]>('positions', { basicAuth });
  },

  async getHistoricalPositions(
    deviceId: number,
    fromIso: string,
    toIso: string,
    basicAuth?: string
  ): Promise<TraccarPosition[]> {
    const params = new URLSearchParams({
      deviceId: String(deviceId),
      from: fromIso,
      to: toIso
    });
    return apiFetch<TraccarPosition[]>(`positions?${params.toString()}`, { basicAuth });
  },

  async getRouteReport(
    deviceId: number,
    fromIso: string,
    toIso: string,
    basicAuth?: string
  ): Promise<TraccarPosition[]> {
    const params = new URLSearchParams({
      deviceId: String(deviceId),
      from: fromIso,
      to: toIso
    });
    return apiFetch<TraccarPosition[]>(`reports/route?${params.toString()}`, { basicAuth });
  },

  async getSummaryReport(
    deviceId: number,
    fromIso: string,
    toIso: string,
    basicAuth?: string
  ): Promise<TraccarSummaryReport[]> {
    const params = new URLSearchParams({
      deviceId: String(deviceId),
      from: fromIso,
      to: toIso
    });
    return apiFetch<TraccarSummaryReport[]>(`reports/summary?${params.toString()}`, { basicAuth });
  },

  async getTripsReport(
    deviceId: number,
    fromIso: string,
    toIso: string,
    basicAuth?: string
  ): Promise<TraccarTripReport[]> {
    const params = new URLSearchParams({
      deviceId: String(deviceId),
      from: fromIso,
      to: toIso
    });
    return apiFetch<TraccarTripReport[]>(`reports/trips?${params.toString()}`, { basicAuth });
  },

  async getStopsReport(
    deviceId: number,
    fromIso: string,
    toIso: string,
    basicAuth?: string
  ): Promise<TraccarStopReport[]> {
    const params = new URLSearchParams({
      deviceId: String(deviceId),
      from: fromIso,
      to: toIso
    });
    return apiFetch<TraccarStopReport[]>(`reports/stops?${params.toString()}`, { basicAuth });
  },

  async getGeofences(basicAuth?: string): Promise<TraccarGeofence[]> {
    return apiFetch<TraccarGeofence[]>('geofences', { basicAuth });
  },

  async createGeofence(
    name: string,
    description: string,
    area: string,
    basicAuth?: string
  ): Promise<TraccarGeofence> {
    return apiFetch<TraccarGeofence>('geofences', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      basicAuth,
      body: JSON.stringify({ name, description, area })
    });
  },

  async deleteGeofence(id: number, basicAuth?: string): Promise<void> {
    await apiFetch<void>(`geofences/${id}`, { method: 'DELETE', basicAuth });
  },

  async linkPermission(
    deviceId: number,
    geofenceId: number,
    basicAuth?: string
  ): Promise<void> {
    await apiFetch<void>('permissions', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      basicAuth,
      body: JSON.stringify({ deviceId, geofenceId })
    });
  },

  async sendCommand(
    deviceId: number,
    type: 'engineStop' | 'engineResume',
    basicAuth?: string
  ): Promise<void> {
    await apiFetch<unknown>('commands/send', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      basicAuth,
      body: JSON.stringify({
        deviceId,
        type,
        attributes: {}
      })
    });
  },

  openWebSocket(): WebSocket {
    const proto = window.location.protocol === 'https:' ? 'wss:' : 'ws:';
    const clientId = encodeURIComponent(getClientId());
    return new WebSocket(`${proto}//${window.location.host}/ws/traccar?clientId=${clientId}`);
  },

  async checkDriveUpdates(
    folderInput: string,
    apiKey: string,
    currentVersionName: string,
    currentVersionCode: number
  ): Promise<DriveUpdateCheckResult> {
    const folderId = extractDriveFolderId(folderInput);
    if (!folderId) {
      throw new Error('Enter a valid Google Drive folder link or folder ID first.');
    }

    const currentReleaseNumber =
      parseReleaseNumber(currentVersionName) ?? Math.max(1, currentVersionCode);
    const normalizedCurrentName = formatVersionName(currentReleaseNumber);

    const params = new URLSearchParams({ folderId });
    if (apiKey.trim()) params.set('apiKey', apiKey.trim());

    const res = await fetch(`/api/drive-check?${params.toString()}`);
    const payload = (await res.json()) as {
      mode?: 'api' | 'html';
      files?: DriveReleaseFile[];
      html?: string;
      error?: string;
    };

    if (!res.ok) {
      throw new Error(payload.error || 'Unable to search Google Drive for updates.');
    }

    const files: DriveReleaseFile[] =
      payload.mode === 'api'
        ? payload.files || []
        : parseEmbeddedFolderHtml(payload.html || '');

    const versionedReleasesCount = files.filter(
      (f) => parseReleaseNumber(f.name) !== null
    ).length;
    const highestRelease = pickHighestRelease(files);
    const isUpdateAvailable =
      highestRelease !== null && highestRelease.versionNumber > currentReleaseNumber;

    return {
      currentVersionName: normalizedCurrentName,
      currentVersionNumber: currentReleaseNumber,
      checkedAtMs: Date.now(),
      totalFilesFound: files.length,
      versionedReleasesCount,
      highestRelease,
      isUpdateAvailable
    };
  }
};
