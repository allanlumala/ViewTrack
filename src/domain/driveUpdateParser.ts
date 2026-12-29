import { DriveReleaseCandidate, DriveReleaseFile } from '../types/viewtrack';

const VERSION_REGEX = /(?:^|[^a-z0-9])VT(\d+)(?=[^0-9]|$)/gi;
const FOLDER_PATH_REGEX = /\/folders\/([a-zA-Z0-9_-]{8,})/;
const QUERY_ID_REGEX = /[?&]id=([a-zA-Z0-9_-]{8,})/;
const RAW_ID_REGEX = /^[a-zA-Z0-9_-]{15,}$/;

export function parseReleaseNumber(name?: string | null): number | null {
  if (!name || !name.trim()) return null;
  let max: number | null = null;
  for (const match of name.matchAll(VERSION_REGEX)) {
    const num = Number.parseInt(match[1] || '', 10);
    if (Number.isFinite(num) && num > 0) {
      max = max === null ? num : Math.max(max, num);
    }
  }
  return max;
}

export function formatVersionName(versionNumber: number): string {
  return `ViewTrack VT${Math.max(1, versionNumber)}`;
}

export function extractDriveFolderId(input?: string | null): string | null {
  const trimmed = (input || '').trim();
  if (!trimmed) return null;
  const folderMatch = trimmed.match(FOLDER_PATH_REGEX);
  if (folderMatch?.[1]) return folderMatch[1];
  const queryMatch = trimmed.match(QUERY_ID_REGEX);
  if (queryMatch?.[1]) return queryMatch[1];
  if (RAW_ID_REGEX.test(trimmed)) return trimmed;
  return null;
}

export function buildDirectDownloadUrl(fileId: string): string {
  return `https://drive.google.com/uc?export=download&id=${fileId}`;
}

export function buildViewUrl(fileId: string): string {
  return `https://drive.google.com/file/d/${fileId}/view`;
}

function cleanHtmlText(raw: string): string {
  return raw
    .replace(/<[^>]+>/g, ' ')
    .replace(/&amp;/g, '&')
    .replace(/&lt;/g, '<')
    .replace(/&gt;/g, '>')
    .replace(/&quot;/g, '"')
    .replace(/&#39;/g, "'")
    .replace(/&nbsp;/g, ' ')
    .replace(/\s+/g, ' ')
    .trim();
}

export function parseEmbeddedFolderHtml(html: string): DriveReleaseFile[] {
  if (!html || !html.trim()) return [];
  const found = new Map<string, DriveReleaseFile>();

  const entryRegex = /\bid="entry-([a-zA-Z0-9_-]+)"/gi;
  const flipTitleRegex = /class="[^"]*flip-entry-title[^"]*"[^>]*>([\s\S]*?)<\/div>/i;
  const entryMatches = Array.from(html.matchAll(entryRegex));

  for (let i = 0; i < entryMatches.length; i++) {
    const match = entryMatches[i];
    const fileId = (match[1] || '').trim();
    const startIdx = match.index ?? 0;
    const nextIdx = entryMatches[i + 1]?.index ?? html.length;
    const slice = html.slice(startIdx, Math.min(nextIdx, startIdx + 4000));
    const titleMatch = slice.match(flipTitleRegex);
    const cleanName = titleMatch?.[1] ? cleanHtmlText(titleMatch[1]) : '';
    if (fileId && cleanName) {
      found.set(fileId, {
        id: fileId,
        name: cleanName,
        downloadUrl: buildDirectDownloadUrl(fileId),
        viewUrl: buildViewUrl(fileId)
      });
    }
  }

  if (found.size === 0) {
    const fileAnchorRegex = /<a[^>]*href="[^"]*?\/file\/d\/([a-zA-Z0-9_-]+)[^"]*"[^>]*>([\s\S]*?)<\/a>/gi;
    for (const match of html.matchAll(fileAnchorRegex)) {
      const fileId = (match[1] || '').trim();
      const cleanName = cleanHtmlText(match[2] || '');
      if (fileId && cleanName && !found.has(fileId)) {
        found.set(fileId, {
          id: fileId,
          name: cleanName,
          downloadUrl: buildDirectDownloadUrl(fileId),
          viewUrl: buildViewUrl(fileId)
        });
      }
    }
  }

  return Array.from(found.values());
}

export function pickHighestRelease(files: DriveReleaseFile[]): DriveReleaseCandidate | null {
  const candidates: DriveReleaseCandidate[] = [];
  for (const file of files) {
    const num = parseReleaseNumber(file.name);
    if (num !== null) {
      candidates.push({
        file,
        versionNumber: num,
        versionName: formatVersionName(num)
      });
    }
  }
  candidates.sort((a, b) => {
    if (b.versionNumber !== a.versionNumber) return b.versionNumber - a.versionNumber;
    const aApk = a.file.name.toLowerCase().endsWith('.apk') ? 1 : 0;
    const bApk = b.file.name.toLowerCase().endsWith('.apk') ? 1 : 0;
    return bApk - aApk;
  });
  return candidates[0] ?? null;
}
