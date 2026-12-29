import {
  AlertEventEntity,
  AppUpdateState,
  DeviceEntity,
  DriverAssignmentEntity,
  GeofenceDeviceStateEntity,
  GeofenceEntity,
  PositionEntity,
  TraccarAuthMode,
  TraccarConnectionConfig,
  TraccarMapType
} from '../types/viewtrack';

declare const __TRACCAR_DEFAULT_URL__: string | undefined;

export const DEFAULT_TRACCAR_URL =
  typeof __TRACCAR_DEFAULT_URL__ !== 'undefined' && __TRACCAR_DEFAULT_URL__.trim()
    ? __TRACCAR_DEFAULT_URL__.trim().replace(/\/+$/, '')
    : 'https://demo.traccar.org';
export const DEFAULT_DRIVE_UPDATE_FOLDER =
  'https://drive.google.com/drive/folders/1OeNWBQzwjBRKCNspqxiIKelrfW0-z7JT?usp=sharing';
export const UPDATE_CHECK_INTERVAL_MS = 30 * 24 * 3600_000;
export const CURRENT_VERSION_NAME = 'ViewTrack VT1';
export const CURRENT_VERSION_CODE = 1;

const KEYS = {
  CONFIG: 'viewtrack.config.v1',
  UPDATE_STATE: 'viewtrack.update_state.v1',
  DEVICES: 'viewtrack.devices.v1',
  POSITIONS: 'viewtrack.positions.v1',
  GEOFENCES: 'viewtrack.geofences.v1',
  GEOFENCE_STATES: 'viewtrack.geofence_states.v1',
  ALERTS: 'viewtrack.alerts.v1',
  DRIVERS: 'viewtrack.drivers.v1',
  SEQ: 'viewtrack.seq.v1'
};

function readJson<T>(key: string, fallback: T): T {
  try {
    const raw = localStorage.getItem(key);
    if (!raw) return fallback;
    return JSON.parse(raw) as T;
  } catch {
    return fallback;
  }
}

function writeJson<T>(key: string, value: T): void {
  try {
    localStorage.setItem(key, JSON.stringify(value));
  } catch {
    // Ignore storage quota issues gracefully
  }
}

export function nextLocalId(): number {
  const current = readJson<number>(KEYS.SEQ, 1);
  const next = current + 1;
  writeJson(KEYS.SEQ, next);
  return current;
}

export function defaultConfig(): TraccarConnectionConfig {
  return {
    serverUrl: DEFAULT_TRACCAR_URL,
    email: '',
    password: '',
    apiToken: '',
    authMode: TraccarAuthMode.EMAIL_PASSWORD,
    autoConnect: false,
    useMetricUnits: true,
    pollIntervalSeconds: 5,
    mapType: TraccarMapType.GOOGLE_HYBRID,
    darkMode: true,
    engineLockEnabled: false,
    enginePinHash: ''
  };
}

export function defaultUpdateState(): AppUpdateState {
  return {
    driveFolderInput: DEFAULT_DRIVE_UPDATE_FOLDER,
    driveApiKey: '',
    autoUpdateCheckEnabled: true,
    lastUpdateCheckMs: null,
    availableVersionNumber: null,
    availableVersionName: null,
    availableFileName: null,
    availableDownloadUrl: null,
    lastCheckMessage: null
  };
}

export const localStore = {
  getConfig(): TraccarConnectionConfig {
    const saved = readJson<Partial<TraccarConnectionConfig>>(KEYS.CONFIG, {});
    return {
      ...defaultConfig(),
      ...saved,
      serverUrl: DEFAULT_TRACCAR_URL,
      authMode: TraccarAuthMode.EMAIL_PASSWORD,
      mapType: saved.mapType && Object.values(TraccarMapType).includes(saved.mapType)
        ? saved.mapType
        : TraccarMapType.GOOGLE_HYBRID
    };
  },

  saveConfig(cfg: TraccarConnectionConfig): TraccarConnectionConfig {
    const normalized: TraccarConnectionConfig = {
      ...cfg,
      serverUrl: DEFAULT_TRACCAR_URL,
      email: cfg.email.trim(),
      pollIntervalSeconds: Math.min(60, Math.max(3, cfg.pollIntervalSeconds))
    };
    writeJson(KEYS.CONFIG, normalized);
    return normalized;
  },

  clearSessionCredentials(): TraccarConnectionConfig {
    const curr = this.getConfig();
    return this.saveConfig({
      ...curr,
      password: '',
      apiToken: '',
      autoConnect: false
    });
  },

  getUpdateState(): AppUpdateState {
    const saved = readJson<Partial<AppUpdateState>>(KEYS.UPDATE_STATE, {});
    return {
      ...defaultUpdateState(),
      ...saved,
      driveFolderInput: saved.driveFolderInput?.trim() || DEFAULT_DRIVE_UPDATE_FOLDER
    };
  },

  saveUpdateState(state: AppUpdateState): AppUpdateState {
    writeJson(KEYS.UPDATE_STATE, state);
    return state;
  },

  getDevices(): DeviceEntity[] {
    return readJson<DeviceEntity[]>(KEYS.DEVICES, []).sort((a, b) => a.name.localeCompare(b.name));
  },

  saveDevices(devices: DeviceEntity[]): DeviceEntity[] {
    const sorted = [...devices].sort((a, b) => a.name.localeCompare(b.name));
    writeJson(KEYS.DEVICES, sorted);
    return sorted;
  },

  getPositions(): PositionEntity[] {
    return readJson<PositionEntity[]>(KEYS.POSITIONS, []);
  },

  insertPositionsIgnore(incoming: PositionEntity[]): PositionEntity[] {
    const existing = this.getPositions();
    const seen = new Set(existing.map((p) => `${p.deviceId}:${p.fixTimeMs}`));
    let changed = false;
    for (const pos of incoming) {
      const key = `${pos.deviceId}:${pos.fixTimeMs}`;
      if (!seen.has(key)) {
        seen.add(key);
        existing.push({ ...pos, localId: pos.localId || nextLocalId() });
        changed = true;
      }
    }
    if (changed) {
      // Keep recent 15,000 positions max so localStorage stays well under quota
      const trimmed = existing.length > 15000 ? existing.slice(existing.length - 15000) : existing;
      writeJson(KEYS.POSITIONS, trimmed);
      return trimmed;
    }
    return existing;
  },

  pruneOldLivePositions(cutoffMs: number): void {
    const existing = this.getPositions();
    const filtered = existing.filter((p) => p.isHistoricalCache || p.fixTimeMs >= cutoffMs);
    if (filtered.length !== existing.length) {
      writeJson(KEYS.POSITIONS, filtered);
    }
  },

  getPositionsInRange(deviceId: number, fromMs: number, toMs: number): PositionEntity[] {
    return this.getPositions()
      .filter((p) => p.deviceId === deviceId && p.fixTimeMs >= fromMs && p.fixTimeMs <= toMs)
      .sort((a, b) => a.fixTimeMs - b.fixTimeMs);
  },

  getRecentTailPositions(hoursBack: number = 6): PositionEntity[] {
    const sinceMs = Date.now() - hoursBack * 3600_000;
    return this.getPositions()
      .filter((p) => p.fixTimeMs >= sinceMs)
      .sort((a, b) => a.fixTimeMs - b.fixTimeMs);
  },

  clearPositions(): void {
    writeJson(KEYS.POSITIONS, []);
  },

  getGeofences(): GeofenceEntity[] {
    return readJson<GeofenceEntity[]>(KEYS.GEOFENCES, []);
  },

  saveGeofences(zones: GeofenceEntity[]): GeofenceEntity[] {
    writeJson(KEYS.GEOFENCES, zones);
    return zones;
  },

  getGeofenceStates(): GeofenceDeviceStateEntity[] {
    return readJson<GeofenceDeviceStateEntity[]>(KEYS.GEOFENCE_STATES, []);
  },

  saveGeofenceStates(states: GeofenceDeviceStateEntity[]): void {
    writeJson(KEYS.GEOFENCE_STATES, states);
  },

  getAlerts(): AlertEventEntity[] {
    return readJson<AlertEventEntity[]>(KEYS.ALERTS, []).sort((a, b) => b.timestampMs - a.timestampMs);
  },

  insertAlert(alert: Omit<AlertEventEntity, 'id'>): AlertEventEntity[] {
    const list = this.getAlerts();
    const created: AlertEventEntity = { ...alert, id: nextLocalId() };
    const updated = [created, ...list].slice(0, 500);
    writeJson(KEYS.ALERTS, updated);
    return updated;
  },

  markAllAlertsRead(): AlertEventEntity[] {
    const updated = this.getAlerts().map((a) => (a.isRead ? a : { ...a, isRead: true }));
    writeJson(KEYS.ALERTS, updated);
    return updated;
  },

  clearAlerts(): AlertEventEntity[] {
    writeJson(KEYS.ALERTS, []);
    return [];
  },

  getDrivers(): DriverAssignmentEntity[] {
    return readJson<DriverAssignmentEntity[]>(KEYS.DRIVERS, []);
  },

  saveDrivers(drivers: DriverAssignmentEntity[]): DriverAssignmentEntity[] {
    writeJson(KEYS.DRIVERS, drivers);
    return drivers;
  }
};
