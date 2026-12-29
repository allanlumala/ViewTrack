export enum TraccarAuthMode {
  EMAIL_PASSWORD = 'EMAIL_PASSWORD',
  API_TOKEN = 'API_TOKEN'
}

export enum TraccarMapType {
  GOOGLE_HYBRID = 'GOOGLE_HYBRID',
  GOOGLE_STREETS = 'GOOGLE_STREETS',
  GOOGLE_SATELLITE = 'GOOGLE_SATELLITE',
  OSM = 'OSM',
  HYBRID = 'HYBRID'
}

export const MAP_TYPE_META: Record<TraccarMapType, { label: string; subtitle: string }> = {
  [TraccarMapType.GOOGLE_HYBRID]: {
    label: 'Google Hybrid',
    subtitle: 'Google satellite imagery with roads & labels'
  },
  [TraccarMapType.GOOGLE_STREETS]: {
    label: 'Google Streets',
    subtitle: 'Google street map & places'
  },
  [TraccarMapType.GOOGLE_SATELLITE]: {
    label: 'Google Satellite',
    subtitle: 'Google aerial satellite imagery'
  },
  [TraccarMapType.OSM]: {
    label: 'OpenStreetMap',
    subtitle: 'Traccar default street map'
  },
  [TraccarMapType.HYBRID]: {
    label: 'Satellite Hybrid',
    subtitle: 'Aerial imagery with roads & place labels'
  }
};

export enum VehicleSymbol {
  CAR = 'CAR',
  MOTORCYCLE = 'MOTORCYCLE',
  MINIVAN = 'MINIVAN'
}

export const VEHICLE_SYMBOL_META: Record<VehicleSymbol, { label: string; traccarCategory: string }> = {
  [VehicleSymbol.CAR]: { label: 'Car', traccarCategory: 'car' },
  [VehicleSymbol.MOTORCYCLE]: { label: 'Motorcycle', traccarCategory: 'motorcycle' },
  [VehicleSymbol.MINIVAN]: { label: 'Minivan', traccarCategory: 'van' }
};

export enum MovementState {
  MOVING = 'MOVING',
  PARKED_UNDER_15M = 'PARKED_UNDER_15M',
  PARKED_OVER_15M = 'PARKED_OVER_15M'
}

export const MOVEMENT_STATE_LABELS: Record<MovementState, string> = {
  [MovementState.MOVING]: 'Moving',
  [MovementState.PARKED_UNDER_15M]: 'Parked ≤ 15m',
  [MovementState.PARKED_OVER_15M]: 'Parked > 15m'
};

export enum AlertEventType {
  GEOFENCE_ENTER = 'GEOFENCE_ENTER',
  GEOFENCE_EXIT = 'GEOFENCE_EXIT',
  ENGINE_CUT = 'ENGINE_CUT',
  ENGINE_START = 'ENGINE_START',
  DEVICE_ADDED = 'DEVICE_ADDED',
  DEVICE_REMOVED = 'DEVICE_REMOVED',
  DEVICE_UPDATED = 'DEVICE_UPDATED',
  APP_UPDATE = 'APP_UPDATE',
  SERVER_EVENT = 'SERVER_EVENT'
}

export const ALERT_EVENT_LABELS: Record<AlertEventType, string> = {
  [AlertEventType.GEOFENCE_ENTER]: 'Entered Geofence',
  [AlertEventType.GEOFENCE_EXIT]: 'Exited Geofence',
  [AlertEventType.ENGINE_CUT]: 'Engine Cut Sent',
  [AlertEventType.ENGINE_START]: 'Engine Start Sent',
  [AlertEventType.DEVICE_ADDED]: 'Device Added',
  [AlertEventType.DEVICE_REMOVED]: 'Device Deleted',
  [AlertEventType.DEVICE_UPDATED]: 'Device Updated',
  [AlertEventType.APP_UPDATE]: 'App Update',
  [AlertEventType.SERVER_EVENT]: 'Traccar Event'
};

export interface MapLatLng {
  latitude: number;
  longitude: number;
}

export interface ParsedPolygonPoint {
  lat: number;
  lng: number;
}

export type ParsedGeofenceArea =
  | { type: 'circle'; centerLat: number; centerLng: number; radiusMeters: number }
  | { type: 'polygon'; points: ParsedPolygonPoint[] };

export interface TraccarConnectionConfig {
  serverUrl: string;
  email: string;
  password: string;
  apiToken: string;
  authMode: TraccarAuthMode;
  autoConnect: boolean;
  useMetricUnits: boolean;
  pollIntervalSeconds: number;
  mapType: TraccarMapType;
  darkMode: boolean;
  engineLockEnabled: boolean;
  enginePinHash: string;
}

export interface AppUpdateState {
  driveFolderInput: string;
  driveApiKey: string;
  autoUpdateCheckEnabled: boolean;
  lastUpdateCheckMs: number | null;
  availableVersionNumber: number | null;
  availableVersionName: string | null;
  availableFileName: string | null;
  availableDownloadUrl: string | null;
  lastCheckMessage: string | null;
}

export interface DeviceEntity {
  id: number;
  name: string;
  uniqueId: string;
  status: string;
  category: string | null;
  vehicleSymbol: VehicleSymbol;
  lastUpdateMs: number;
  latitude: number;
  longitude: number;
  speedKnots: number;
  course: number;
  altitude: number;
  motion: boolean;
  parkedSinceMs: number | null;
  engineCut: boolean;
  ignition: boolean | null;
  batteryLevel: number | null;
  address: string | null;
}

export interface PositionEntity {
  localId: number;
  traccarId: number;
  deviceId: number;
  latitude: number;
  longitude: number;
  speedKnots: number;
  course: number;
  altitude: number;
  fixTimeMs: number;
  motion: boolean;
  ignition: boolean | null;
  isHistoricalCache: boolean;
}

export interface GeofenceEntity {
  id: number;
  remoteId: number | null;
  name: string;
  description: string;
  areaWkt: string;
  centerLat: number;
  centerLng: number;
  radiusMeters: number;
  polygonPointsJson: string | null;
  alertOnEnter: boolean;
  alertOnExit: boolean;
  isEnabled: boolean;
  assignedDeviceId: number | null;
}

export interface GeofenceDeviceStateEntity {
  deviceId: number;
  geofenceId: number;
  isInside: boolean;
  lastTransitionMs: number;
}

export interface AlertEventEntity {
  id: number;
  deviceId: number;
  deviceName: string;
  geofenceId: number | null;
  geofenceName: string | null;
  eventType: AlertEventType;
  message: string;
  latitude: number | null;
  longitude: number | null;
  timestampMs: number;
  isRead: boolean;
}

export interface DriverAssignmentEntity {
  deviceId: number;
  driverName: string;
  driverPhone: string;
}

export interface TrackedVehicleUi {
  device: DeviceEntity;
  movementState: MovementState;
  parkedDurationText: string | null;
  formattedSpeed: string;
  tailPoints: MapLatLng[];
  hasValidCoordinate: boolean;
  driverName: string;
  driverPhone: string;
}

export type ConnectionStatus =
  | { status: 'disconnected' }
  | { status: 'connecting' }
  | { status: 'connected'; serverUrl: string; userLabel: string; liveSocket: boolean }
  | { status: 'error'; message: string };

export enum ReportRangePreset {
  TODAY = 'TODAY',
  YESTERDAY = 'YESTERDAY',
  LAST_7D = 'LAST_7D',
  LAST_30D = 'LAST_30D'
}

export const REPORT_RANGE_LABELS: Record<ReportRangePreset, string> = {
  [ReportRangePreset.TODAY]: 'Today',
  [ReportRangePreset.YESTERDAY]: 'Yesterday',
  [ReportRangePreset.LAST_7D]: '7 Days',
  [ReportRangePreset.LAST_30D]: '30 Days'
};

export enum RouteTimePreset {
  LAST_1H = 'LAST_1H',
  LAST_6H = 'LAST_6H',
  LAST_24H = 'LAST_24H',
  LAST_7D = 'LAST_7D'
}

export const ROUTE_TIME_PRESETS: Record<RouteTimePreset, { label: string; durationMs: number }> = {
  [RouteTimePreset.LAST_1H]: { label: 'Last 1h', durationMs: 3600_000 },
  [RouteTimePreset.LAST_6H]: { label: 'Last 6h', durationMs: 6 * 3600_000 },
  [RouteTimePreset.LAST_24H]: { label: 'Last 24h', durationMs: 24 * 3600_000 },
  [RouteTimePreset.LAST_7D]: { label: '7 Days', durationMs: 7 * 24 * 3600_000 }
};

export interface TraccarUser {
  id?: number;
  name?: string | null;
  email?: string | null;
  login?: string | null;
  readonly?: boolean | null;
  administrator?: boolean | null;
}

export interface TraccarDevice {
  id: number;
  name?: string | null;
  uniqueId?: string | null;
  status?: string | null;
  disabled?: boolean | null;
  lastUpdate?: string | null;
  positionId?: number | null;
  category?: string | null;
  attributes?: Record<string, unknown> | null;
}

export interface TraccarPosition {
  id?: number;
  deviceId: number;
  protocol?: string | null;
  deviceTime?: string | null;
  fixTime?: string | null;
  serverTime?: string | null;
  valid?: boolean | null;
  latitude: number;
  longitude: number;
  altitude?: number | null;
  speed?: number | null;
  course?: number | null;
  address?: string | null;
  attributes?: Record<string, unknown> | null;
}

export interface TraccarGeofence {
  id: number;
  name?: string | null;
  description?: string | null;
  area?: string | null;
  attributes?: Record<string, unknown> | null;
}

export interface TraccarEvent {
  id?: number;
  type?: string | null;
  eventTime?: string | null;
  deviceId?: number | null;
  positionId?: number | null;
  geofenceId?: number | null;
  attributes?: Record<string, unknown> | null;
}

export interface TraccarSocketPayload {
  __vtStatus?: string;
  devices?: TraccarDevice[] | null;
  positions?: TraccarPosition[] | null;
  events?: TraccarEvent[] | null;
}

export interface TraccarSummaryReport {
  deviceId: number;
  deviceName?: string | null;
  distance?: number | null;
  averageSpeed?: number | null;
  maxSpeed?: number | null;
  engineHours?: number | null;
  spentFuel?: number | null;
  startOdometer?: number | null;
  endOdometer?: number | null;
}

export interface TraccarTripReport {
  deviceId: number;
  deviceName?: string | null;
  distance?: number | null;
  averageSpeed?: number | null;
  maxSpeed?: number | null;
  duration?: number | null;
  startTime?: string | null;
  endTime?: string | null;
  startLat?: number | null;
  startLon?: number | null;
  endLat?: number | null;
  endLon?: number | null;
  startAddress?: string | null;
  endAddress?: string | null;
  driverName?: string | null;
}

export interface TraccarStopReport {
  deviceId: number;
  deviceName?: string | null;
  duration?: number | null;
  startTime?: string | null;
  endTime?: string | null;
  latitude?: number | null;
  longitude?: number | null;
  address?: string | null;
  engineHours?: number | null;
  spentFuel?: number | null;
}

export interface ReportsUiState {
  selectedDeviceId: number | null;
  rangePreset: ReportRangePreset;
  isLoading: boolean;
  errorMessage: string | null;
  summary: TraccarSummaryReport | null;
  trips: TraccarTripReport[];
  stops: TraccarStopReport[];
  lastLoadedMs: number | null;
  isOfflineFallback: boolean;
}

export interface PlaybackUiState {
  isActive: boolean;
  deviceId: number | null;
  preset: RouteTimePreset;
  fromMs: number;
  toMs: number;
  points: PositionEntity[];
  currentIndex: number;
  isPlaying: boolean;
  speedMultiplier: number;
  isLoading: boolean;
  errorMessage: string | null;
}

export interface GeofenceDraftUi {
  isPlacingOnMap: boolean;
  center: MapLatLng | null;
  radiusMeters: number;
}

export interface DriveReleaseFile {
  id: string;
  name: string;
  downloadUrl: string;
  viewUrl: string;
}

export interface DriveReleaseCandidate {
  file: DriveReleaseFile;
  versionNumber: number;
  versionName: string;
}

export interface DriveUpdateCheckResult {
  currentVersionName: string;
  currentVersionNumber: number;
  checkedAtMs: number;
  totalFilesFound: number;
  versionedReleasesCount: number;
  highestRelease: DriveReleaseCandidate | null;
  isUpdateAvailable: boolean;
}

export type AppRoute = 'map' | 'fleet' | 'reports' | 'geofences' | 'alerts' | 'settings';

export type SubscriptionStatus = 'active' | 'expired' | 'none';
export type SubscriptionPlan = 'trial' | 'annual' | 'free' | 'admin' | 'none';

export interface SubscriptionApiResponse {
  status: SubscriptionStatus;
  plan: SubscriptionPlan;
  exp: number;
  now: number;
  admin: boolean;
}

export interface StoredSubscriptionData {
  accountEmail: string;
  status: SubscriptionStatus;
  plan: SubscriptionPlan;
  exp: number;
  admin: boolean;
  lastCheckLocalMs: number;
  clockOffsetMs: number;
  basicAuth?: string;
}

export type SubscriptionGatePhase =
  | 'none'
  | 'verifying'
  | 'allowed'
  | 'blocked_expired'
  | 'blocked_network';

export interface SubscriptionUiState {
  phase: SubscriptionGatePhase;
  data: StoredSubscriptionData | null;
  remainingMs: number | null;
  isChecking: boolean;
  clockUntrustworthy: boolean;
}

