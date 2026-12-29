import {
  GeofenceEntity,
  MovementState,
  ParsedGeofenceArea,
  ParsedPolygonPoint,
  ReportRangePreset,
  VehicleSymbol
} from '../types/viewtrack';

export const FIFTEEN_MINUTES_MS = 15 * 60 * 1000;
const MOVING_SPEED_KNOTS_THRESHOLD = 1.0;
const EARTH_RADIUS_METERS = 6_371_000.0;

export function vehicleSymbolFromCategory(category?: string | null): VehicleSymbol {
  const normalized = category?.trim().toLowerCase();
  if (normalized === 'motorcycle' || normalized === 'scooter' || normalized === 'bicycle' || normalized === 'bike') {
    return VehicleSymbol.MOTORCYCLE;
  }
  if (
    normalized === 'van' ||
    normalized === 'minivan' ||
    normalized === 'bus' ||
    normalized === 'truck' ||
    normalized === 'pickup' ||
    normalized === 'camper'
  ) {
    return VehicleSymbol.MINIVAN;
  }
  return VehicleSymbol.CAR;
}

export function knotsToKmh(knots: number): number {
  return knots * 1.852;
}

export function knotsToMph(knots: number): number {
  return knots * 1.15078;
}

export function isMoving(speedKnots: number, motionAttr?: boolean | null): boolean {
  return speedKnots > MOVING_SPEED_KNOTS_THRESHOLD || (motionAttr === true && speedKnots > 0.35);
}

export function computeMovementState(
  speedKnots: number,
  motionAttr: boolean | null | undefined,
  parkedSinceMs: number | null | undefined,
  referenceTimeMs: number = Date.now()
): MovementState {
  if (isMoving(speedKnots, motionAttr)) {
    return MovementState.MOVING;
  }
  const effectiveParkedSince = parkedSinceMs ?? referenceTimeMs;
  const parkedDuration = Math.max(0, referenceTimeMs - effectiveParkedSince);
  return parkedDuration <= FIFTEEN_MINUTES_MS
    ? MovementState.PARKED_UNDER_15M
    : MovementState.PARKED_OVER_15M;
}

export function formatDurationShort(durationMs: number): string {
  const totalMinutes = Math.max(0, Math.floor(durationMs / 60_000));
  const hours = Math.floor(totalMinutes / 60);
  const minutes = totalMinutes % 60;
  if (totalMinutes < 1) return '<1m';
  if (hours === 0) return `${minutes}m`;
  if (hours < 24) return `${hours}h ${minutes}m`;
  return `${Math.floor(hours / 24)}d ${hours % 24}h`;
}

export function haversineDistanceMeters(
  lat1: number,
  lng1: number,
  lat2: number,
  lng2: number
): number {
  const toRad = (deg: number) => (deg * Math.PI) / 180;
  const dLat = toRad(lat2 - lat1);
  const dLng = toRad(lng2 - lng1);
  const a =
    Math.sin(dLat / 2) * Math.sin(dLat / 2) +
    Math.cos(toRad(lat1)) * Math.cos(toRad(lat2)) * Math.sin(dLng / 2) * Math.sin(dLng / 2);
  const c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
  return EARTH_RADIUS_METERS * c;
}

export function isPointInPolygon(lat: number, lng: number, polygon: ParsedPolygonPoint[]): boolean {
  if (polygon.length < 3) return false;
  let inside = false;
  let j = polygon.length - 1;
  for (let i = 0; i < polygon.length; i++) {
    const xi = polygon[i].lat;
    const yi = polygon[i].lng;
    const xj = polygon[j].lat;
    const yj = polygon[j].lng;
    const denom = yj - yi !== 0 ? yj - yi : 1e-12;
    const intersect = yi > lng !== yj > lng && lat < ((xj - xi) * (lng - yi)) / denom + xi;
    if (intersect) inside = !inside;
    j = i;
  }
  return inside;
}

export function deserializePolygonPoints(raw: string): ParsedPolygonPoint[] {
  return raw
    .split(';')
    .map((entry) => {
      const parts = entry.split(',');
      if (parts.length !== 2) return null;
      const lat = Number(parts[0]);
      const lng = Number(parts[1]);
      if (!Number.isFinite(lat) || !Number.isFinite(lng)) return null;
      return { lat, lng };
    })
    .filter((pt): pt is ParsedPolygonPoint => pt !== null);
}

export function serializePolygonPoints(points: ParsedPolygonPoint[]): string {
  return points.map((pt) => `${pt.lat},${pt.lng}`).join(';');
}

export function isPointInsideGeofence(lat: number, lng: number, geofence: GeofenceEntity): boolean {
  if (geofence.polygonPointsJson) {
    const pts = deserializePolygonPoints(geofence.polygonPointsJson);
    if (pts.length >= 3) {
      return isPointInPolygon(lat, lng, pts);
    }
  }
  const dist = haversineDistanceMeters(lat, lng, geofence.centerLat, geofence.centerLng);
  return dist <= geofence.radiusMeters;
}

export function formatCircleWkt(lat: number, lng: number, radiusMeters: number): string {
  return `CIRCLE (${lat.toFixed(6)} ${lng.toFixed(6)}, ${radiusMeters.toFixed(1)})`;
}

export function parseWktGeofence(wkt: string): ParsedGeofenceArea | null {
  const trimmed = wkt.trim();
  if (/^CIRCLE/i.test(trimmed)) {
    const open = trimmed.indexOf('(');
    const close = trimmed.lastIndexOf(')');
    if (open < 0 || close <= open) return null;
    const inner = trimmed.slice(open + 1, close);
    const parts = inner.split(',');
    if (parts.length !== 2) return null;
    const coords = parts[0].trim().split(/\s+/);
    const radius = Number(parts[1].trim());
    if (coords.length >= 2 && Number.isFinite(radius)) {
      const lat = Number(coords[0]);
      const lng = Number(coords[1]);
      if (Number.isFinite(lat) && Number.isFinite(lng)) {
        return { type: 'circle', centerLat: lat, centerLng: lng, radiusMeters: radius };
      }
    }
  } else if (/^POLYGON/i.test(trimmed)) {
    const open = trimmed.indexOf('((');
    const close = trimmed.lastIndexOf('))');
    if (open < 0 || close <= open) return null;
    const inner = trimmed.slice(open + 2, close);
    const pts: ParsedPolygonPoint[] = [];
    for (const pair of inner.split(',')) {
      const nums = pair.trim().split(/\s+/);
      if (nums.length >= 2) {
        const lat = Number(nums[0]);
        const lng = Number(nums[1]);
        if (Number.isFinite(lat) && Number.isFinite(lng)) {
          pts.push({ lat, lng });
        }
      }
    }
    if (pts.length >= 3) {
      return { type: 'polygon', points: pts };
    }
  }
  return null;
}

export function parseIsoTimestamp(iso?: string | null): number | null {
  if (!iso || !iso.trim()) return null;
  const trimmed = iso.trim();
  const normalized = trimmed.includes('T') ? trimmed : trimmed.replace(' ', 'T') + 'Z';
  const ms = Date.parse(normalized);
  return Number.isFinite(ms) ? ms : null;
}

export function formatIsoUtc(timestampMs: number): string {
  return new Date(timestampMs).toISOString().replace(/\.\d{3}Z$/, 'Z');
}

export function formatLocalTime(timestampMs: number): string {
  const date = new Date(timestampMs);
  const formatter = new Intl.DateTimeFormat('en-US', {
    timeZone: 'Africa/Nairobi',
    month: 'short',
    day: '2-digit',
    hour: 'numeric',
    minute: '2-digit',
    second: '2-digit',
    hour12: true
  });
  return `${formatter.format(date)} EAT`;
}

export function formatShortClock(timestampMs: number): string {
  const date = new Date(timestampMs);
  const formatter = new Intl.DateTimeFormat('en-US', {
    timeZone: 'Africa/Nairobi',
    hour: 'numeric',
    minute: '2-digit',
    second: '2-digit',
    hour12: true
  });
  return `${formatter.format(date)} EAT`;
}

export function reportRangeToTimeWindow(
  preset: ReportRangePreset,
  nowMs: number = Date.now()
): [number, number] {
  // Africa/Nairobi is UTC+3 year-round (no DST)
  const eatOffsetMs = 3 * 3600_000;
  const eatNow = new Date(nowMs + eatOffsetMs);
  const startOfTodayEatUtcMs =
    Date.UTC(eatNow.getUTCFullYear(), eatNow.getUTCMonth(), eatNow.getUTCDate()) - eatOffsetMs;

  switch (preset) {
    case ReportRangePreset.TODAY:
      return [startOfTodayEatUtcMs, nowMs];
    case ReportRangePreset.YESTERDAY:
      return [startOfTodayEatUtcMs - 24 * 3600_000, startOfTodayEatUtcMs - 1];
    case ReportRangePreset.LAST_7D:
      return [nowMs - 7 * 24 * 3600_000, nowMs];
    case ReportRangePreset.LAST_30D:
      return [nowMs - 30 * 24 * 3600_000, nowMs];
  }
}
