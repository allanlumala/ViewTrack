import React, {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useRef,
  useState
} from 'react';
import {
  ALERT_EVENT_LABELS,
  AlertEventEntity,
  AlertEventType,
  AppUpdateState,
  ConnectionStatus,
  DeviceEntity,
  DriverAssignmentEntity,
  GeofenceDraftUi,
  GeofenceEntity,
  MapLatLng,
  MovementState,
  PlaybackUiState,
  PositionEntity,
  ReportRangePreset,
  ReportsUiState,
  ROUTE_TIME_PRESETS,
  RouteTimePreset,
  StoredSubscriptionData,
  SubscriptionUiState,
  TraccarAuthMode,
  TraccarConnectionConfig,
  TraccarDevice,
  TraccarEvent,
  TraccarGeofence,
  TraccarMapType,
  TraccarPosition,
  TraccarSocketPayload,
  TraccarSummaryReport,
  TrackedVehicleUi,
  VEHICLE_SYMBOL_META,
  VehicleSymbol
} from '../types/viewtrack';
import {
  CURRENT_VERSION_CODE,
  CURRENT_VERSION_NAME,
  DEFAULT_TRACCAR_URL,
  localStore,
  nextLocalId,
  UPDATE_CHECK_INTERVAL_MS
} from '../data/localStore';
import { buildBasicAuth, traccarApi, TraccarHttpError } from '../data/traccarApi';
import { checkSubscriptionStatus } from '../data/subscriptionApi';
import { subscriptionStorage } from '../data/subscriptionStorage';
import {
  computeMovementState,
  formatCircleWkt,
  formatDurationShort,
  formatIsoUtc,
  haversineDistanceMeters,
  isMoving,
  isPointInsideGeofence,
  knotsToKmh,
  knotsToMph,
  parseIsoTimestamp,
  parseWktGeofence,
  reportRangeToTimeWindow,
  serializePolygonPoints,
  vehicleSymbolFromCategory
} from '../domain/trackingMath';
import { hashPin, isValidPinFormat, verifyPin } from '../domain/securityPin';
import { extractDriveFolderId, parseReleaseNumber } from '../domain/driveUpdateParser';

interface ViewTrackContextValue {
  config: TraccarConnectionConfig;
  updateState: AppUpdateState;
  isCheckingUpdates: boolean;
  connectionStatus: ConnectionStatus;
  lastSyncTimeMs: number | null;
  vehicles: TrackedVehicleUi[];
  geofences: GeofenceEntity[];
  alerts: AlertEventEntity[];
  unreadAlertCount: number;
  selectedDeviceId: number | null;
  playbackState: PlaybackUiState;
  geofenceDraft: GeofenceDraftUi;
  feedbackBanner: string | null;
  commandBusyDeviceId: number | null;
  isAuthBusy: boolean;
  isCheckingAutoLogin: boolean;
  authError: string | null;
  showLoginPage: boolean;
  cameraFocusEvent: MapLatLng | null;
  reportsState: ReportsUiState;
  currentReleaseNumber: number;
  subscriptionUi: SubscriptionUiState;

  clearFeedbackBanner: () => void;
  clearAuthError: () => void;
  selectDevice: (deviceId: number | null) => void;
  consumeCameraFocus: () => void;
  focusOnLatLng: (latLng: MapLatLng) => void;

  connect: (newConfig: TraccarConnectionConfig) => Promise<void>;
  disconnect: () => Promise<void>;
  recheckSubscription: () => Promise<void>;
  syncNow: () => Promise<void>;
  addDevice: (name: string, uniqueId: string, symbol: VehicleSymbol) => Promise<void>;
  sendEngineCommand: (device: DeviceEntity, cutEngine: boolean) => Promise<void>;

  startGeofencePlacement: (initialCenter: MapLatLng | null) => void;
  updateGeofenceDraftCenter: (center: MapLatLng) => void;
  updateGeofenceDraftRadius: (radiusMeters: number) => void;
  cancelGeofencePlacement: () => void;
  saveGeofence: (params: {
    name: string;
    description: string;
    lat: number;
    lng: number;
    radiusMeters: number;
    alertOnEnter: boolean;
    alertOnExit: boolean;
    assignedDeviceId: number | null;
    syncToServer: boolean;
  }) => Promise<void>;
  toggleGeofence: (geofence: GeofenceEntity) => void;
  deleteGeofence: (geofence: GeofenceEntity) => Promise<void>;

  openPlaybackForDevice: (deviceId: number | null, preset?: RouteTimePreset) => void;
  loadPlaybackRoute: (
    deviceId: number,
    fromMs: number,
    toMs: number,
    preset?: RouteTimePreset
  ) => Promise<void>;
  togglePlaybackPlayPause: () => void;
  seekPlayback: (index: number) => void;
  cyclePlaybackSpeed: () => void;
  exitPlaybackMode: () => void;

  markAlertsRead: () => void;
  clearAlerts: () => void;

  setUseMetricUnits: (metric: boolean) => void;
  setPollIntervalSeconds: (seconds: number) => void;
  setMapType: (mapType: TraccarMapType) => void;
  setDarkMode: (enabled: boolean) => void;
  setEngineLockEnabled: (enabled: boolean) => void;
  saveEnginePin: (pin: string) => Promise<{ ok: boolean; error?: string }>;
  clearEnginePin: () => void;
  verifyEnginePin: (pin: string) => Promise<boolean>;

  saveDriverAssignment: (deviceId: number, name: string, phone: string) => void;
  removeDriverAssignment: (deviceId: number) => void;

  loadReportsForDevice: (deviceId?: number | null, preset?: ReportRangePreset) => Promise<void>;
  openTripPlayback: (deviceId: number, startTimeIso?: string | null, endTimeIso?: string | null) => void;

  clearLocalCache: () => void;
  saveDriveUpdateSettings: (folderInput: string, apiKey: string) => boolean;
  setAutoUpdateCheckEnabled: (enabled: boolean) => void;
  checkForUpdatesNow: () => Promise<void>;
  saveAndCheckForUpdates: (folderInput: string, apiKey: string) => Promise<void>;
}

const ViewTrackContext = createContext<ViewTrackContextValue | null>(null);

function humanizeEventType(raw: string): string {
  const spaced = raw.replace(/([a-z])([A-Z])/g, '$1 $2').trim();
  return spaced.charAt(0).toUpperCase() + spaced.slice(1);
}

function sendBrowserNotification(title: string, body: string) {
  if (typeof Notification !== 'undefined' && Notification.permission === 'granted') {
    try {
      new Notification(title, { body, icon: '/viewtrack-logo.jpg' });
    } catch {
      // Ignore browser notification exceptions
    }
  }
}

const SUBSCRIPTION_CHECK_INTERVAL_MS = 7 * 24 * 60 * 60 * 1000;
const SUBSCRIPTION_RATE_LIMIT_RETRY_MS = 60_000;

function evaluateStoredSubscription(saved: StoredSubscriptionData, nowMs: number) {
  const clockUntrustworthy = !saved.admin && nowMs < saved.lastCheckLocalMs;
  const effectiveNowMs = nowMs + saved.clockOffsetMs;
  const remainingMs = saved.admin ? Number.MAX_SAFE_INTEGER : saved.exp - effectiveNowMs;
  const isActive = saved.admin || (saved.status === 'active' && remainingMs > 0);
  const expiredByTimer = !saved.admin && (!isActive || remainingMs <= 0);
  const due7Days = !saved.admin && nowMs - saved.lastCheckLocalMs >= SUBSCRIPTION_CHECK_INTERVAL_MS;
  return {
    clockUntrustworthy,
    remainingMs,
    expiredByTimer,
    due7Days
  };
}

export const ViewTrackProvider: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const [config, setConfig] = useState<TraccarConnectionConfig>(() => localStore.getConfig());
  const [updateState, setUpdateState] = useState<AppUpdateState>(() => localStore.getUpdateState());
  const [devices, setDevices] = useState<DeviceEntity[]>(() => localStore.getDevices());
  const [positionsTick, setPositionsTick] = useState(0);
  const [geofences, setGeofences] = useState<GeofenceEntity[]>(() => localStore.getGeofences());
  const [alerts, setAlerts] = useState<AlertEventEntity[]>(() => localStore.getAlerts());
  const [drivers, setDrivers] = useState<DriverAssignmentEntity[]>(() => localStore.getDrivers());
  const [tickerNowMs, setTickerNowMs] = useState(() => Date.now());

  const [connectionStatus, setConnectionStatus] = useState<ConnectionStatus>({ status: 'disconnected' });
  const [lastSyncTimeMs, setLastSyncTimeMs] = useState<number | null>(null);
  const [selectedDeviceId, setSelectedDeviceId] = useState<number | null>(null);
  const [playbackState, setPlaybackState] = useState<PlaybackUiState>({
    isActive: false,
    deviceId: null,
    preset: RouteTimePreset.LAST_6H,
    fromMs: Date.now() - ROUTE_TIME_PRESETS[RouteTimePreset.LAST_6H].durationMs,
    toMs: Date.now(),
    points: [],
    currentIndex: 0,
    isPlaying: false,
    speedMultiplier: 2,
    isLoading: false,
    errorMessage: null
  });
  const [geofenceDraft, setGeofenceDraft] = useState<GeofenceDraftUi>({
    isPlacingOnMap: false,
    center: null,
    radiusMeters: 350
  });
  const [feedbackBanner, setFeedbackBanner] = useState<string | null>(null);
  const [commandBusyDeviceId, setCommandBusyDeviceId] = useState<number | null>(null);
  const [isAuthBusy, setIsAuthBusy] = useState(false);
  const [isCheckingAutoLogin, setIsCheckingAutoLogin] = useState(false);
  const [authError, setAuthError] = useState<string | null>(null);
  const [showLoginPage, setShowLoginPage] = useState(true);
  const [cameraFocusEvent, setCameraFocusEvent] = useState<MapLatLng | null>(null);
  const [isCheckingUpdates, setIsCheckingUpdates] = useState(false);
  const [reportsState, setReportsState] = useState<ReportsUiState>({
    selectedDeviceId: null,
    rangePreset: ReportRangePreset.TODAY,
    isLoading: false,
    errorMessage: null,
    summary: null,
    trips: [],
    stops: [],
    lastLoadedMs: null,
    isOfflineFallback: false
  });
  const [subscriptionUi, setSubscriptionUi] = useState<SubscriptionUiState>({
    phase: 'none',
    data: null,
    remainingMs: null,
    isChecking: false,
    clockUntrustworthy: false
  });

  // Mutable refs for live session/polling/socket
  const isConnectedRef = useRef(false);
  const basicAuthRef = useRef<string | undefined>(undefined);
  const subscriptionBasicAuthRef = useRef<string | undefined>(undefined);
  const accountEmailRef = useRef<string>('');
  const subscriptionDataRef = useRef<StoredSubscriptionData | null>(null);
  const subscriptionPhaseRef = useRef<SubscriptionUiState['phase']>('none');
  const subscriptionCheckInFlightRef = useRef<Promise<boolean> | null>(null);
  const rateLimitRetryTimerRef = useRef<number | null>(null);
  const lastForegroundCheckMsRef = useRef<number>(0);
  const userLabelRef = useRef<string>('');
  const hasInitialSyncRef = useRef(false);
  const dedupeMapRef = useRef<Map<string, number>>(new Map());
  const socketRef = useRef<WebSocket | null>(null);
  const reconnectTimerRef = useRef<number | null>(null);
  const pollTimerRef = useRef<number | null>(null);
  const configRef = useRef(config);
  configRef.current = config;
  subscriptionPhaseRef.current = subscriptionUi.phase;

  // Apply dark/light class to documentElement whenever config.darkMode changes
  useEffect(() => {
    const root = document.documentElement;
    if (config.darkMode) {
      root.classList.add('dark');
    } else {
      root.classList.remove('dark');
    }
  }, [config.darkMode]);

  // 15-second movement-duration ticker
  useEffect(() => {
    const id = window.setInterval(() => setTickerNowMs(Date.now()), 15_000);
    return () => window.clearInterval(id);
  }, []);

  const markDedupe = useCallback((key: string) => {
    dedupeMapRef.current.set(key, Date.now());
  }, []);

  const shouldEmitEvent = useCallback((key: string, cooldownMs: number): boolean => {
    const now = Date.now();
    const prev = dedupeMapRef.current.get(key);
    if (prev !== undefined && now - prev < cooldownMs) return false;
    dedupeMapRef.current.set(key, now);
    if (dedupeMapRef.current.size > 300) {
      const cutoff = now - 120_000;
      for (const [k, ts] of dedupeMapRef.current.entries()) {
        if (ts < cutoff) dedupeMapRef.current.delete(k);
      }
    }
    return true;
  }, []);

  const emitRealtimeAlert = useCallback(
    (alert: Omit<AlertEventEntity, 'id'>, notifyTitle?: string) => {
      const updated = localStore.insertAlert(alert);
      setAlerts(updated);
      setFeedbackBanner(`${ALERT_EVENT_LABELS[alert.eventType]}: ${alert.message}`);
      if (notifyTitle) {
        sendBrowserNotification(notifyTitle, alert.message);
      }
    },
    []
  );

  const evaluateLocalGeofences = useCallback(
    (device: DeviceEntity) => {
      const activeZones = localStore.getGeofences().filter((g) => g.isEnabled);
      const states = localStore.getGeofenceStates();
      const now = Date.now();
      let statesChanged = false;

      for (const zone of activeZones) {
        if (zone.assignedDeviceId !== null && zone.assignedDeviceId !== device.id) continue;
        const isInsideNow = isPointInsideGeofence(device.latitude, device.longitude, zone);
        const prevIdx = states.findIndex(
          (s) => s.deviceId === device.id && s.geofenceId === zone.id
        );
        const prev = prevIdx >= 0 ? states[prevIdx] : null;

        if (!prev) {
          states.push({
            deviceId: device.id,
            geofenceId: zone.id,
            isInside: isInsideNow,
            lastTransitionMs: now
          });
          statesChanged = true;
        } else if (prev.isInside !== isInsideNow) {
          states[prevIdx] = {
            deviceId: device.id,
            geofenceId: zone.id,
            isInside: isInsideNow,
            lastTransitionMs: now
          };
          statesChanged = true;

          const shouldNotify =
            (isInsideNow && zone.alertOnEnter) || (!isInsideNow && zone.alertOnExit);
          if (shouldNotify) {
            const eventType = isInsideNow
              ? AlertEventType.GEOFENCE_ENTER
              : AlertEventType.GEOFENCE_EXIT;
            const msg = isInsideNow
              ? `${device.name} entered ${zone.name}`
              : `${device.name} left ${zone.name}`;
            emitRealtimeAlert(
              {
                deviceId: device.id,
                deviceName: device.name,
                geofenceId: zone.id,
                geofenceName: zone.name,
                eventType,
                message: msg,
                latitude: device.latitude,
                longitude: device.longitude,
                timestampMs: now,
                isRead: false
              },
              `${ALERT_EVENT_LABELS[eventType]}: ${zone.name}`
            );
          }
        }
      }

      if (statesChanged) {
        localStore.saveGeofenceStates(states);
      }
    },
    [emitRealtimeAlert]
  );

  const mergeRemoteGeofences = useCallback(
    (remoteList: TraccarGeofence[], reportLiveChanges: boolean) => {
      const now = Date.now();
      const remoteIds = new Set(remoteList.map((r) => r.id));
      let currentZones = localStore.getGeofences();
      let currentStates = localStore.getGeofenceStates();

      const removedLocalRemote = currentZones.filter(
        (z) => z.remoteId !== null && !remoteIds.has(z.remoteId)
      );
      if (removedLocalRemote.length > 0) {
        const removedIds = new Set(removedLocalRemote.map((z) => z.id));
        currentZones = currentZones.filter((z) => !removedIds.has(z.id));
        currentStates = currentStates.filter((s) => !removedIds.has(s.geofenceId));
        localStore.saveGeofenceStates(currentStates);
        if (reportLiveChanges) {
          for (const local of removedLocalRemote) {
            emitRealtimeAlert({
              deviceId: local.assignedDeviceId ?? 0,
              deviceName: 'Traccar Geofences',
              geofenceId: local.id,
              geofenceName: local.name,
              eventType: AlertEventType.SERVER_EVENT,
              message: `Geofence '${local.name}' was deleted on Traccar`,
              latitude: local.centerLat,
              longitude: local.centerLng,
              timestampMs: now,
              isRead: false
            });
          }
        }
      }

      for (const remote of remoteList) {
        if (!remote.area) continue;
        const parsed = parseWktGeofence(remote.area);
        if (!parsed) continue;
        const existingIdx = currentZones.findIndex((z) => z.remoteId === remote.id);
        const existing = existingIdx >= 0 ? currentZones[existingIdx] : null;
        const zoneName = remote.name || `Zone #${remote.id}`;

        let centerLat = 0;
        let centerLng = 0;
        let radius = 200;
        let polyJson: string | null = null;

        if (parsed.type === 'circle') {
          centerLat = parsed.centerLat;
          centerLng = parsed.centerLng;
          radius = parsed.radiusMeters;
        } else {
          centerLat =
            parsed.points.reduce((acc, p) => acc + p.lat, 0) / parsed.points.length;
          centerLng =
            parsed.points.reduce((acc, p) => acc + p.lng, 0) / parsed.points.length;
          polyJson = serializePolygonPoints(parsed.points);
        }

        const entity: GeofenceEntity = {
          id: existing?.id ?? nextLocalId(),
          remoteId: remote.id,
          name: zoneName,
          description: remote.description || '',
          areaWkt: remote.area,
          centerLat,
          centerLng,
          radiusMeters: radius,
          polygonPointsJson: polyJson,
          alertOnEnter: existing?.alertOnEnter ?? true,
          alertOnExit: existing?.alertOnExit ?? true,
          isEnabled: existing?.isEnabled ?? true,
          assignedDeviceId: existing?.assignedDeviceId ?? null
        };

        if (existingIdx >= 0) {
          currentZones[existingIdx] = entity;
        } else {
          currentZones.push(entity);
        }

        if (reportLiveChanges) {
          if (!existing) {
            emitRealtimeAlert({
              deviceId: 0,
              deviceName: 'Traccar Geofences',
              geofenceId: null,
              geofenceName: zoneName,
              eventType: AlertEventType.SERVER_EVENT,
              message: `Geofence '${zoneName}' was added on Traccar`,
              latitude: centerLat,
              longitude: centerLng,
              timestampMs: now,
              isRead: false
            });
          } else if (existing.name !== zoneName || existing.areaWkt !== remote.area) {
            emitRealtimeAlert({
              deviceId: existing.assignedDeviceId ?? 0,
              deviceName: 'Traccar Geofences',
              geofenceId: existing.id,
              geofenceName: zoneName,
              eventType: AlertEventType.SERVER_EVENT,
              message: `Geofence '${zoneName}' was updated on Traccar`,
              latitude: centerLat,
              longitude: centerLng,
              timestampMs: now,
              isRead: false
            });
          }
        }
      }

      const saved = localStore.saveGeofences(currentZones);
      setGeofences(saved);
    },
    [emitRealtimeAlert]
  );

  const mergeDevicesAndPositions = useCallback(
    (
      remoteDevices: TraccarDevice[],
      remotePositions: TraccarPosition[],
      reportLiveChanges: boolean
    ) => {
      const existingDevices = localStore.getDevices();
      const existingMap = new Map(existingDevices.map((d) => [d.id, d]));
      const posByDevice = new Map(remotePositions.map((p) => [p.deviceId, p]));

      const newPositions: PositionEntity[] = remotePositions.map((pos) => {
        const fixMs =
          parseIsoTimestamp(pos.fixTime) ??
          parseIsoTimestamp(pos.deviceTime) ??
          parseIsoTimestamp(pos.serverTime) ??
          Date.now();
        const motionAttr = typeof pos.attributes?.motion === 'boolean' ? pos.attributes.motion : false;
        const ignitionAttr =
          typeof pos.attributes?.ignition === 'boolean' ? pos.attributes.ignition : null;
        return {
          localId: 0,
          traccarId: pos.id ?? 0,
          deviceId: pos.deviceId,
          latitude: pos.latitude,
          longitude: pos.longitude,
          speedKnots: pos.speed ?? 0,
          course: pos.course ?? 0,
          altitude: pos.altitude ?? 0,
          fixTimeMs: fixMs,
          motion: motionAttr,
          ignition: ignitionAttr,
          isHistoricalCache: false
        };
      });

      if (newPositions.length > 0) {
        localStore.insertPositionsIgnore(newPositions);
        setPositionsTick((t) => t + 1);
      }

      const remoteDeviceMap = new Map(remoteDevices.map((d) => [d.id, d]));
      const targetDeviceIds = Array.from(
        new Set([...remoteDevices.map((d) => d.id), ...posByDevice.keys()])
      );
      const now = Date.now();
      const allPositions = localStore.getPositions();

      for (const deviceId of targetDeviceIds) {
        const existing = existingMap.get(deviceId);
        const remote = remoteDeviceMap.get(deviceId);
        const pos = posByDevice.get(deviceId);

        const name =
          (remote?.name && remote.name.trim()) || existing?.name || `Device #${deviceId}`;
        const uniqueId =
          (remote?.uniqueId && remote.uniqueId.trim()) || existing?.uniqueId || String(deviceId);
        const status = remote?.status ?? existing?.status ?? 'online';
        const category = remote?.category ?? existing?.category ?? null;
        const symbol = vehicleSymbolFromCategory(category);

        const lat = pos?.latitude ?? existing?.latitude ?? 0;
        const lng = pos?.longitude ?? existing?.longitude ?? 0;
        const speedKnots = pos?.speed ?? existing?.speedKnots ?? 0;
        const course = pos?.course ?? existing?.course ?? 0;
        const altitude = pos?.altitude ?? existing?.altitude ?? 0;
        const motionAttr =
          typeof pos?.attributes?.motion === 'boolean' ? pos.attributes.motion : undefined;
        const ignitionAttr =
          typeof pos?.attributes?.ignition === 'boolean'
            ? pos.attributes.ignition
            : existing?.ignition ?? null;
        const batteryAttr =
          typeof pos?.attributes?.batteryLevel === 'number'
            ? pos.attributes.batteryLevel
            : existing?.batteryLevel ?? null;
        const blockedAttr =
          typeof pos?.attributes?.blocked === 'boolean' ? pos.attributes.blocked : undefined;
        const address = pos?.address ?? existing?.address ?? null;

        const fixMs =
          (pos
            ? parseIsoTimestamp(pos.fixTime) ??
              parseIsoTimestamp(pos.deviceTime) ??
              parseIsoTimestamp(pos.serverTime)
            : null) ??
          parseIsoTimestamp(remote?.lastUpdate) ??
          existing?.lastUpdateMs ??
          now;

        const currentlyMoving = isMoving(speedKnots, motionAttr);
        let parkedSinceMs: number | null = null;
        if (!currentlyMoving) {
          if (existing?.parkedSinceMs) {
            parkedSinceMs = existing.parkedSinceMs;
          } else {
            const devHist = allPositions
              .filter((p) => p.deviceId === deviceId)
              .sort((a, b) => b.fixTimeMs - a.fixTimeMs)
              .slice(0, 40);
            const lastMoving = devHist.find((p) => isMoving(p.speedKnots, p.motion));
            parkedSinceMs = lastMoving?.fixTimeMs ?? devHist[devHist.length - 1]?.fixTimeMs ?? fixMs;
          }
        }

        const updated: DeviceEntity = {
          id: deviceId,
          name,
          uniqueId,
          status,
          category,
          vehicleSymbol: symbol,
          lastUpdateMs: fixMs,
          latitude: lat,
          longitude: lng,
          speedKnots,
          course,
          altitude,
          motion: currentlyMoving,
          parkedSinceMs,
          engineCut: blockedAttr ?? existing?.engineCut ?? false,
          ignition: ignitionAttr,
          batteryLevel: batteryAttr,
          address
        };
        existingMap.set(deviceId, updated);

        if (reportLiveChanges) {
          if (!existing && remote) {
            emitRealtimeAlert({
              deviceId,
              deviceName: name,
              geofenceId: null,
              geofenceName: null,
              eventType: AlertEventType.DEVICE_ADDED,
              message: `${name} was added on Traccar`,
              latitude: lat !== 0 ? lat : null,
              longitude: lng !== 0 ? lng : null,
              timestampMs: now,
              isRead: false
            });
          } else if (existing) {
            if (remote?.name?.trim() && name !== existing.name) {
              emitRealtimeAlert({
                deviceId,
                deviceName: name,
                geofenceId: null,
                geofenceName: null,
                eventType: AlertEventType.DEVICE_UPDATED,
                message: `${existing.name} was renamed to ${name}`,
                latitude: lat !== 0 ? lat : null,
                longitude: lng !== 0 ? lng : null,
                timestampMs: now,
                isRead: false
              });
            }
            if (remote && updated.vehicleSymbol !== existing.vehicleSymbol) {
              emitRealtimeAlert({
                deviceId,
                deviceName: name,
                geofenceId: null,
                geofenceName: null,
                eventType: AlertEventType.DEVICE_UPDATED,
                message: `${name} vehicle type updated to ${VEHICLE_SYMBOL_META[updated.vehicleSymbol].label}`,
                latitude: lat !== 0 ? lat : null,
                longitude: lng !== 0 ? lng : null,
                timestampMs: now,
                isRead: false
              });
            }
            if (
              remote &&
              status.toLowerCase() !== existing.status.toLowerCase() &&
              status.toLowerCase() !== 'online' &&
              status.toLowerCase() !== 'offline'
            ) {
              const statusKey = `status:${deviceId}:${status.toLowerCase()}`;
              if (shouldEmitEvent(statusKey, 15_000)) {
                emitRealtimeAlert({
                  deviceId,
                  deviceName: name,
                  geofenceId: null,
                  geofenceName: null,
                  eventType: AlertEventType.SERVER_EVENT,
                  message: `${name} status changed to ${status}`,
                  latitude: lat !== 0 ? lat : null,
                  longitude: lng !== 0 ? lng : null,
                  timestampMs: now,
                  isRead: false
                });
              }
            }
            if (blockedAttr !== undefined && blockedAttr !== existing.engineCut) {
              const engineKey = `engine:${deviceId}:${blockedAttr}`;
              if (shouldEmitEvent(engineKey, 15_000)) {
                emitRealtimeAlert({
                  deviceId,
                  deviceName: name,
                  geofenceId: null,
                  geofenceName: null,
                  eventType: blockedAttr
                    ? AlertEventType.ENGINE_CUT
                    : AlertEventType.ENGINE_START,
                  message: blockedAttr
                    ? `${name} engine cut active on Traccar`
                    : `${name} engine restored on Traccar`,
                  latitude: lat !== 0 ? lat : null,
                  longitude: lng !== 0 ? lng : null,
                  timestampMs: now,
                  isRead: false
                });
              }
            }
          }
        }

        if (pos && (lat !== 0 || lng !== 0)) {
          evaluateLocalGeofences(updated);
        }
      }

      const saved = localStore.saveDevices(Array.from(existingMap.values()));
      setDevices(saved);
    },
    [emitRealtimeAlert, evaluateLocalGeofences, shouldEmitEvent]
  );

  const handleSocketEvents = useCallback(
    (events: TraccarEvent[]) => {
      const currentDevices = localStore.getDevices();
      const currentZones = localStore.getGeofences();

      for (const ev of events) {
        const evId = ev.id ?? 0;
        if (evId > 0 && !shouldEmitEvent(`ws_ev:${evId}`, 60_000)) continue;
        const evType = (ev.type || '').trim();
        if (!evType) continue;

        const evDeviceId = ev.deviceId ?? 0;
        const device = evDeviceId > 0 ? currentDevices.find((d) => d.id === evDeviceId) : undefined;
        const devName = device?.name || (evDeviceId > 0 ? `Vehicle #${evDeviceId}` : 'Traccar');
        const ts = parseIsoTimestamp(ev.eventTime) ?? Date.now();
        const lower = evType.toLowerCase();

        if (lower === 'geofenceenter' || lower === 'geofenceexit') {
          const geofence = ev.geofenceId
            ? currentZones.find((z) => z.remoteId === ev.geofenceId)
            : undefined;
          const isEnter = lower === 'geofenceenter';
          const alertType = isEnter ? AlertEventType.GEOFENCE_ENTER : AlertEventType.GEOFENCE_EXIT;
          const zoneName = geofence?.name || `Zone #${ev.geofenceId ?? 0}`;
          const msg = isEnter ? `${devName} entered ${zoneName}` : `${devName} exited ${zoneName}`;
          emitRealtimeAlert(
            {
              deviceId: evDeviceId,
              deviceName: devName,
              geofenceId: geofence?.id ?? null,
              geofenceName: zoneName,
              eventType: alertType,
              message: msg,
              latitude: device?.latitude ?? null,
              longitude: device?.longitude ?? null,
              timestampMs: ts,
              isRead: false
            },
            ALERT_EVENT_LABELS[alertType]
          );
          continue;
        }

        if (lower === 'deviceonline' || lower === 'deviceoffline') continue;

        let notifyTitle: string | undefined;
        let message: string;
        if (lower === 'deviceunknown') {
          markDedupe(`status:${evDeviceId}:unknown`);
          message = `${devName} connection status is unknown`;
        } else if (lower === 'devicemoving') {
          message = `${devName} started moving`;
        } else if (lower === 'devicestopped') {
          message = `${devName} stopped`;
        } else if (lower === 'ignitionon') {
          message = `${devName} ignition turned ON`;
        } else if (lower === 'ignitionoff') {
          message = `${devName} ignition turned OFF`;
        } else if (lower === 'alarm') {
          const alarmName = String(ev.attributes?.alarm || '').trim() || 'general';
          notifyTitle = `Alarm: ${devName}`;
          message = `${devName} triggered ${alarmName} alarm`;
        } else if (lower === 'deviceoverspeed') {
          notifyTitle = `Overspeed: ${devName}`;
          message = `${devName} exceeded speed limit`;
        } else if (lower === 'commandresult') {
          const resultText = String(ev.attributes?.result || '').trim();
          notifyTitle = `Command Update: ${devName}`;
          message = resultText
            ? `${devName} command result: ${resultText}`
            : `${devName} command acknowledged`;
        } else if (lower === 'maintenance') {
          message = `${devName} maintenance alert`;
        } else if (lower === 'driverchanged') {
          message = `${devName} driver changed`;
        } else {
          message = `${devName}: ${humanizeEventType(evType)}`;
        }

        emitRealtimeAlert(
          {
            deviceId: evDeviceId,
            deviceName: devName,
            geofenceId: null,
            geofenceName: null,
            eventType: AlertEventType.SERVER_EVENT,
            message,
            latitude: device?.latitude && device.latitude !== 0 ? device.latitude : null,
            longitude: device?.longitude && device.longitude !== 0 ? device.longitude : null,
            timestampMs: ts,
            isRead: false
          },
          notifyTitle
        );
      }
    },
    [emitRealtimeAlert, markDedupe, shouldEmitEvent]
  );

  const syncOnceInternal = useCallback(
    async (syncGeofences: boolean) => {
      const auth = basicAuthRef.current;
      const [remoteDevices, remotePositions] = await Promise.all([
        traccarApi.getDevices(auth),
        traccarApi.getLatestPositions(auth)
      ]);
      const remoteIdSet = new Set(remoteDevices.map((d) => d.id));
      const existingBeforeSync = localStore.getDevices();
      const removedDevices = existingBeforeSync.filter((d) => !remoteIdSet.has(d.id));

      if (removedDevices.length > 0) {
        const keptDevices = existingBeforeSync.filter((d) => remoteIdSet.has(d.id));
        localStore.saveDevices(keptDevices);
        setDevices(keptDevices);
        const now = Date.now();
        for (const removed of removedDevices) {
          emitRealtimeAlert(
            {
              deviceId: removed.id,
              deviceName: removed.name,
              geofenceId: null,
              geofenceName: null,
              eventType: AlertEventType.DEVICE_REMOVED,
              message: `${removed.name} was deleted from Traccar`,
              latitude: removed.latitude !== 0 ? removed.latitude : null,
              longitude: removed.longitude !== 0 ? removed.longitude : null,
              timestampMs: now,
              isRead: false
            },
            `${ALERT_EVENT_LABELS[AlertEventType.DEVICE_REMOVED]}: ${removed.name}`
          );
        }
      }

      const reportDiffs = hasInitialSyncRef.current;
      if (syncGeofences) {
        try {
          const remoteZones = await traccarApi.getGeofences(auth);
          mergeRemoteGeofences(remoteZones, reportDiffs);
        } catch {
          // Ignore non-fatal geofence sync failure
        }
      }

      const activePositions = remotePositions.filter((p) => remoteIdSet.has(p.deviceId));
      mergeDevicesAndPositions(remoteDevices, activePositions, reportDiffs);
      hasInitialSyncRef.current = true;
      setLastSyncTimeMs(Date.now());
      localStore.pruneOldLivePositions(Date.now() - 24 * 3600_000);
    },
    [emitRealtimeAlert, mergeDevicesAndPositions, mergeRemoteGeofences]
  );

  const stopBackgroundStreams = useCallback(() => {
    if (reconnectTimerRef.current !== null) {
      window.clearTimeout(reconnectTimerRef.current);
      reconnectTimerRef.current = null;
    }
    if (pollTimerRef.current !== null) {
      window.clearInterval(pollTimerRef.current);
      pollTimerRef.current = null;
    }
    if (socketRef.current) {
      try {
        socketRef.current.close(1000, 'Client closed');
      } catch {
        // Ignore
      }
      socketRef.current = null;
    }
  }, []);

  const startBackgroundStreams = useCallback(() => {
    stopBackgroundStreams();

    const connectSocket = () => {
      if (!isConnectedRef.current) return;
      try {
        const ws = traccarApi.openWebSocket();
        socketRef.current = ws;

        ws.onmessage = (evt) => {
          try {
            const payload = JSON.parse(String(evt.data)) as TraccarSocketPayload;
            if (payload.__vtStatus === 'connected') {
              setConnectionStatus({
                status: 'connected',
                serverUrl: DEFAULT_TRACCAR_URL,
                userLabel: userLabelRef.current,
                liveSocket: true
              });
              return;
            }
            if (payload.devices?.length || payload.positions?.length) {
              mergeDevicesAndPositions(
                payload.devices || [],
                payload.positions || [],
                true
              );
              setLastSyncTimeMs(Date.now());
            }
            if (payload.events?.length) {
              handleSocketEvents(payload.events);
            }
          } catch {
            // Ignore malformed socket frames
          }
        };

        ws.onclose = () => {
          if (!isConnectedRef.current) return;
          setConnectionStatus((prev) =>
            prev.status === 'connected' ? { ...prev, liveSocket: false } : prev
          );
          reconnectTimerRef.current = window.setTimeout(connectSocket, 6_000);
        };

        ws.onerror = () => {
          try {
            ws.close();
          } catch {
            // Ignore
          }
        };
      } catch {
        if (isConnectedRef.current) {
          reconnectTimerRef.current = window.setTimeout(connectSocket, 6_000);
        }
      }
    };

    connectSocket();

    const intervalMs = Math.min(60, Math.max(3, configRef.current.pollIntervalSeconds)) * 1000;
    pollTimerRef.current = window.setInterval(() => {
      if (isConnectedRef.current) {
        syncOnceInternal(true).catch(() => {});
      }
    }, intervalMs);
  }, [handleSocketEvents, mergeDevicesAndPositions, stopBackgroundStreams, syncOnceInternal]);

  // Restart polling timer when pollIntervalSeconds changes while connected
  useEffect(() => {
    if (!isConnectedRef.current) return;
    if (pollTimerRef.current !== null) {
      window.clearInterval(pollTimerRef.current);
    }
    const intervalMs = Math.min(60, Math.max(3, config.pollIntervalSeconds)) * 1000;
    pollTimerRef.current = window.setInterval(() => {
      if (isConnectedRef.current) {
        syncOnceInternal(true).catch(() => {});
      }
    }, intervalMs);
  }, [config.pollIntervalSeconds, syncOnceInternal]);

  const clearRateLimitRetryTimer = useCallback(() => {
    if (rateLimitRetryTimerRef.current !== null) {
      window.clearTimeout(rateLimitRetryTimerRef.current);
      rateLimitRetryTimerRef.current = null;
    }
  }, []);

  const signOutInternal = useCallback(
    async (signOutMessage?: string) => {
      stopBackgroundStreams();
      clearRateLimitRetryTimer();
      subscriptionStorage.clear();
      subscriptionBasicAuthRef.current = undefined;
      accountEmailRef.current = '';
      subscriptionDataRef.current = null;
      isConnectedRef.current = false;
      basicAuthRef.current = undefined;
      hasInitialSyncRef.current = false;
      dedupeMapRef.current.clear();
      await traccarApi.deleteSession();
      setSelectedDeviceId(null);
      setPlaybackState((prev) => ({ ...prev, isActive: false, isPlaying: false }));
      setGeofenceDraft({ isPlacingOnMap: false, center: null, radiusMeters: 350 });
      setSubscriptionUi({
        phase: 'none',
        data: null,
        remainingMs: null,
        isChecking: false,
        clockUntrustworthy: false
      });
      setAuthError(signOutMessage ?? null);
      const cleared = localStore.clearSessionCredentials();
      setConfig(cleared);
      setConnectionStatus({ status: 'disconnected' });
      setShowLoginPage(true);
      setFeedbackBanner(signOutMessage ?? 'Signed out of Traccar');
    },
    [clearRateLimitRetryTimer, stopBackgroundStreams]
  );

  const runOnlineSubscriptionCheck = useCallback(
    async (opts: {
      basicAuth?: string;
      accountEmail: string;
      isBackground: boolean;
      blockingOnUnreachable: boolean;
    }): Promise<boolean> => {
      if (subscriptionCheckInFlightRef.current) {
        return subscriptionCheckInFlightRef.current;
      }

      const task = (async (): Promise<boolean> => {
        clearRateLimitRetryTimer();
        setSubscriptionUi((prev) => ({ ...prev, isChecking: true }));

        const result = await checkSubscriptionStatus(
          opts.basicAuth ?? subscriptionBasicAuthRef.current
        );

        // Abort applying result if user signed out or switched accounts mid-request
        if (!isConnectedRef.current || accountEmailRef.current !== opts.accountEmail) {
          return false;
        }

        if (result.kind === 'ok') {
          const nowLocal = Date.now();
          const stored: StoredSubscriptionData = {
            accountEmail: opts.accountEmail,
            status: result.data.status,
            plan: result.data.plan,
            exp: result.data.exp,
            admin: Boolean(result.data.admin),
            lastCheckLocalMs: nowLocal,
            clockOffsetMs: result.data.now - nowLocal,
            basicAuth: opts.basicAuth ?? subscriptionBasicAuthRef.current
          };
          await subscriptionStorage.save(stored);
          subscriptionDataRef.current = stored;

          const ev = evaluateStoredSubscription(stored, nowLocal);
          if (stored.admin || (stored.status === 'active' && ev.remainingMs > 0)) {
            setSubscriptionUi({
              phase: 'allowed',
              data: stored,
              remainingMs: stored.admin ? null : ev.remainingMs,
              isChecking: false,
              clockUntrustworthy: false
            });
            return true;
          }

          stopBackgroundStreams();
          setSubscriptionUi({
            phase: 'blocked_expired',
            data: stored,
            remainingMs: 0,
            isChecking: false,
            clockUntrustworthy: false
          });
          return false;
        }

        if (result.kind === 'unauthorized') {
          await signOutInternal('Please sign in again.');
          return false;
        }

        if (result.kind === 'rate_limited') {
          const targetEmail = opts.accountEmail;
          const targetAuth = opts.basicAuth ?? subscriptionBasicAuthRef.current;
          rateLimitRetryTimerRef.current = window.setTimeout(() => {
            if (!isConnectedRef.current || accountEmailRef.current !== targetEmail) return;
            runOnlineSubscriptionCheck({
              basicAuth: targetAuth,
              accountEmail: targetEmail,
              isBackground: true,
              blockingOnUnreachable: false
            }).catch(() => {});
          }, SUBSCRIPTION_RATE_LIMIT_RETRY_MS);

          const cached = subscriptionDataRef.current;
          if (cached && cached.accountEmail === opts.accountEmail) {
            const ev = evaluateStoredSubscription(cached, Date.now());
            if (!ev.clockUntrustworthy && !ev.expiredByTimer) {
              setSubscriptionUi({
                phase: 'allowed',
                data: cached,
                remainingMs: cached.admin ? null : ev.remainingMs,
                isChecking: false,
                clockUntrustworthy: false
              });
              return true;
            }
          }

          if (opts.blockingOnUnreachable) {
            stopBackgroundStreams();
            setSubscriptionUi((prev) => ({
              ...prev,
              phase: 'blocked_network',
              isChecking: false
            }));
          } else {
            setSubscriptionUi((prev) => ({ ...prev, isChecking: false }));
          }
          return false;
        }

        // Server unreachable (502 or network error)
        if (opts.isBackground && !opts.blockingOnUnreachable) {
          setSubscriptionUi((prev) => ({ ...prev, isChecking: false }));
          return subscriptionPhaseRef.current === 'allowed';
        }

        stopBackgroundStreams();
        setSubscriptionUi((prev) => ({
          ...prev,
          phase: 'blocked_network',
          isChecking: false
        }));
        return false;
      })().finally(() => {
        subscriptionCheckInFlightRef.current = null;
      });

      subscriptionCheckInFlightRef.current = task;
      return task;
    },
    [clearRateLimitRetryTimer, signOutInternal, stopBackgroundStreams]
  );

  const performConnect = useCallback(
    async (
      newConfig: TraccarConnectionConfig,
      isAutoLoginMount = false
    ): Promise<boolean> => {
      setIsAuthBusy(true);
      setAuthError(null);
      setConnectionStatus({ status: 'connecting' });
      stopBackgroundStreams();
      clearRateLimitRetryTimer();
      isConnectedRef.current = false;
      hasInitialSyncRef.current = false;
      dedupeMapRef.current.clear();
      basicAuthRef.current = undefined;

      try {
        const email = newConfig.email.trim();
        const emailLower = email.toLowerCase();
        const subBasicAuth = buildBasicAuth(email, newConfig.password);
        let userLabel = email || 'User';

        try {
          const user = await traccarApi.createSession(email, newConfig.password);
          userLabel =
            (user.name && user.name.trim()) ||
            (user.email && user.email.trim()) ||
            email;
        } catch (err) {
          if (err instanceof TraccarHttpError && err.status === 401) {
            throw err;
          }
          // Fallback to Basic Auth verification on /api/devices
          try {
            await traccarApi.getDevices(subBasicAuth);
            basicAuthRef.current = subBasicAuth;
          } catch (fallbackErr) {
            if (fallbackErr instanceof TraccarHttpError && fallbackErr.status === 401) {
              throw fallbackErr;
            }
            if (!isAutoLoginMount) {
              throw fallbackErr;
            }
            const offlineSub = await subscriptionStorage.load();
            if (!offlineSub || offlineSub.accountEmail !== emailLower) {
              throw fallbackErr;
            }
            const offlineEv = evaluateStoredSubscription(offlineSub, Date.now());
            if (offlineEv.clockUntrustworthy || offlineEv.expiredByTimer) {
              throw fallbackErr;
            }
            basicAuthRef.current = subBasicAuth;
          }
        }

        const savedCfg = newConfig.autoConnect
          ? localStore.saveConfig({
              ...newConfig,
              serverUrl: DEFAULT_TRACCAR_URL,
              email,
              authMode: TraccarAuthMode.EMAIL_PASSWORD
            })
          : localStore.clearSessionCredentials();

        setConfig(savedCfg);
        userLabelRef.current = userLabel;
        isConnectedRef.current = true;
        subscriptionBasicAuthRef.current = subBasicAuth;
        accountEmailRef.current = emailLower;

        setConnectionStatus({
          status: 'connected',
          serverUrl: DEFAULT_TRACCAR_URL,
          userLabel,
          liveSocket: false
        });
        setShowLoginPage(false);

        const cachedSub = await subscriptionStorage.load();
        const sameAccount = Boolean(cachedSub && cachedSub.accountEmail === emailLower);
        let allowedNow = false;
        let runQuiet7DayCheck = false;

        if (isAutoLoginMount && sameAccount && cachedSub) {
          subscriptionDataRef.current = cachedSub;
          const ev = evaluateStoredSubscription(cachedSub, Date.now());
          if (cachedSub.admin) {
            allowedNow = true;
            setSubscriptionUi({
              phase: 'allowed',
              data: cachedSub,
              remainingMs: null,
              isChecking: false,
              clockUntrustworthy: false
            });
          } else if (ev.clockUntrustworthy) {
            // Untrustworthy device clock requires online check before letting user in
            setSubscriptionUi({
              phase: 'verifying',
              data: cachedSub,
              remainingMs: null,
              isChecking: true,
              clockUntrustworthy: true
            });
            setIsAuthBusy(false);
            allowedNow = await runOnlineSubscriptionCheck({
              basicAuth: subBasicAuth,
              accountEmail: emailLower,
              isBackground: false,
              blockingOnUnreachable: true
            });
          } else if (ev.expiredByTimer) {
            // Exception (b): timer says expired — check once before blocking
            setSubscriptionUi({
              phase: 'verifying',
              data: cachedSub,
              remainingMs: 0,
              isChecking: true,
              clockUntrustworthy: false
            });
            setIsAuthBusy(false);
            allowedNow = await runOnlineSubscriptionCheck({
              basicAuth: subBasicAuth,
              accountEmail: emailLower,
              isBackground: false,
              blockingOnUnreachable: true
            });
          } else {
            // Offline timer says access is valid
            allowedNow = true;
            runQuiet7DayCheck = ev.due7Days;
            setSubscriptionUi({
              phase: 'allowed',
              data: cachedSub,
              remainingMs: ev.remainingMs,
              isChecking: false,
              clockUntrustworthy: false
            });
          }
        } else {
          // Always check right after manual login or exception (c) different account
          subscriptionDataRef.current = sameAccount ? cachedSub : null;
          setSubscriptionUi({
            phase: 'verifying',
            data: sameAccount ? cachedSub : null,
            remainingMs: null,
            isChecking: true,
            clockUntrustworthy: false
          });
          setIsAuthBusy(false);
          allowedNow = await runOnlineSubscriptionCheck({
            basicAuth: subBasicAuth,
            accountEmail: emailLower,
            isBackground: false,
            blockingOnUnreachable: true
          });
        }

        if (allowedNow && isConnectedRef.current) {
          await syncOnceInternal(true).catch(() => {});
          startBackgroundStreams();
          setFeedbackBanner(`Signed in as ${userLabel}`);

          if (runQuiet7DayCheck) {
            runOnlineSubscriptionCheck({
              basicAuth: subBasicAuth,
              accountEmail: emailLower,
              isBackground: true,
              blockingOnUnreachable: false
            }).catch(() => {});
          }
        }

        setIsAuthBusy(false);
        return true;
      } catch (err) {
        const msg = err instanceof Error ? err.message : 'Failed to connect to Traccar';
        setConnectionStatus({ status: 'error', message: msg });
        setAuthError(msg);
        setIsAuthBusy(false);
        return false;
      }
    },
    [
      clearRateLimitRetryTimer,
      runOnlineSubscriptionCheck,
      startBackgroundStreams,
      stopBackgroundStreams,
      syncOnceInternal
    ]
  );

  // Auto-login on mount if saved credentials exist
  useEffect(() => {
    const saved = localStore.getConfig();
    if (saved.autoConnect && saved.email.trim() && saved.password) {
      setIsCheckingAutoLogin(true);
      performConnect(saved, true).finally(() => setIsCheckingAutoLogin(false));
    }
    return () => {
      clearRateLimitRetryTimer();
      stopBackgroundStreams();
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  // Re-evaluate offline subscription timer on open/foreground resume and 60s tick
  useEffect(() => {
    const evaluateCurrentSubscription = async (trigger7DayCheck: boolean) => {
      if (!isConnectedRef.current || showLoginPage) return;
      if (
        subscriptionPhaseRef.current === 'blocked_expired' ||
        subscriptionPhaseRef.current === 'blocked_network' ||
        subscriptionPhaseRef.current === 'verifying'
      ) {
        return;
      }
      const saved = subscriptionDataRef.current ?? (await subscriptionStorage.load());
      if (!saved) return;
      subscriptionDataRef.current = saved;

      if (saved.admin) {
        if (subscriptionPhaseRef.current !== 'allowed') {
          setSubscriptionUi({
            phase: 'allowed',
            data: saved,
            remainingMs: null,
            isChecking: false,
            clockUntrustworthy: false
          });
        }
        return;
      }

      const ev = evaluateStoredSubscription(saved, Date.now());
      if (ev.clockUntrustworthy) {
        setSubscriptionUi((prev) => ({
          ...prev,
          phase: 'verifying',
          clockUntrustworthy: true,
          isChecking: true
        }));
        await runOnlineSubscriptionCheck({
          basicAuth: subscriptionBasicAuthRef.current ?? saved.basicAuth,
          accountEmail: saved.accountEmail,
          isBackground: false,
          blockingOnUnreachable: true
        });
        return;
      }

      if (ev.expiredByTimer) {
        // Exception (b): check once online before blocking
        const ok = await runOnlineSubscriptionCheck({
          basicAuth: subscriptionBasicAuthRef.current ?? saved.basicAuth,
          accountEmail: saved.accountEmail,
          isBackground: false,
          blockingOnUnreachable: true
        });
        if (ok && !hasInitialSyncRef.current && isConnectedRef.current) {
          syncOnceInternal(true).catch(() => {});
          startBackgroundStreams();
        }
        return;
      }

      // Access is valid offline
      setSubscriptionUi((prev) => ({
        ...prev,
        phase: 'allowed',
        data: saved,
        remainingMs: ev.remainingMs,
        clockUntrustworthy: false
      }));

      // Only trigger quiet 7-day check on app open / foreground resume
      if (trigger7DayCheck && ev.due7Days) {
        runOnlineSubscriptionCheck({
          basicAuth: subscriptionBasicAuthRef.current ?? saved.basicAuth,
          accountEmail: saved.accountEmail,
          isBackground: true,
          blockingOnUnreachable: false
        }).catch(() => {});
      }
    };

    const handleForeground = () => {
      if (document.visibilityState === 'hidden') return;
      const now = Date.now();
      if (now - lastForegroundCheckMsRef.current < 1500) return;
      lastForegroundCheckMsRef.current = now;
      evaluateCurrentSubscription(true).catch(() => {});
    };

    document.addEventListener('visibilitychange', handleForeground);
    window.addEventListener('focus', handleForeground);
    const timer = window.setInterval(() => {
      evaluateCurrentSubscription(false).catch(() => {});
    }, 60_000);

    return () => {
      document.removeEventListener('visibilitychange', handleForeground);
      window.removeEventListener('focus', handleForeground);
      window.clearInterval(timer);
    };
  }, [runOnlineSubscriptionCheck, showLoginPage, startBackgroundStreams, syncOnceInternal]);

  const recheckSubscription = useCallback(async () => {
    const email =
      accountEmailRef.current ||
      subscriptionDataRef.current?.accountEmail ||
      configRef.current.email.trim().toLowerCase();
    const auth =
      subscriptionBasicAuthRef.current ??
      subscriptionDataRef.current?.basicAuth ??
      (configRef.current.email.trim() && configRef.current.password
        ? buildBasicAuth(configRef.current.email.trim(), configRef.current.password)
        : undefined);

    if (!email || !auth) {
      await signOutInternal('Please sign in again.');
      return;
    }

    const ok = await runOnlineSubscriptionCheck({
      basicAuth: auth,
      accountEmail: email,
      isBackground: false,
      blockingOnUnreachable: true
    });

    if (ok && isConnectedRef.current && !hasInitialSyncRef.current) {
      await syncOnceInternal(true).catch(() => {});
      startBackgroundStreams();
    }
  }, [runOnlineSubscriptionCheck, signOutInternal, startBackgroundStreams, syncOnceInternal]);

  const checkForUpdatesNow = useCallback(async () => {
    if (isCheckingUpdates) return;
    setIsCheckingUpdates(true);
    try {
      const currentUpdate = localStore.getUpdateState();
      const check = await traccarApi.checkDriveUpdates(
        currentUpdate.driveFolderInput,
        currentUpdate.driveApiKey,
        CURRENT_VERSION_NAME,
        CURRENT_VERSION_CODE
      );
      const highest = check.highestRelease;
      const statusMsg =
        check.isUpdateAvailable && highest
          ? `Update ${highest.versionName} available (${highest.file.name})`
          : highest
            ? `Up to date (${check.currentVersionName}; latest on Drive is ${highest.versionName})`
            : check.totalFilesFound === 0
              ? 'No files found in the Google Drive folder'
              : `No ViewTrack VTn release files found (${check.totalFilesFound} files scanned)`;

      const nextState = localStore.saveUpdateState({
        ...currentUpdate,
        lastUpdateCheckMs: check.checkedAtMs,
        lastCheckMessage: statusMsg,
        availableVersionNumber: check.isUpdateAvailable ? highest?.versionNumber ?? null : null,
        availableVersionName: check.isUpdateAvailable ? highest?.versionName ?? null : null,
        availableFileName: check.isUpdateAvailable ? highest?.file.name ?? null : null,
        availableDownloadUrl: check.isUpdateAvailable ? highest?.file.downloadUrl ?? null : null
      });
      setUpdateState(nextState);

      if (check.isUpdateAvailable && highest) {
        emitRealtimeAlert(
          {
            deviceId: 0,
            deviceName: highest.versionName,
            geofenceId: null,
            geofenceName: null,
            eventType: AlertEventType.APP_UPDATE,
            message: `New release ${highest.versionName} (${highest.file.name}) found on Google Drive. Open Settings or install from prompt.`,
            latitude: null,
            longitude: null,
            timestampMs: check.checkedAtMs,
            isRead: false
          },
          `${highest.versionName} Available`
        );
      }

      setFeedbackBanner(
        check.isUpdateAvailable && highest
          ? `New version ${highest.versionName} found on Google Drive`
          : highest
            ? `Up to date on ${check.currentVersionName} (Drive latest: ${highest.versionName})`
            : 'No ViewTrack VTn updates found in Google Drive folder'
      );
    } catch (err) {
      const msg = err instanceof Error ? err.message : 'Could not check Google Drive for updates';
      const currentUpdate = localStore.getUpdateState();
      setUpdateState(
        localStore.saveUpdateState({
          ...currentUpdate,
          lastUpdateCheckMs: Date.now(),
          lastCheckMessage: msg
        })
      );
      setFeedbackBanner(msg);
    } finally {
      setIsCheckingUpdates(false);
    }
  }, [emitRealtimeAlert, isCheckingUpdates]);

  // Scheduled 30-day update check on startup
  useEffect(() => {
    const st = localStore.getUpdateState();
    const hasFolder = extractDriveFolderId(st.driveFolderInput) !== null;
    if (!st.autoUpdateCheckEnabled || !hasFolder) return;
    const isDue =
      st.lastUpdateCheckMs === null ||
      Date.now() - st.lastUpdateCheckMs >= UPDATE_CHECK_INTERVAL_MS;
    if (isDue) {
      checkForUpdatesNow().catch(() => {});
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const vehicles: TrackedVehicleUi[] = useMemo(() => {
    const recentPositions = localStore.getRecentTailPositions(6);
    const grouped = new Map<number, PositionEntity[]>();
    for (const p of recentPositions) {
      const arr = grouped.get(p.deviceId) || [];
      arr.push(p);
      grouped.set(p.deviceId, arr);
    }
    const driverMap = new Map(drivers.map((d) => [d.deviceId, d]));

    return devices.map((dev) => {
      const state = computeMovementState(
        dev.speedKnots,
        dev.motion,
        dev.parkedSinceMs,
        tickerNowMs
      );
      const parkedText =
        state !== MovementState.MOVING
          ? `Parked ${formatDurationShort(tickerNowMs - (dev.parkedSinceMs ?? dev.lastUpdateMs))}`
          : null;
      const speedVal = config.useMetricUnits
        ? knotsToKmh(dev.speedKnots)
        : knotsToMph(dev.speedKnots);
      const unitLabel = config.useMetricUnits ? 'km/h' : 'mph';
      const formattedSpeed = `${Math.floor(speedVal)} ${unitLabel}`;

      const rawTail: MapLatLng[] = (grouped.get(dev.id) || [])
        .filter((p) => p.latitude !== 0 || p.longitude !== 0)
        .slice(-60)
        .map((p) => ({ latitude: p.latitude, longitude: p.longitude }));

      if (dev.latitude !== 0 || dev.longitude !== 0) {
        const last = rawTail[rawTail.length - 1];
        if (!last || last.latitude !== dev.latitude || last.longitude !== dev.longitude) {
          rawTail.push({ latitude: dev.latitude, longitude: dev.longitude });
        }
      }

      const driver = driverMap.get(dev.id);
      return {
        device: dev,
        movementState: state,
        parkedDurationText: parkedText,
        formattedSpeed,
        tailPoints: rawTail,
        hasValidCoordinate: dev.latitude !== 0 || dev.longitude !== 0,
        driverName: driver?.driverName || '',
        driverPhone: driver?.driverPhone || ''
      };
    });
    // positionsTick ensures recompute when new positions arrive
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [devices, drivers, config.useMetricUnits, tickerNowMs, positionsTick]);

  // Clear stale selected/playback device if removed
  useEffect(() => {
    const activeIds = new Set(devices.map((d) => d.id));
    if (selectedDeviceId !== null && !activeIds.has(selectedDeviceId)) {
      setSelectedDeviceId(null);
    }
    if (playbackState.isActive && playbackState.deviceId !== null && !activeIds.has(playbackState.deviceId)) {
      setPlaybackState((prev) => ({ ...prev, isActive: false, isPlaying: false }));
    }
  }, [devices, selectedDeviceId, playbackState.isActive, playbackState.deviceId]);

  // Playback animation loop
  useEffect(() => {
    if (!playbackState.isActive || !playbackState.isPlaying || playbackState.points.length === 0) {
      return;
    }
    const stepDelayMs = Math.max(60, Math.floor(600 / Math.max(1, playbackState.speedMultiplier)));
    const timer = window.setInterval(() => {
      setPlaybackState((prev) => {
        if (!prev.isPlaying || prev.points.length === 0) return prev;
        const next = prev.currentIndex + 1;
        if (next >= prev.points.length) {
          return { ...prev, isPlaying: false };
        }
        return { ...prev, currentIndex: next };
      });
    }, stepDelayMs);
    return () => window.clearInterval(timer);
  }, [playbackState.isActive, playbackState.isPlaying, playbackState.speedMultiplier, playbackState.points.length]);

  const disconnect = useCallback(async () => {
    await signOutInternal();
  }, [signOutInternal]);

  const syncNow = useCallback(async () => {
    if (!isConnectedRef.current) {
      setFeedbackBanner('Not connected to Traccar');
      return;
    }
    try {
      await syncOnceInternal(true);
    } catch (err) {
      setFeedbackBanner(err instanceof Error ? err.message : 'Sync failed');
    }
  }, [syncOnceInternal]);

  const addDevice = useCallback(
    async (name: string, uniqueId: string, symbol: VehicleSymbol) => {
      if (!isConnectedRef.current) {
        setFeedbackBanner('Connect to a Traccar server first to register devices.');
        return;
      }
      try {
        const created = await traccarApi.createDevice(name, uniqueId, symbol, basicAuthRef.current);
        const entity: DeviceEntity = {
          id: created.id,
          name: created.name || name.trim(),
          uniqueId: created.uniqueId || uniqueId.trim(),
          status: created.status || 'offline',
          category: created.category ?? null,
          vehicleSymbol: symbol,
          lastUpdateMs: Date.now(),
          latitude: 0,
          longitude: 0,
          speedKnots: 0,
          course: 0,
          altitude: 0,
          motion: false,
          parkedSinceMs: Date.now(),
          engineCut: false,
          ignition: null,
          batteryLevel: null,
          address: null
        };
        const updated = localStore.saveDevices([...localStore.getDevices(), entity]);
        setDevices(updated);
        setSelectedDeviceId(entity.id);
        setFeedbackBanner(`Registered ${entity.name} on Traccar`);
      } catch (err) {
        setFeedbackBanner(err instanceof Error ? err.message : 'Could not register device');
      }
    },
    []
  );

  const sendEngineCommand = useCallback(
    async (device: DeviceEntity, cutEngine: boolean) => {
      if (!isConnectedRef.current) {
        setFeedbackBanner('Connect to Traccar server to dispatch engine commands.');
        return;
      }
      const commandType = cutEngine ? 'engineStop' : 'engineResume';
      const label = cutEngine ? 'Engine Cut' : 'Engine Start';
      setCommandBusyDeviceId(device.id);
      try {
        await traccarApi.sendCommand(device.id, commandType, basicAuthRef.current);
        markDedupe(`engine:${device.id}:${cutEngine}`);
        const updatedDevices = localStore
          .getDevices()
          .map((d) => (d.id === device.id ? { ...d, engineCut: cutEngine } : d));
        localStore.saveDevices(updatedDevices);
        setDevices(updatedDevices);
        const updatedAlerts = localStore.insertAlert({
          deviceId: device.id,
          deviceName: device.name,
          geofenceId: null,
          geofenceName: null,
          eventType: cutEngine ? AlertEventType.ENGINE_CUT : AlertEventType.ENGINE_START,
          message: `${label} (${commandType}) dispatched to ${device.name}`,
          latitude: device.latitude,
          longitude: device.longitude,
          timestampMs: Date.now(),
          isRead: false
        });
        setAlerts(updatedAlerts);
        setFeedbackBanner(`${label} command sent to ${device.name}`);
      } catch (err) {
        setFeedbackBanner(err instanceof Error ? err.message : 'Engine command failed');
      } finally {
        setCommandBusyDeviceId(null);
      }
    },
    [markDedupe]
  );

  const saveGeofence = useCallback(
    async (params: {
      name: string;
      description: string;
      lat: number;
      lng: number;
      radiusMeters: number;
      alertOnEnter: boolean;
      alertOnExit: boolean;
      assignedDeviceId: number | null;
      syncToServer: boolean;
    }) => {
      const wkt = formatCircleWkt(params.lat, params.lng, params.radiusMeters);
      let remoteId: number | null = null;
      if (params.syncToServer && isConnectedRef.current) {
        try {
          const created = await traccarApi.createGeofence(
            params.name.trim(),
            params.description.trim(),
            wkt,
            basicAuthRef.current
          );
          remoteId = created.id;
          const devicesToLink =
            params.assignedDeviceId !== null
              ? [params.assignedDeviceId]
              : localStore.getDevices().map((d) => d.id);
          await Promise.all(
            devicesToLink.map((devId) =>
              traccarApi.linkPermission(devId, created.id, basicAuthRef.current).catch(() => {})
            )
          );
        } catch {
          // Keep local geofence even if remote sync fails
        }
      }

      const entity: GeofenceEntity = {
        id: nextLocalId(),
        remoteId,
        name: params.name.trim(),
        description: params.description.trim(),
        areaWkt: wkt,
        centerLat: params.lat,
        centerLng: params.lng,
        radiusMeters: params.radiusMeters,
        polygonPointsJson: null,
        alertOnEnter: params.alertOnEnter,
        alertOnExit: params.alertOnExit,
        isEnabled: true,
        assignedDeviceId: params.assignedDeviceId
      };

      const savedZones = localStore.saveGeofences([...localStore.getGeofences(), entity]);
      setGeofences(savedZones);

      const states = localStore.getGeofenceStates();
      const now = Date.now();
      for (const dev of localStore.getDevices()) {
        if (params.assignedDeviceId !== null && params.assignedDeviceId !== dev.id) continue;
        if (dev.latitude === 0 && dev.longitude === 0) continue;
        const inside = isPointInsideGeofence(dev.latitude, dev.longitude, entity);
        states.push({
          deviceId: dev.id,
          geofenceId: entity.id,
          isInside: inside,
          lastTransitionMs: now
        });
      }
      localStore.saveGeofenceStates(states);

      setGeofenceDraft({ isPlacingOnMap: false, center: null, radiusMeters: 350 });
      setFeedbackBanner(`Geofence '${entity.name}' active (${Math.floor(entity.radiusMeters)}m)`);
      setCameraFocusEvent({ latitude: entity.centerLat, longitude: entity.centerLng });
    },
    []
  );

  const toggleGeofence = useCallback((geofence: GeofenceEntity) => {
    const updated = localStore
      .getGeofences()
      .map((z) => (z.id === geofence.id ? { ...z, isEnabled: !z.isEnabled } : z));
    localStore.saveGeofences(updated);
    setGeofences(updated);
  }, []);

  const deleteGeofence = useCallback(async (geofence: GeofenceEntity) => {
    if (isConnectedRef.current && geofence.remoteId !== null) {
      traccarApi.deleteGeofence(geofence.remoteId, basicAuthRef.current).catch(() => {});
    }
    const updatedZones = localStore.getGeofences().filter((z) => z.id !== geofence.id);
    const updatedStates = localStore.getGeofenceStates().filter((s) => s.geofenceId !== geofence.id);
    localStore.saveGeofences(updatedZones);
    localStore.saveGeofenceStates(updatedStates);
    setGeofences(updatedZones);
    setFeedbackBanner(`Deleted geofence '${geofence.name}'`);
  }, []);

  const loadPlaybackRoute = useCallback(
    async (
      deviceId: number,
      fromMs: number,
      toMs: number,
      preset: RouteTimePreset = RouteTimePreset.LAST_6H
    ) => {
      setPlaybackState((prev) => ({
        ...prev,
        isActive: true,
        deviceId,
        preset,
        fromMs,
        toMs,
        isLoading: true,
        isPlaying: false,
        errorMessage: null
      }));

      try {
        let pts: PositionEntity[] = [];
        if (isConnectedRef.current) {
          const fromIso = formatIsoUtc(fromMs);
          const toIso = formatIsoUtc(toMs);
          let remote: TraccarPosition[] = [];
          try {
            remote = await traccarApi.getRouteReport(deviceId, fromIso, toIso, basicAuthRef.current);
          } catch {
            remote = await traccarApi.getHistoricalPositions(
              deviceId,
              fromIso,
              toIso,
              basicAuthRef.current
            );
          }

          pts = remote
            .map((pos) => {
              const fixMs =
                parseIsoTimestamp(pos.fixTime) ??
                parseIsoTimestamp(pos.deviceTime) ??
                parseIsoTimestamp(pos.serverTime) ??
                fromMs;
              const motionAttr =
                typeof pos.attributes?.motion === 'boolean'
                  ? pos.attributes.motion
                  : (pos.speed ?? 0) > 1.0;
              const ignitionAttr =
                typeof pos.attributes?.ignition === 'boolean' ? pos.attributes.ignition : null;
              return {
                localId: 0,
                traccarId: pos.id ?? 0,
                deviceId: pos.deviceId,
                latitude: pos.latitude,
                longitude: pos.longitude,
                speedKnots: pos.speed ?? 0,
                course: pos.course ?? 0,
                altitude: pos.altitude ?? 0,
                fixTimeMs: fixMs,
                motion: motionAttr,
                ignition: ignitionAttr,
                isHistoricalCache: true
              };
            })
            .sort((a, b) => a.fixTimeMs - b.fixTimeMs);

          if (pts.length > 0) {
            localStore.insertPositionsIgnore(pts);
            setPositionsTick((t) => t + 1);
          }
        }

        if (pts.length === 0) {
          const cached = localStore.getPositionsInRange(deviceId, fromMs, toMs);
          if (cached.length > 0) {
            pts = cached;
          } else if (!isConnectedRef.current) {
            throw new Error(
              'No offline cached route found for this period. Connect to Traccar to download history.'
            );
          }
        }

        setPlaybackState((prev) => ({
          ...prev,
          points: pts,
          currentIndex: 0,
          isLoading: false,
          errorMessage: pts.length === 0 ? 'No GPS points recorded in this time window.' : null
        }));

        if (pts[0]) {
          setCameraFocusEvent({ latitude: pts[0].latitude, longitude: pts[0].longitude });
        }
      } catch (err) {
        setPlaybackState((prev) => ({
          ...prev,
          points: [],
          currentIndex: 0,
          isLoading: false,
          errorMessage: err instanceof Error ? err.message : 'Unable to load historical route'
        }));
      }
    },
    []
  );

  const openPlaybackForDevice = useCallback(
    (deviceId: number | null, preset: RouteTimePreset = RouteTimePreset.LAST_6H) => {
      const targetId = deviceId ?? devices[0]?.id ?? null;
      const now = Date.now();
      const from = now - ROUTE_TIME_PRESETS[preset].durationMs;
      setPlaybackState({
        isActive: true,
        deviceId: targetId,
        preset,
        fromMs: from,
        toMs: now,
        points: [],
        currentIndex: 0,
        isPlaying: false,
        speedMultiplier: 2,
        isLoading: targetId !== null,
        errorMessage: null
      });
      if (targetId !== null) {
        loadPlaybackRoute(targetId, from, now, preset);
      }
    },
    [devices, loadPlaybackRoute]
  );

  const loadReportsForDevice = useCallback(
    async (
      deviceIdArg?: number | null,
      presetArg?: ReportRangePreset
    ) => {
      const targetDeviceId =
        deviceIdArg !== undefined
          ? deviceIdArg
          : reportsState.selectedDeviceId ?? devices[0]?.id ?? null;
      const preset = presetArg ?? reportsState.rangePreset;

      if (targetDeviceId === null) {
        setReportsState((prev) => ({
          ...prev,
          selectedDeviceId: null,
          rangePreset: preset,
          isLoading: false
        }));
        return;
      }

      const [fromMs, toMs] = reportRangeToTimeWindow(preset);
      setReportsState((prev) => ({
        ...prev,
        selectedDeviceId: targetDeviceId,
        rangePreset: preset,
        isLoading: true,
        errorMessage: null
      }));

      if (isConnectedRef.current) {
        try {
          const fromIso = formatIsoUtc(fromMs);
          const toIso = formatIsoUtc(toMs);
          const auth = basicAuthRef.current;
          const [summaryArr, tripsArr, stopsArr] = await Promise.all([
            traccarApi.getSummaryReport(targetDeviceId, fromIso, toIso, auth).catch(() => []),
            traccarApi.getTripsReport(targetDeviceId, fromIso, toIso, auth).catch(() => []),
            traccarApi.getStopsReport(targetDeviceId, fromIso, toIso, auth).catch(() => [])
          ]);
          const sortedTrips = [...tripsArr].sort(
            (a, b) => (parseIsoTimestamp(b.startTime) ?? 0) - (parseIsoTimestamp(a.startTime) ?? 0)
          );
          const sortedStops = [...stopsArr].sort(
            (a, b) => (parseIsoTimestamp(b.startTime) ?? 0) - (parseIsoTimestamp(a.startTime) ?? 0)
          );

          setReportsState({
            selectedDeviceId: targetDeviceId,
            rangePreset: preset,
            isLoading: false,
            summary: summaryArr[0] ?? null,
            trips: sortedTrips,
            stops: sortedStops,
            lastLoadedMs: Date.now(),
            isOfflineFallback: false,
            errorMessage: null
          });
          return;
        } catch {
          // Fall through to cached offline calculation
        }
      }

      const cached = localStore.getPositionsInRange(targetDeviceId, fromMs, toMs);
      if (cached.length >= 2) {
        let totalDist = 0;
        let maxSpeedKnots = 0;
        let movingMs = 0;
        for (let i = 1; i < cached.length; i++) {
          const prev = cached[i - 1];
          const curr = cached[i];
          totalDist += haversineDistanceMeters(
            prev.latitude,
            prev.longitude,
            curr.latitude,
            curr.longitude
          );
          if (curr.speedKnots > maxSpeedKnots) maxSpeedKnots = curr.speedKnots;
          const dt = Math.min(10 * 60_000, Math.max(0, curr.fixTimeMs - prev.fixTimeMs));
          if (isMoving(curr.speedKnots, curr.motion)) movingMs += dt;
        }
        const avgSpeedKnots = movingMs > 0 ? totalDist / (movingMs / 1000) / 0.514444 : 0;
        const summary: TraccarSummaryReport = {
          deviceId: targetDeviceId,
          distance: totalDist,
          averageSpeed: avgSpeedKnots,
          maxSpeed: maxSpeedKnots,
          engineHours: movingMs
        };
        setReportsState({
          selectedDeviceId: targetDeviceId,
          rangePreset: preset,
          isLoading: false,
          summary,
          trips: [],
          stops: [],
          lastLoadedMs: Date.now(),
          isOfflineFallback: true,
          errorMessage: null
        });
      } else if (!isConnectedRef.current) {
        setReportsState((prev) => ({
          ...prev,
          isLoading: false,
          summary: null,
          trips: [],
          stops: [],
          errorMessage: 'Connect to Traccar to load trip, stop & summary reports.'
        }));
      } else {
        setReportsState((prev) => ({
          ...prev,
          isLoading: false,
          summary: null,
          trips: [],
          stops: [],
          lastLoadedMs: Date.now(),
          isOfflineFallback: false,
          errorMessage: null
        }));
      }
    },
    [devices, reportsState.rangePreset, reportsState.selectedDeviceId]
  );

  const unreadAlertCount = useMemo(
    () => alerts.filter((a) => !a.isRead).length,
    [alerts]
  );

  const currentReleaseNumber = useMemo(
    () => parseReleaseNumber(CURRENT_VERSION_NAME) ?? CURRENT_VERSION_CODE,
    []
  );

  const value: ViewTrackContextValue = {
    config,
    updateState,
    isCheckingUpdates,
    connectionStatus,
    lastSyncTimeMs,
    vehicles,
    geofences,
    alerts,
    unreadAlertCount,
    selectedDeviceId,
    playbackState,
    geofenceDraft,
    feedbackBanner,
    commandBusyDeviceId,
    isAuthBusy,
    isCheckingAutoLogin,
    authError,
    showLoginPage,
    cameraFocusEvent,
    reportsState,
    currentReleaseNumber,
    subscriptionUi,

    clearFeedbackBanner: () => setFeedbackBanner(null),
    clearAuthError: () => setAuthError(null),
    selectDevice: (deviceId) => {
      setSelectedDeviceId(deviceId);
      if (deviceId !== null) {
        const found = vehicles.find((v) => v.device.id === deviceId);
        if (found?.hasValidCoordinate) {
          setCameraFocusEvent({
            latitude: found.device.latitude,
            longitude: found.device.longitude
          });
        }
      }
    },
    consumeCameraFocus: () => setCameraFocusEvent(null),
    focusOnLatLng: (latLng) => setCameraFocusEvent(latLng),

    connect: async (newConfig) => {
      await performConnect(newConfig, false);
    },
    disconnect,
    recheckSubscription,
    syncNow,
    addDevice,
    sendEngineCommand,

    startGeofencePlacement: (initialCenter) => {
      setGeofenceDraft({
        isPlacingOnMap: true,
        center: initialCenter,
        radiusMeters: 350
      });
    },
    updateGeofenceDraftCenter: (center) => {
      setGeofenceDraft((prev) => ({ ...prev, center }));
    },
    updateGeofenceDraftRadius: (radiusMeters) => {
      setGeofenceDraft((prev) => ({
        ...prev,
        radiusMeters: Math.min(10_000, Math.max(50, radiusMeters))
      }));
    },
    cancelGeofencePlacement: () => {
      setGeofenceDraft({ isPlacingOnMap: false, center: null, radiusMeters: 350 });
    },
    saveGeofence,
    toggleGeofence,
    deleteGeofence,

    openPlaybackForDevice,
    loadPlaybackRoute,
    togglePlaybackPlayPause: () => {
      setPlaybackState((prev) => {
        if (prev.points.length === 0) return prev;
        if (prev.isPlaying) return { ...prev, isPlaying: false };
        const startIdx = prev.currentIndex >= prev.points.length - 1 ? 0 : prev.currentIndex;
        return { ...prev, currentIndex: startIdx, isPlaying: true };
      });
    },
    seekPlayback: (index) => {
      setPlaybackState((prev) => {
        const maxIdx = Math.max(0, prev.points.length - 1);
        return { ...prev, currentIndex: Math.min(maxIdx, Math.max(0, index)) };
      });
    },
    cyclePlaybackSpeed: () => {
      const speeds = [1, 2, 5, 10];
      setPlaybackState((prev) => {
        const idx = speeds.indexOf(prev.speedMultiplier);
        const next = speeds[(idx + 1) % speeds.length];
        return { ...prev, speedMultiplier: next };
      });
    },
    exitPlaybackMode: () => {
      setPlaybackState((prev) => ({ ...prev, isActive: false, isPlaying: false }));
    },

    markAlertsRead: () => {
      setAlerts(localStore.markAllAlertsRead());
    },
    clearAlerts: () => {
      setAlerts(localStore.clearAlerts());
    },

    setUseMetricUnits: (metric) => {
      setConfig((prev) => localStore.saveConfig({ ...prev, useMetricUnits: metric }));
    },
    setPollIntervalSeconds: (seconds) => {
      setConfig((prev) => localStore.saveConfig({ ...prev, pollIntervalSeconds: seconds }));
    },
    setMapType: (mapType) => {
      setConfig((prev) => localStore.saveConfig({ ...prev, mapType }));
    },
    setDarkMode: (enabled) => {
      setConfig((prev) => localStore.saveConfig({ ...prev, darkMode: enabled }));
    },
    setEngineLockEnabled: (enabled) => {
      setConfig((prev) => localStore.saveConfig({ ...prev, engineLockEnabled: enabled }));
      setFeedbackBanner(
        enabled
          ? 'Security lock enabled for engine commands'
          : 'Security lock disabled for engine commands'
      );
    },
    saveEnginePin: async (pin) => {
      const clean = pin.trim();
      if (!isValidPinFormat(clean)) {
        return { ok: false, error: 'PIN must be 4 to 6 digits.' };
      }
      const hashed = await hashPin(clean);
      setConfig((prev) =>
        localStore.saveConfig({ ...prev, enginePinHash: hashed, engineLockEnabled: true })
      );
      setFeedbackBanner('Engine control PIN saved');
      return { ok: true };
    },
    clearEnginePin: () => {
      setConfig((prev) => localStore.saveConfig({ ...prev, enginePinHash: '' }));
      setFeedbackBanner('Custom engine PIN removed');
    },
    verifyEnginePin: async (pin) => {
      const hash = configRef.current.enginePinHash;
      if (!hash) return false;
      return verifyPin(pin.trim(), hash);
    },

    saveDriverAssignment: (deviceId, name, phone) => {
      const cleanName = name.trim();
      const cleanPhone = phone.trim();
      const current = localStore.getDrivers().filter((d) => d.deviceId !== deviceId);
      if (cleanName || cleanPhone) {
        current.push({ deviceId, driverName: cleanName, driverPhone: cleanPhone });
      }
      setDrivers(localStore.saveDrivers(current));
      setFeedbackBanner(
        !cleanName && !cleanPhone ? 'Driver unassigned' : 'Driver details saved'
      );
    },
    removeDriverAssignment: (deviceId) => {
      const current = localStore.getDrivers().filter((d) => d.deviceId !== deviceId);
      setDrivers(localStore.saveDrivers(current));
      setFeedbackBanner('Driver removed from vehicle');
    },

    loadReportsForDevice,
    openTripPlayback: (deviceId, startTimeIso, endTimeIso) => {
      const fromMs = parseIsoTimestamp(startTimeIso) ?? Date.now() - 6 * 3600_000;
      const toMs = parseIsoTimestamp(endTimeIso) ?? fromMs + 3600_000;
      loadPlaybackRoute(deviceId, fromMs, toMs, RouteTimePreset.LAST_24H);
    },

    clearLocalCache: () => {
      localStore.clearPositions();
      setAlerts(localStore.clearAlerts());
      setPositionsTick((t) => t + 1);
      setFeedbackBanner('Local position and alert cache cleared');
    },

    saveDriveUpdateSettings: (folderInput, apiKey) => {
      const trimmed = folderInput.trim();
      if (trimmed && !extractDriveFolderId(trimmed)) {
        setFeedbackBanner('Could not find a Google Drive folder ID in that link.');
        return false;
      }
      const next = localStore.saveUpdateState({
        ...localStore.getUpdateState(),
        driveFolderInput: trimmed,
        driveApiKey: apiKey.trim()
      });
      setUpdateState(next);
      setFeedbackBanner(
        trimmed ? 'Google Drive update folder saved' : 'Google Drive update folder cleared'
      );
      return true;
    },
    setAutoUpdateCheckEnabled: (enabled) => {
      const next = localStore.saveUpdateState({
        ...localStore.getUpdateState(),
        autoUpdateCheckEnabled: enabled
      });
      setUpdateState(next);
      setFeedbackBanner(
        enabled
          ? '30-day automatic Drive update checks enabled'
          : 'Automatic Drive update checks paused'
      );
    },
    checkForUpdatesNow,
    saveAndCheckForUpdates: async (folderInput, apiKey) => {
      const trimmed = folderInput.trim();
      if (trimmed && !extractDriveFolderId(trimmed)) {
        setFeedbackBanner('Could not find a Google Drive folder ID in that link.');
        return;
      }
      const next = localStore.saveUpdateState({
        ...localStore.getUpdateState(),
        driveFolderInput: trimmed,
        driveApiKey: apiKey.trim()
      });
      setUpdateState(next);
      await checkForUpdatesNow();
    }
  };

  return <ViewTrackContext.Provider value={value}>{children}</ViewTrackContext.Provider>;
};

export function useViewTrack(): ViewTrackContextValue {
  const ctx = useContext(ViewTrackContext);
  if (!ctx) throw new Error('useViewTrack must be used inside ViewTrackProvider');
  return ctx;
}
