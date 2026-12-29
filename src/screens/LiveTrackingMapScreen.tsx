import React, { useEffect, useMemo, useRef, useState } from 'react';
import L from 'leaflet';
import {
  Check,
  ChevronDown,
  CloudOff,
  Crosshair,
  History,
  Layers,
  MapPinPlus,
  Maximize2,
  Navigation,
  OctagonX,
  Pause,
  Phone,
  Play,
  Power,
  RefreshCw,
  Share2,
  User,
  UserPlus,
  Wifi,
  X
} from 'lucide-react';
import {
  DeviceEntity,
  MAP_TYPE_META,
  MapLatLng,
  MovementState,
  ROUTE_TIME_PRESETS,
  RouteTimePreset,
  TraccarMapType,
  TrackedVehicleUi,
  VehicleSymbol
} from '../types/viewtrack';
import { useViewTrack } from '../context/ViewTrackContext';
import {
  deserializePolygonPoints,
  formatShortClock,
  haversineDistanceMeters,
  isMoving,
  knotsToKmh,
  knotsToMph
} from '../domain/trackingMath';
import {
  AssignDriverDialog,
  EngineCommandConfirmDialog,
  getStatusHex,
  ModalShell,
  MovementStatusText,
  openGoogleMapsDirections,
  shareVehicleLocation,
  VehicleSymbolIcon,
  callDriverPhone
} from '../components/CommonComponents';
import { EnginePinVerifyDialog } from '../components/SecurityGate';
import { buildPinSvg, buildVehicleMarkerSvg } from '../map/vehicleMarkerIcons';

interface MapPlacedVehicle {
  vehicle: TrackedVehicleUi;
  displayPoint: [number, number];
  truePoint: [number, number];
  isOffsetFromCluster: boolean;
}

const DEFAULT_MAP_CENTER: [number, number] = [0.347596, 32.58252];
const DEFAULT_SCREEN_WIDTH_METERS = 500;

function getZoomForScreenWidthMeters(
  map: L.Map | null,
  container: HTMLElement | null,
  latitude: number,
  widthMeters: number = DEFAULT_SCREEN_WIDTH_METERS
): number {
  const widthPx =
    map?.getSize().x ||
    container?.clientWidth ||
    (typeof window !== 'undefined' ? window.innerWidth : 400) ||
    400;
  const clampedCos = Math.max(0.1, Math.cos((latitude * Math.PI) / 180));
  const earthCircumferenceMeters = 40_075_016.68557849;
  const rawZoom = Math.log2(
    (earthCircumferenceMeters * clampedCos * widthPx) / (256 * widthMeters)
  );
  return Math.min(19, Math.max(3, rawZoom));
}

function placeVehiclesWithCoLocationSpread(
  vehicles: TrackedVehicleUi[],
  selectedDeviceId: number | null
): MapPlacedVehicle[] {
  const valid = vehicles.filter((v) => v.hasValidCoordinate);
  if (valid.length === 0) return [];

  const clusterRadiusMeters = 20;
  const clusters: TrackedVehicleUi[][] = [];

  for (const v of valid) {
    const match = clusters.find((cluster) => {
      const anchor = cluster[0];
      return (
        haversineDistanceMeters(
          anchor.device.latitude,
          anchor.device.longitude,
          v.device.latitude,
          v.device.longitude
        ) <= clusterRadiusMeters
      );
    });
    if (match) {
      match.push(v);
    } else {
      clusters.push([v]);
    }
  }

  const placed: MapPlacedVehicle[] = [];
  for (const cluster of clusters) {
    if (cluster.length === 1) {
      const v = cluster[0];
      const pt: [number, number] = [v.device.latitude, v.device.longitude];
      placed.push({ vehicle: v, displayPoint: pt, truePoint: pt, isOffsetFromCluster: false });
      continue;
    }

    const ordered = [...cluster].sort((a, b) => {
      const aSel = a.device.id === selectedDeviceId ? 0 : 1;
      const bSel = b.device.id === selectedDeviceId ? 0 : 1;
      if (aSel !== bSel) return aSel - bSel;
      return a.device.id - b.device.id;
    });

    const hasSelected = ordered[0].device.id === selectedDeviceId;
    const anchorLat = ordered[0].device.latitude;
    const anchorLng = ordered[0].device.longitude;
    const cosLat = Math.max(0.1, Math.cos((anchorLat * Math.PI) / 180));

    if (hasSelected) {
      const sel = ordered[0];
      const selPt: [number, number] = [sel.device.latitude, sel.device.longitude];
      placed.push({ vehicle: sel, displayPoint: selPt, truePoint: selPt, isOffsetFromCluster: false });

      const others = ordered.slice(1);
      const radiusMeters = 28;
      others.forEach((other, idx) => {
        const theta = (2 * Math.PI * idx) / others.length;
        const dLat = (radiusMeters * Math.cos(theta)) / 111_320;
        const dLng = (radiusMeters * Math.sin(theta)) / (111_320 * cosLat);
        placed.push({
          vehicle: other,
          displayPoint: [anchorLat + dLat, anchorLng + dLng],
          truePoint: [other.device.latitude, other.device.longitude],
          isOffsetFromCluster: true
        });
      });
    } else {
      const radiusMeters = 22;
      ordered.forEach((item, idx) => {
        const theta = (2 * Math.PI * idx) / ordered.length;
        const dLat = (radiusMeters * Math.cos(theta)) / 111_320;
        const dLng = (radiusMeters * Math.sin(theta)) / (111_320 * cosLat);
        placed.push({
          vehicle: item,
          displayPoint: [anchorLat + dLat, anchorLng + dLng],
          truePoint: [item.device.latitude, item.device.longitude],
          isOffsetFromCluster: true
        });
      });
    }
  }

  return placed.sort((a, b) => {
    const aSel = a.vehicle.device.id === selectedDeviceId ? 1 : 0;
    const bSel = b.vehicle.device.id === selectedDeviceId ? 1 : 0;
    return aSel - bSel;
  });
}

function createTileLayers(mapType: TraccarMapType): L.TileLayer[] {
  switch (mapType) {
    case TraccarMapType.GOOGLE_STREETS:
      return [
        L.tileLayer('https://mt{s}.google.com/vt/lyrs=m&x={x}&y={y}&z={z}', {
          subdomains: ['0', '1', '2', '3'],
          maxZoom: 20,
          attribution: 'Map data © Google'
        })
      ];
    case TraccarMapType.GOOGLE_SATELLITE:
      return [
        L.tileLayer('https://mt{s}.google.com/vt/lyrs=s&x={x}&y={y}&z={z}', {
          subdomains: ['0', '1', '2', '3'],
          maxZoom: 20,
          attribution: 'Map data © Google'
        })
      ];
    case TraccarMapType.GOOGLE_HYBRID:
      return [
        L.tileLayer('https://mt{s}.google.com/vt/lyrs=y&x={x}&y={y}&z={z}', {
          subdomains: ['0', '1', '2', '3'],
          maxZoom: 20,
          attribution: 'Map data © Google'
        })
      ];
    case TraccarMapType.OSM:
      return [
        L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
          maxZoom: 19,
          attribution: '© OpenStreetMap contributors'
        })
      ];
    case TraccarMapType.HYBRID:
      return [
        L.tileLayer(
          'https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}',
          { maxZoom: 19, attribution: 'Tiles © Esri' }
        ),
        L.tileLayer(
          'https://services.arcgisonline.com/ArcGIS/rest/services/Reference/World_Transportation/MapServer/tile/{z}/{y}/{x}',
          { maxZoom: 19 }
        ),
        L.tileLayer(
          'https://services.arcgisonline.com/ArcGIS/rest/services/Reference/World_Boundaries_And_Places/MapServer/tile/{z}/{y}/{x}',
          { maxZoom: 19 }
        )
      ];
  }
}

export const LiveTrackingMapScreen: React.FC<{
  onOpenConnectDialog: () => void;
}> = ({ onOpenConnectDialog }) => {
  const {
    vehicles,
    geofences,
    selectedDeviceId,
    connectionStatus,
    playbackState,
    geofenceDraft,
    cameraFocusEvent,
    commandBusyDeviceId,
    config,
    selectDevice,
    consumeCameraFocus,
    syncNow,
    sendEngineCommand,
    verifyEnginePin,
    saveDriverAssignment,
    removeDriverAssignment,
    setMapType,
    openPlaybackForDevice,
    loadPlaybackRoute,
    togglePlaybackPlayPause,
    seekPlayback,
    cyclePlaybackSpeed,
    exitPlaybackMode,
    startGeofencePlacement,
    updateGeofenceDraftCenter,
    updateGeofenceDraftRadius,
    cancelGeofencePlacement,
    saveGeofence
  } = useViewTrack();

  const mapContainerRef = useRef<HTMLDivElement | null>(null);
  const mapRef = useRef<L.Map | null>(null);
  const tileLayersRef = useRef<L.TileLayer[]>([]);
  const overlayGroupRef = useRef<L.LayerGroup | null>(null);
  const hasInitialCenteredRef = useRef(false);

  const geofenceDraftRef = useRef(geofenceDraft);
  geofenceDraftRef.current = geofenceDraft;
  const playbackStateRef = useRef(playbackState);
  playbackStateRef.current = playbackState;

  const [followSelected, setFollowSelected] = useState(true);
  const followSelectedRef = useRef(followSelected);
  followSelectedRef.current = followSelected;

  const [showLayersMenu, setShowLayersMenu] = useState(false);
  const [showDeviceMenu, setShowDeviceMenu] = useState(false);
  const [showSaveGeofenceModal, setShowSaveGeofenceModal] = useState(false);
  const [pendingEngineDialog, setPendingEngineDialog] = useState<{
    device: DeviceEntity;
    cut: boolean;
  } | null>(null);
  const [pendingPinChallenge, setPendingPinChallenge] = useState<{
    device: DeviceEntity;
    cut: boolean;
  } | null>(null);
  const [pinError, setPinError] = useState<string | null>(null);
  const [editingDriverVehicle, setEditingDriverVehicle] = useState<TrackedVehicleUi | null>(null);
  const [localToast, setLocalToast] = useState<string | null>(null);

  const selectedVehicle = useMemo(
    () => vehicles.find((v) => v.device.id === selectedDeviceId) || null,
    [vehicles, selectedDeviceId]
  );

  const centeredLiveVehicle = useMemo(
    () =>
      (selectedVehicle?.hasValidCoordinate ? selectedVehicle : null) ??
      vehicles.find((v) => v.hasValidCoordinate) ??
      null,
    [selectedVehicle, vehicles]
  );
  const centeredLiveVehicleRef = useRef(centeredLiveVehicle);
  centeredLiveVehicleRef.current = centeredLiveVehicle;

  // Initialize Leaflet map once (zoomed to 500m screen width)
  useEffect(() => {
    if (!mapContainerRef.current || mapRef.current) return;
    const initialVehicle = vehicles.find((v) => v.hasValidCoordinate);
    const initialCenter: [number, number] = initialVehicle
      ? [initialVehicle.device.latitude, initialVehicle.device.longitude]
      : DEFAULT_MAP_CENTER;
    if (initialVehicle) {
      hasInitialCenteredRef.current = true;
    }
    const initialZoom = getZoomForScreenWidthMeters(
      null,
      mapContainerRef.current,
      initialCenter[0]
    );
    const map = L.map(mapContainerRef.current, {
      center: initialCenter,
      zoom: initialZoom,
      zoomSnap: 0.25,
      zoomDelta: 0.5,
      zoomControl: false,
      attributionControl: true
    });

    const overlayGroup = L.layerGroup().addTo(map);
    overlayGroupRef.current = overlayGroup;
    mapRef.current = map;

    map.on('click', (e: L.LeafletMouseEvent) => {
      if (geofenceDraftRef.current.isPlacingOnMap) {
        updateGeofenceDraftCenter({ latitude: e.latlng.lat, longitude: e.latlng.lng });
      } else if (!playbackStateRef.current.isActive) {
        selectDevice(null);
      }
    });

    map.on('dragend', () => {
      if (geofenceDraftRef.current.isPlacingOnMap) return;
      const pb = playbackStateRef.current;
      if (pb.isActive) {
        const pt = pb.points[pb.currentIndex];
        if (pt && (pt.latitude !== 0 || pt.longitude !== 0)) {
          map.panTo([pt.latitude, pt.longitude], { animate: true });
        }
        return;
      }
      const target = centeredLiveVehicleRef.current;
      if (followSelectedRef.current && target?.hasValidCoordinate) {
        map.panTo([target.device.latitude, target.device.longitude], { animate: true });
      }
    });

    return () => {
      map.remove();
      mapRef.current = null;
      overlayGroupRef.current = null;
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  // Swap tile layers when config.mapType changes
  useEffect(() => {
    const map = mapRef.current;
    if (!map) return;
    for (const layer of tileLayersRef.current) {
      map.removeLayer(layer);
    }
    const nextLayers = createTileLayers(config.mapType);
    nextLayers.forEach((l) => l.addTo(map));
    tileLayersRef.current = nextLayers;
  }, [config.mapType]);

  // Initial center on first valid vehicle
  useEffect(() => {
    const map = mapRef.current;
    if (!map || hasInitialCenteredRef.current) return;
    const firstValid = vehicles.find((v) => v.hasValidCoordinate);
    if (firstValid) {
      hasInitialCenteredRef.current = true;
      const zoom500m = getZoomForScreenWidthMeters(
        map,
        mapContainerRef.current,
        firstValid.device.latitude
      );
      map.flyTo([firstValid.device.latitude, firstValid.device.longitude], zoom500m, {
        duration: 0.7
      });
    }
  }, [vehicles]);

  // Focus camera on explicit events
  useEffect(() => {
    const map = mapRef.current;
    if (!map || !cameraFocusEvent) return;
    const zoom500m = getZoomForScreenWidthMeters(
      map,
      mapContainerRef.current,
      cameraFocusEvent.latitude
    );
    map.flyTo([cameraFocusEvent.latitude, cameraFocusEvent.longitude], zoom500m, {
      duration: 0.6
    });
    consumeCameraFocus();
  }, [cameraFocusEvent, consumeCameraFocus]);

  // Keep active/selected vehicle centered on live map
  useEffect(() => {
    const map = mapRef.current;
    if (
      !map ||
      !followSelected ||
      !centeredLiveVehicle ||
      !centeredLiveVehicle.hasValidCoordinate ||
      playbackState.isActive ||
      geofenceDraft.isPlacingOnMap ||
      cameraFocusEvent
    ) {
      return;
    }
    const targetLat = centeredLiveVehicle.device.latitude;
    const targetLng = centeredLiveVehicle.device.longitude;
    const currentCenter = map.getCenter();
    if (haversineDistanceMeters(currentCenter.lat, currentCenter.lng, targetLat, targetLng) < 1) {
      return;
    }
    map.panTo([targetLat, targetLng], { animate: true });
  }, [
    followSelected,
    centeredLiveVehicle,
    playbackState.isActive,
    geofenceDraft.isPlacingOnMap,
    cameraFocusEvent
  ]);

  // Always follow and center the device in historical playback
  useEffect(() => {
    const map = mapRef.current;
    if (!map || !playbackState.isActive || cameraFocusEvent) return;
    const pt = playbackState.points[playbackState.currentIndex];
    if (!pt || (pt.latitude === 0 && pt.longitude === 0)) return;
    const useSmoothPan = !playbackState.isPlaying || playbackState.speedMultiplier <= 2;
    map.panTo([pt.latitude, pt.longitude], {
      animate: useSmoothPan,
      duration: useSmoothPan ? 0.2 : 0
    });
  }, [
    playbackState.isActive,
    playbackState.isPlaying,
    playbackState.speedMultiplier,
    playbackState.currentIndex,
    playbackState.points,
    cameraFocusEvent
  ]);

  // Render map overlays (geofences, draft geofence, playback or live vehicles)
  useEffect(() => {
    const group = overlayGroupRef.current;
    if (!group) return;
    group.clearLayers();

    // Saved Geofences
    for (const zone of geofences.filter((g) => g.isEnabled)) {
      if (zone.polygonPointsJson) {
        const pts = deserializePolygonPoints(zone.polygonPointsJson).map(
          (p) => [p.lat, p.lng] as [number, number]
        );
        if (pts.length >= 3) {
          L.polygon(pts, {
            color: '#22D3EE',
            weight: 2,
            fillColor: '#06B6D4',
            fillOpacity: 0.19
          })
            .bindTooltip(zone.name)
            .addTo(group);
        }
      } else {
        L.circle([zone.centerLat, zone.centerLng], {
          radius: zone.radiusMeters,
          color: '#22D3EE',
          weight: 2,
          fillColor: '#06B6D4',
          fillOpacity: 0.19
        })
          .bindTooltip(zone.name)
          .addTo(group);
      }
    }

    // Geofence draft placement
    if (geofenceDraft.isPlacingOnMap && geofenceDraft.center) {
      const centerPos: [number, number] = [
        geofenceDraft.center.latitude,
        geofenceDraft.center.longitude
      ];
      L.circle(centerPos, {
        radius: geofenceDraft.radiusMeters,
        color: '#06B6D4',
        weight: 3,
        fillColor: '#22D3EE',
        fillOpacity: 0.28
      }).addTo(group);

      const pin = buildPinSvg('#06B6D4');
      L.marker(centerPos, {
        icon: L.divIcon({
          className: 'vt-vehicle-marker-wrapper',
          html: pin.html,
          iconSize: [pin.size, pin.size],
          iconAnchor: [pin.size / 2, pin.size / 2]
        })
      })
        .bindTooltip(`Geofence Center (${Math.round(geofenceDraft.radiusMeters)} m)`)
        .addTo(group);
    }

    if (playbackState.isActive) {
      const pts = playbackState.points;
      if (pts.length >= 2) {
        const fullCoords = pts.map((p) => [p.latitude, p.longitude] as [number, number]);
        L.polyline(fullCoords, {
          color: '#06B6D4',
          weight: 5,
          lineCap: 'round',
          opacity: 0.8
        }).addTo(group);

        const traversed = fullCoords.slice(0, Math.max(1, playbackState.currentIndex + 1));
        if (traversed.length >= 2) {
          L.polyline(traversed, {
            color: '#22C55E',
            weight: 6,
            lineCap: 'round'
          }).addTo(group);
        }

        const startPin = buildPinSvg('#22C55E');
        L.marker(fullCoords[0], {
          icon: L.divIcon({
            className: 'vt-vehicle-marker-wrapper',
            html: startPin.html,
            iconSize: [startPin.size, startPin.size],
            iconAnchor: [startPin.size / 2, startPin.size / 2]
          })
        })
          .bindTooltip('Route Start')
          .addTo(group);

        const endPin = buildPinSvg('#EF4444');
        L.marker(fullCoords[fullCoords.length - 1], {
          icon: L.divIcon({
            className: 'vt-vehicle-marker-wrapper',
            html: endPin.html,
            iconSize: [endPin.size, endPin.size],
            iconAnchor: [endPin.size / 2, endPin.size / 2]
          })
        })
          .bindTooltip('Route End')
          .addTo(group);
      }

      const currentPt = pts[playbackState.currentIndex];
      if (currentPt) {
        const targetDevice = vehicles.find((v) => v.device.id === playbackState.deviceId)?.device;
        const symbol = targetDevice?.vehicleSymbol ?? VehicleSymbol.CAR;
        const ptState = isMoving(currentPt.speedKnots, currentPt.motion)
          ? MovementState.MOVING
          : MovementState.PARKED_UNDER_15M;
        const svg = buildVehicleMarkerSvg({
          symbol,
          movementState: ptState,
          isSelected: true,
          engineCut: targetDevice?.engineCut === true,
          course: currentPt.course
        });
        L.marker([currentPt.latitude, currentPt.longitude], {
          icon: L.divIcon({
            className: 'vt-vehicle-marker-wrapper',
            html: svg.html,
            iconSize: [svg.size, svg.size],
            iconAnchor: [svg.size / 2, svg.size / 2]
          })
        })
          .bindTooltip(targetDevice?.name || 'Playback')
          .addTo(group);
      }
    } else {
      const placedList = placeVehiclesWithCoLocationSpread(vehicles, selectedDeviceId);
      for (const placed of placedList) {
        const v = placed.vehicle;
        const statusColor = getStatusHex(v.movementState);

        if (v.movementState === MovementState.MOVING && v.tailPoints.length >= 2) {
          const tailCoords = v.tailPoints.map(
            (p) => [p.latitude, p.longitude] as [number, number]
          );
          if (placed.isOffsetFromCluster && tailCoords.length > 0) {
            tailCoords[tailCoords.length - 1] = placed.displayPoint;
          }
          L.polyline(tailCoords, {
            color: statusColor,
            weight: 5,
            lineCap: 'round',
            opacity: 0.9
          }).addTo(group);
        }

        if (placed.isOffsetFromCluster) {
          L.polyline([placed.truePoint, placed.displayPoint], {
            color: '#94A3B8',
            weight: 2,
            opacity: 0.65
          }).addTo(group);
        }

        const isSel = v.device.id === selectedDeviceId;
        const svg = buildVehicleMarkerSvg({
          symbol: v.device.vehicleSymbol,
          movementState: v.movementState,
          isSelected: isSel,
          engineCut: v.device.engineCut,
          course: v.device.course
        });

        const marker = L.marker(placed.displayPoint, {
          icon: L.divIcon({
            className: 'vt-vehicle-marker-wrapper',
            html: svg.html,
            iconSize: [svg.size, svg.size],
            iconAnchor: [svg.size / 2, svg.size / 2]
          })
        });

        marker.on('click', (ev) => {
          L.DomEvent.stopPropagation(ev);
          setFollowSelected(true);
          selectDevice(v.device.id);
        });
        marker.bindTooltip(`${v.device.name} · ${v.formattedSpeed}`);
        marker.addTo(group);
      }
    }
  }, [vehicles, geofences, selectedDeviceId, playbackState, geofenceDraft, selectDevice]);

  // Connection badge styling
  const connBadge = (() => {
    if (connectionStatus.status === 'connected') {
      return {
        label: connectionStatus.liveSocket
          ? `LIVE · ${vehicles.length}`
          : `SYNC · ${vehicles.length}`,
        color: '#22C55E',
        isLive: true
      };
    }
    if (connectionStatus.status === 'connecting') {
      return { label: 'SIGNING IN...', color: '#FACC15', isLive: false };
    }
    if (connectionStatus.status === 'error') {
      return { label: 'RETRY SIGN IN', color: '#EF4444', isLive: false };
    }
    return { label: 'SIGN IN', color: '#06B6D4', isLive: false };
  })();

  const handleFitAll = () => {
    const map = mapRef.current;
    if (!map) return;
    setFollowSelected(false);
    const pts = vehicles
      .filter((v) => v.hasValidCoordinate)
      .map((v) => [v.device.latitude, v.device.longitude] as [number, number]);
    if (pts.length >= 2) {
      map.fitBounds(L.latLngBounds(pts), { padding: [60, 60] });
    } else if (pts.length === 1) {
      const zoom500m = getZoomForScreenWidthMeters(map, mapContainerRef.current, pts[0][0]);
      map.flyTo(pts[0], zoom500m, { duration: 0.6 });
    }
  };

  const handleRecenter = () => {
    const map = mapRef.current;
    if (!map) return;
    const target = centeredLiveVehicle;
    if (!target) return;
    setFollowSelected(true);
    const zoom500m = getZoomForScreenWidthMeters(
      map,
      mapContainerRef.current,
      target.device.latitude
    );
    map.flyTo([target.device.latitude, target.device.longitude], zoom500m, { duration: 0.6 });
  };

  const triggerEngineCommandWithSecurity = (device: DeviceEntity, cut: boolean) => {
    if (!config.engineLockEnabled) {
      sendEngineCommand(device, cut);
      return;
    }
    if (config.enginePinHash) {
      setPinError(null);
      setPendingPinChallenge({ device, cut });
    } else {
      setLocalToast('Set up a 4–6 digit Engine Control PIN in Settings to unlock engine lock.');
    }
  };

  return (
    <div className="relative w-full h-full overflow-hidden">
      {/* Leaflet Map Canvas */}
      <div ref={mapContainerRef} className="w-full h-full z-0" />

      {/* Local toast */}
      {localToast && (
        <div className="absolute top-16 left-1/2 -translate-x-1/2 z-30 px-4 py-2 rounded-xl bg-[var(--vt-surface)] border border-[var(--vt-border)] shadow-lg text-xs font-medium flex items-center gap-2">
          <span>{localToast}</span>
          <button
            type="button"
            onClick={() => setLocalToast(null)}
            className="text-[var(--vt-text-muted)] hover:text-[var(--vt-text)]"
          >
            <X className="w-3.5 h-3.5" />
          </button>
        </div>
      )}

      {/* Top Floating Command Bar */}
      {!playbackState.isActive ? (
        <div className="absolute top-3 inset-x-3 z-20 flex flex-col gap-2 pointer-events-none">
          <div className="flex items-center justify-between gap-2 flex-wrap">
            {/* Connection Status Button */}
            <button
              type="button"
              onClick={onOpenConnectDialog}
              className="pointer-events-auto inline-flex items-center gap-2 px-3 py-2 rounded-xl bg-[var(--vt-surface)]/95 border text-xs font-semibold shadow-md hover:opacity-95 transition-opacity whitespace-nowrap"
              style={{ borderColor: `${connBadge.color}99` }}
            >
              {connBadge.isLive || connectionStatus.status === 'connecting' ? (
                <Wifi className="w-4 h-4" style={{ color: connBadge.color }} />
              ) : (
                <CloudOff className="w-4 h-4" style={{ color: connBadge.color }} />
              )}
              <span className="font-mono tabular-nums">{connBadge.label}</span>
            </button>

            {/* Map Action Buttons */}
            <div className="pointer-events-auto flex items-center gap-1.5">
              {!geofenceDraft.isPlacingOnMap && (
                <>
                  <button
                    type="button"
                    onClick={() => {
                      const center = mapRef.current?.getCenter();
                      const target: MapLatLng | null = selectedVehicle?.hasValidCoordinate
                        ? {
                            latitude: selectedVehicle.device.latitude,
                            longitude: selectedVehicle.device.longitude
                          }
                        : center
                          ? { latitude: center.lat, longitude: center.lng }
                          : null;
                      startGeofencePlacement(target);
                    }}
                    title="Create Geofence"
                    aria-label="Create Geofence"
                    className="p-2.5 rounded-xl bg-[var(--vt-surface)]/95 border border-[var(--vt-border)] text-[var(--vt-primary)] shadow-md hover:bg-[var(--vt-surface-variant)] transition-colors"
                  >
                    <MapPinPlus className="w-4 h-4" />
                  </button>

                  <div className="relative">
                    <button
                      type="button"
                      onClick={() => setShowLayersMenu((s) => !s)}
                      title="Select Map Type"
                      aria-label="Select Map Type"
                      className="p-2.5 rounded-xl bg-[var(--vt-surface)]/95 border border-[var(--vt-border)] text-[var(--vt-primary)] shadow-md hover:bg-[var(--vt-surface-variant)] transition-colors"
                    >
                      <Layers className="w-4 h-4" />
                    </button>
                    {showLayersMenu && (
                      <MapLayersMenu
                        currentMapType={config.mapType}
                        onSelect={(type) => {
                          setShowLayersMenu(false);
                          setMapType(type);
                        }}
                        onClose={() => setShowLayersMenu(false)}
                      />
                    )}
                  </div>

                  <button
                    type="button"
                    onClick={syncNow}
                    title="Sync Traccar Now"
                    aria-label="Sync Traccar Now"
                    className="p-2.5 rounded-xl bg-[var(--vt-surface)]/95 border border-[var(--vt-border)] text-[var(--vt-text)] shadow-md hover:bg-[var(--vt-surface-variant)] transition-colors"
                  >
                    <RefreshCw className="w-4 h-4" />
                  </button>

                  {vehicles.filter((v) => v.hasValidCoordinate).length > 1 && (
                    <button
                      type="button"
                      onClick={handleFitAll}
                      title="Fit All Vehicles"
                      aria-label="Fit All Vehicles"
                      className="p-2.5 rounded-xl bg-[var(--vt-surface)]/95 border border-[var(--vt-border)] text-[var(--vt-text)] shadow-md hover:bg-[var(--vt-surface-variant)] transition-colors"
                    >
                      <Maximize2 className="w-4 h-4" />
                    </button>
                  )}
                </>
              )}

              <button
                type="button"
                onClick={handleRecenter}
                title={followSelected ? 'Following Vehicle' : 'Center & Follow Vehicle'}
                aria-label={followSelected ? 'Following Vehicle' : 'Center & Follow Vehicle'}
                className={`p-2.5 rounded-xl border shadow-md transition-colors ${
                  followSelected && selectedVehicle
                    ? 'bg-[var(--vt-primary)] border-[var(--vt-primary)] text-[var(--vt-on-primary)]'
                    : 'bg-[var(--vt-surface)]/95 border-[var(--vt-border)] text-[var(--vt-text)] hover:bg-[var(--vt-surface-variant)]'
                }`}
              >
                <Crosshair className="w-4 h-4" />
              </button>
            </div>
          </div>

          {/* Device Selector Dropdown */}
          {vehicles.length > 0 && !geofenceDraft.isPlacingOnMap && (
            <div className="relative self-start pointer-events-auto">
              <button
                type="button"
                onClick={() => setShowDeviceMenu((s) => !s)}
                className={`inline-flex items-center gap-2 px-3 py-2 rounded-xl border text-xs font-semibold shadow-md transition-colors ${
                  selectedVehicle
                    ? 'bg-[var(--vt-primary-container)] text-[var(--vt-on-primary-container)] border-[var(--vt-primary)]'
                    : 'bg-[var(--vt-surface)]/95 text-[var(--vt-text)] border-[var(--vt-border)]'
                }`}
              >
                <VehicleSymbolIcon
                  symbol={selectedVehicle?.device.vehicleSymbol ?? VehicleSymbol.CAR}
                  className="w-4 h-4"
                  style={{
                    color: selectedVehicle
                      ? getStatusHex(selectedVehicle.movementState)
                      : 'var(--vt-primary)'
                  }}
                />
                <span className="max-w-[180px] truncate">
                  {selectedVehicle?.device.name ?? `All Devices (${vehicles.length})`}
                </span>
                {selectedVehicle && (
                  <span className="font-mono text-[var(--vt-primary)]">
                    {selectedVehicle.formattedSpeed}
                  </span>
                )}
                <ChevronDown className="w-4 h-4 opacity-70" />
              </button>

              {showDeviceMenu && (
                <>
                  <div
                    className="fixed inset-0 z-10"
                    onClick={() => setShowDeviceMenu(false)}
                  />
                  <div className="absolute left-0 mt-1.5 w-72 max-h-80 overflow-y-auto z-20 rounded-2xl border border-[var(--vt-border)] bg-[var(--vt-surface)] shadow-2xl py-1.5">
                    <button
                      type="button"
                      onClick={() => {
                        setShowDeviceMenu(false);
                        selectDevice(null);
                        setFollowSelected(true);
                      }}
                      className="w-full flex items-center justify-between px-3.5 py-2.5 text-left text-sm hover:bg-[var(--vt-surface-variant)] transition-colors"
                    >
                      <span className="font-semibold">All Devices ({vehicles.length})</span>
                      {selectedDeviceId === null && (
                        <Check className="w-4 h-4 text-[var(--vt-primary)]" />
                      )}
                    </button>
                    {vehicles.map((v) => {
                      const isSel = v.device.id === selectedDeviceId;
                      return (
                        <button
                          key={v.device.id}
                          type="button"
                          onClick={() => {
                            setShowDeviceMenu(false);
                            setFollowSelected(true);
                            selectDevice(v.device.id);
                          }}
                          className="w-full flex items-center justify-between gap-2 px-3.5 py-2.5 text-left hover:bg-[var(--vt-surface-variant)] transition-colors"
                        >
                          <div className="flex items-center gap-2.5 min-w-0">
                            <VehicleSymbolIcon
                              symbol={v.device.vehicleSymbol}
                              className="w-4 h-4 shrink-0"
                              style={{ color: getStatusHex(v.movementState) }}
                            />
                            <div className="min-w-0">
                              <div className="text-sm font-medium truncate">{v.device.name}</div>
                              <div className="text-[11px] text-[var(--vt-text-muted)] font-mono truncate">
                                {v.formattedSpeed} · {v.parkedDurationText ?? v.movementState}
                              </div>
                            </div>
                          </div>
                          {isSel && <Check className="w-4 h-4 text-[var(--vt-primary)] shrink-0" />}
                        </button>
                      );
                    })}
                  </div>
                </>
              )}
            </div>
          )}
        </div>
      ) : (
        <div className="absolute top-3 right-3 z-20">
          <div className="relative">
            <button
              type="button"
              onClick={() => setShowLayersMenu((s) => !s)}
              title="Select Map Type"
              aria-label="Select Map Type"
              className="p-2.5 rounded-xl bg-[var(--vt-surface)]/95 border border-[var(--vt-border)] text-[var(--vt-primary)] shadow-md hover:bg-[var(--vt-surface-variant)] transition-colors"
            >
              <Layers className="w-4 h-4" />
            </button>
            {showLayersMenu && (
              <MapLayersMenu
                currentMapType={config.mapType}
                onSelect={(type) => {
                  setShowLayersMenu(false);
                  setMapType(type);
                }}
                onClose={() => setShowLayersMenu(false)}
              />
            )}
          </div>
        </div>
      )}

      {/* Empty Vehicles Card */}
      {vehicles.length === 0 && !playbackState.isActive && !geofenceDraft.isPlacingOnMap && (
        <div className="absolute bottom-4 inset-x-4 z-20 flex justify-center pointer-events-none">
          <div className="pointer-events-auto w-full max-w-lg rounded-3xl border border-[var(--vt-border)] bg-[var(--vt-surface)]/95 p-5 shadow-2xl space-y-3">
            <h3 className="text-lg font-semibold font-display">
              {connectionStatus.status === 'connected'
                ? 'No Vehicles on This Account Yet'
                : 'Sign in to ViewTrack'}
            </h3>
            <p className="text-sm text-[var(--vt-text-muted)]">
              {connectionStatus.status === 'connected'
                ? `Signed in as ${connectionStatus.userLabel}. Add a tracker device in the Fleet tab or send positions to see live vehicle markers and movement tails.`
                : 'Sign in with your Traccar username and password to stream real-time GPS vehicle positions, movement tails, geofence alerts, and engine commands.'}
            </p>
            <button
              type="button"
              onClick={onOpenConnectDialog}
              className="w-full py-2.5 px-4 rounded-xl bg-[var(--vt-primary)] text-[var(--vt-on-primary)] text-sm font-semibold hover:opacity-90 transition-opacity"
            >
              {connectionStatus.status === 'connected' ? 'Switch Account' : 'Sign In'}
            </button>
          </div>
        </div>
      )}

      {/* Geofence Placement Bottom Card */}
      {geofenceDraft.isPlacingOnMap && (
        <div className="absolute bottom-4 inset-x-4 z-20 flex justify-center pointer-events-none">
          <div className="pointer-events-auto w-full max-w-lg rounded-3xl border border-[var(--vt-primary)] bg-[var(--vt-surface)]/95 p-4 shadow-2xl space-y-3">
            <h3 className="text-base font-semibold font-display">Place Geofence Zone</h3>
            <p className="text-xs text-[var(--vt-text-muted)] font-mono">
              {geofenceDraft.center
                ? `Center: ${geofenceDraft.center.latitude.toFixed(5)}, ${geofenceDraft.center.longitude.toFixed(5)} · Radius: ${Math.round(geofenceDraft.radiusMeters)} m (click map to move)`
                : 'Click anywhere on the map to position the zone center.'}
            </p>
            <input
              type="range"
              min={50}
              max={3000}
              step={10}
              value={geofenceDraft.radiusMeters}
              onChange={(e) => updateGeofenceDraftRadius(Number(e.target.value))}
              className="w-full accent-cyan-500"
            />
            <div className="flex gap-2">
              <button
                type="button"
                onClick={cancelGeofencePlacement}
                className="flex-1 py-2 px-4 rounded-xl border border-[var(--vt-border)] text-sm font-medium hover:bg-[var(--vt-surface-variant)] transition-colors"
              >
                Cancel
              </button>
              <button
                type="button"
                disabled={!geofenceDraft.center}
                onClick={() => setShowSaveGeofenceModal(true)}
                className="flex-1 py-2 px-4 rounded-xl bg-[var(--vt-primary)] text-[var(--vt-on-primary)] text-sm font-semibold disabled:opacity-40 hover:opacity-90 transition-opacity"
              >
                Name &amp; Save Zone
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Historical Route Playback Bottom Card */}
      {playbackState.isActive && !geofenceDraft.isPlacingOnMap && (
        <HistoricalPlaybackCard
          vehicles={vehicles}
          playbackState={playbackState}
          useMetricUnits={config.useMetricUnits}
          onSelectVehicleAndLoad={(devId, preset) => {
            const now = Date.now();
            loadPlaybackRoute(devId, now - ROUTE_TIME_PRESETS[preset].durationMs, now, preset);
          }}
          onTogglePlayPause={togglePlaybackPlayPause}
          onSeek={seekPlayback}
          onCycleSpeed={cyclePlaybackSpeed}
          onExit={exitPlaybackMode}
        />
      )}

      {/* Selected Vehicle Bottom Card */}
      {selectedVehicle && !playbackState.isActive && !geofenceDraft.isPlacingOnMap && (
        <SelectedVehicleCard
          vehicle={selectedVehicle}
          isCommandBusy={commandBusyDeviceId === selectedVehicle.device.id}
          isFollowing={followSelected}
          onToggleFollow={() => setFollowSelected((f) => !f)}
          onEditDriver={() => setEditingDriverVehicle(selectedVehicle)}
          onClose={() => {
            selectDevice(null);
          }}
          onEngineCutClick={() =>
            setPendingEngineDialog({ device: selectedVehicle.device, cut: true })
          }
          onEngineStartClick={() =>
            setPendingEngineDialog({ device: selectedVehicle.device, cut: false })
          }
          onPlaybackClick={() => openPlaybackForDevice(selectedVehicle.device.id)}
          onAddGeofenceHere={() =>
            startGeofencePlacement({
              latitude: selectedVehicle.device.latitude,
              longitude: selectedVehicle.device.longitude
            })
          }
          onFeedback={setLocalToast}
        />
      )}

      {/* Modals */}
      {editingDriverVehicle && (
        <AssignDriverDialog
          vehicleName={editingDriverVehicle.device.name}
          currentName={editingDriverVehicle.driverName}
          currentPhone={editingDriverVehicle.driverPhone}
          onSave={(name, phone) => {
            const id = editingDriverVehicle.device.id;
            setEditingDriverVehicle(null);
            saveDriverAssignment(id, name, phone);
          }}
          onRemove={() => {
            const id = editingDriverVehicle.device.id;
            setEditingDriverVehicle(null);
            removeDriverAssignment(id);
          }}
          onDismiss={() => setEditingDriverVehicle(null)}
        />
      )}

      {pendingEngineDialog && (
        <EngineCommandConfirmDialog
          deviceName={pendingEngineDialog.device.name}
          isCutCommand={pendingEngineDialog.cut}
          requireLockNotice={config.engineLockEnabled}
          onConfirm={() => {
            const target = pendingEngineDialog;
            setPendingEngineDialog(null);
            triggerEngineCommandWithSecurity(target.device, target.cut);
          }}
          onDismiss={() => setPendingEngineDialog(null)}
        />
      )}

      {pendingPinChallenge && (
        <EnginePinVerifyDialog
          title={pendingPinChallenge.cut ? 'PIN to Cut Engine' : 'PIN to Start Engine'}
          subtitle={`Enter your ViewTrack security PIN for ${pendingPinChallenge.device.name}.`}
          errorMessage={pinError}
          onSubmitPin={async (entered) => {
            const ok = await verifyEnginePin(entered);
            if (ok) {
              const target = pendingPinChallenge;
              setPendingPinChallenge(null);
              setPinError(null);
              await sendEngineCommand(target.device, target.cut);
            } else {
              setPinError('Incorrect PIN. Try again.');
            }
          }}
          onDismiss={() => {
            setPendingPinChallenge(null);
            setPinError(null);
          }}
        />
      )}

      {showSaveGeofenceModal && geofenceDraft.center && (
        <SaveGeofenceModal
          center={geofenceDraft.center}
          radiusMeters={geofenceDraft.radiusMeters}
          vehicles={vehicles}
          onSave={async (params) => {
            setShowSaveGeofenceModal(false);
            await saveGeofence({
              ...params,
              lat: geofenceDraft.center!.latitude,
              lng: geofenceDraft.center!.longitude,
              radiusMeters: geofenceDraft.radiusMeters
            });
          }}
          onDismiss={() => setShowSaveGeofenceModal(false)}
        />
      )}
    </div>
  );
};

const MapLayersMenu: React.FC<{
  currentMapType: TraccarMapType;
  onSelect: (type: TraccarMapType) => void;
  onClose: () => void;
}> = ({ currentMapType, onSelect, onClose }) => (
  <>
    <div className="fixed inset-0 z-10" onClick={onClose} />
    <div className="absolute right-0 mt-1.5 w-72 z-20 rounded-2xl border border-[var(--vt-border)] bg-[var(--vt-surface)] shadow-2xl py-1.5">
      {Object.values(TraccarMapType).map((type) => {
        const meta = MAP_TYPE_META[type];
        const selected = type === currentMapType;
        return (
          <button
            key={type}
            type="button"
            onClick={() => onSelect(type)}
            className="w-full flex items-center justify-between gap-2 px-3.5 py-2.5 text-left hover:bg-[var(--vt-surface-variant)] transition-colors"
          >
            <div>
              <div className={`text-sm ${selected ? 'font-semibold' : 'font-normal'}`}>
                {meta.label}
              </div>
              <div className="text-[11px] text-[var(--vt-text-muted)]">{meta.subtitle}</div>
            </div>
            {selected && <Check className="w-4 h-4 text-[var(--vt-primary)] shrink-0" />}
          </button>
        );
      })}
    </div>
  </>
);

const SelectedVehicleCard: React.FC<{
  vehicle: TrackedVehicleUi;
  isCommandBusy: boolean;
  isFollowing: boolean;
  onToggleFollow: () => void;
  onEditDriver: () => void;
  onClose: () => void;
  onEngineCutClick: () => void;
  onEngineStartClick: () => void;
  onPlaybackClick: () => void;
  onAddGeofenceHere: () => void;
  onFeedback: (msg: string) => void;
}> = ({
  vehicle,
  isCommandBusy,
  isFollowing,
  onToggleFollow,
  onEditDriver,
  onClose,
  onEngineCutClick,
  onEngineStartClick,
  onPlaybackClick,
  onAddGeofenceHere,
  onFeedback
}) => {
  const dev = vehicle.device;
  const statusColor = getStatusHex(vehicle.movementState);
  const hasDriver =
    vehicle.driverName.trim().length > 0 || vehicle.driverPhone.trim().length > 0;

  return (
    <div className="absolute bottom-4 inset-x-4 z-20 flex justify-center pointer-events-none">
      <div className="pointer-events-auto w-full max-w-xl rounded-3xl border border-[var(--vt-border)] bg-[var(--vt-surface)]/95 p-4 shadow-2xl space-y-3">
        {/* Header */}
        <div className="flex items-center justify-between gap-2">
          <div className="flex items-center gap-3 min-w-0">
            <div
              className="w-10 h-10 rounded-full flex items-center justify-center shrink-0"
              style={{ backgroundColor: `${statusColor}26`, color: statusColor }}
            >
              <VehicleSymbolIcon symbol={dev.vehicleSymbol} className="w-5 h-5" />
            </div>
            <div className="min-w-0">
              <h3 className="text-base font-semibold font-display truncate">{dev.name}</h3>
              <p className="text-xs font-mono text-[var(--vt-text-muted)]">
                {dev.latitude.toFixed(5)}, {dev.longitude.toFixed(5)}
              </p>
            </div>
          </div>

          <div className="flex items-center gap-1 shrink-0">
            {vehicle.hasValidCoordinate && (
              <button
                type="button"
                onClick={() =>
                  shareVehicleLocation({
                    vehicleName: dev.name,
                    latitude: dev.latitude,
                    longitude: dev.longitude,
                    formattedSpeed: vehicle.formattedSpeed,
                    statusLabel: vehicle.parkedDurationText ?? vehicle.movementState,
                    lastUpdateMs: dev.lastUpdateMs,
                    onFeedback
                  })
                }
                aria-label="Share live location"
                className="p-2 rounded-lg text-[var(--vt-primary)] hover:bg-[var(--vt-surface-variant)] transition-colors"
              >
                <Share2 className="w-4 h-4" />
              </button>
            )}
            <button
              type="button"
              onClick={onClose}
              aria-label="Close vehicle panel"
              className="p-2 rounded-lg text-[var(--vt-text-muted)] hover:text-[var(--vt-text)] hover:bg-[var(--vt-surface-variant)] transition-colors"
            >
              <X className="w-4 h-4" />
            </button>
          </div>
        </div>

        {/* Status + Follow + Speed */}
        <div className="flex items-center justify-between gap-2">
          <MovementStatusText
            movementState={vehicle.movementState}
            parkedText={vehicle.parkedDurationText}
          />
          <div className="flex items-center gap-2">
            <button
              type="button"
              onClick={onToggleFollow}
              className={`px-3 py-1 rounded-lg text-xs font-medium border transition-colors whitespace-nowrap ${
                isFollowing
                  ? 'bg-[var(--vt-primary)] text-[var(--vt-on-primary)] border-[var(--vt-primary)]'
                  : 'border-[var(--vt-border)] text-[var(--vt-text-muted)] hover:text-[var(--vt-text)]'
              }`}
            >
              {isFollowing ? 'Following' : 'Follow'}
            </button>
            <span className="text-sm font-bold font-mono text-[var(--vt-primary)]">
              {vehicle.formattedSpeed}
            </span>
          </div>
        </div>

        {/* Driver bar */}
        <div className="flex items-center justify-between gap-2 px-3 py-2 rounded-xl bg-[var(--vt-surface-variant)]">
          <button
            type="button"
            onClick={onEditDriver}
            className="flex items-center gap-2 text-left min-w-0 flex-1"
          >
            {hasDriver ? (
              <User className="w-4 h-4 text-[var(--vt-primary)] shrink-0" />
            ) : (
              <UserPlus className="w-4 h-4 text-[var(--vt-primary)] shrink-0" />
            )}
            <span className="text-xs font-mono truncate">
              {hasDriver
                ? [vehicle.driverName, vehicle.driverPhone].filter(Boolean).join(' · ')
                : 'Click to assign driver contact'}
            </span>
          </button>
          {vehicle.driverPhone.trim() && (
            <button
              type="button"
              onClick={() => callDriverPhone(vehicle.driverName, vehicle.driverPhone, onFeedback)}
              aria-label="Call driver"
              className="p-1.5 rounded-lg text-emerald-500 hover:bg-emerald-500/15 transition-colors shrink-0"
            >
              <Phone className="w-4 h-4" />
            </button>
          )}
        </div>

        {/* Engine Controls */}
        <div className="grid grid-cols-2 gap-2">
          <button
            type="button"
            disabled={isCommandBusy}
            onClick={onEngineCutClick}
            className="flex items-center justify-center gap-1.5 py-2.5 px-3 rounded-xl bg-[#EF4444] text-white text-xs font-semibold disabled:opacity-50 hover:opacity-90 transition-opacity whitespace-nowrap"
          >
            <OctagonX className="w-4 h-4" />
            <span>Cut Engine</span>
          </button>
          <button
            type="button"
            disabled={isCommandBusy}
            onClick={onEngineStartClick}
            className="flex items-center justify-center gap-1.5 py-2.5 px-3 rounded-xl bg-[#10B981] text-white text-xs font-semibold disabled:opacity-50 hover:opacity-90 transition-opacity whitespace-nowrap"
          >
            <Power className="w-4 h-4" />
            <span>Start Engine</span>
          </button>
        </div>

        {/* Secondary Actions */}
        <div className="grid grid-cols-3 gap-2">
          <button
            type="button"
            onClick={onPlaybackClick}
            className="flex items-center justify-center gap-1.5 py-2 px-2.5 rounded-xl border border-[var(--vt-border)] text-xs font-medium hover:bg-[var(--vt-surface-variant)] transition-colors whitespace-nowrap"
          >
            <History className="w-3.5 h-3.5" />
            <span>Playback</span>
          </button>
          <button
            type="button"
            onClick={onAddGeofenceHere}
            className="flex items-center justify-center gap-1.5 py-2 px-2.5 rounded-xl border border-[var(--vt-border)] text-xs font-medium hover:bg-[var(--vt-surface-variant)] transition-colors whitespace-nowrap"
          >
            <MapPinPlus className="w-3.5 h-3.5" />
            <span>Zone</span>
          </button>
          <button
            type="button"
            disabled={!vehicle.hasValidCoordinate}
            onClick={() => openGoogleMapsDirections(dev.latitude, dev.longitude)}
            className="flex items-center justify-center gap-1.5 py-2 px-2.5 rounded-xl bg-[var(--vt-surface-variant)] text-xs font-medium disabled:opacity-40 hover:opacity-90 transition-opacity whitespace-nowrap"
          >
            <Navigation className="w-3.5 h-3.5" />
            <span>Find</span>
          </button>
        </div>
      </div>
    </div>
  );
};

const HistoricalPlaybackCard: React.FC<{
  vehicles: TrackedVehicleUi[];
  playbackState: ReturnType<typeof useViewTrack>['playbackState'];
  useMetricUnits: boolean;
  onSelectVehicleAndLoad: (devId: number, preset: RouteTimePreset) => void;
  onTogglePlayPause: () => void;
  onSeek: (idx: number) => void;
  onCycleSpeed: () => void;
  onExit: () => void;
}> = ({
  vehicles,
  playbackState,
  useMetricUnits,
  onSelectVehicleAndLoad,
  onTogglePlayPause,
  onSeek,
  onCycleSpeed,
  onExit
}) => {
  const activeDeviceId = playbackState.deviceId ?? vehicles[0]?.device.id ?? null;
  const currentPt = playbackState.points[playbackState.currentIndex] ?? null;

  return (
    <div className="absolute bottom-4 inset-x-4 z-20 flex justify-center pointer-events-none">
      <div className="pointer-events-auto w-full max-w-xl rounded-2xl border border-[var(--vt-primary)]/70 bg-[var(--vt-surface)]/95 p-3.5 shadow-2xl space-y-2.5">
        <div className="flex items-center justify-between gap-2">
          <div className="flex items-center gap-2 min-w-0 flex-1 flex-wrap">
            <History className="w-4 h-4 text-[var(--vt-primary)] shrink-0" />
            <select
              value={activeDeviceId ?? ''}
              onChange={(e) => {
                const id = Number(e.target.value);
                if (Number.isFinite(id)) {
                  onSelectVehicleAndLoad(id, playbackState.preset);
                }
              }}
              className="px-2.5 py-1 rounded-lg bg-[var(--vt-surface-variant)] text-xs font-medium border border-[var(--vt-border)] max-w-[160px]"
            >
              {vehicles.map((v) => (
                <option key={v.device.id} value={v.device.id}>
                  {v.device.name}
                </option>
              ))}
            </select>

            <select
              value={playbackState.preset}
              onChange={(e) => {
                if (activeDeviceId !== null) {
                  onSelectVehicleAndLoad(activeDeviceId, e.target.value as RouteTimePreset);
                }
              }}
              className="px-2.5 py-1 rounded-lg bg-[var(--vt-primary-container)] text-[var(--vt-on-primary-container)] text-xs font-semibold border border-[var(--vt-primary)]/40"
            >
              {Object.values(RouteTimePreset).map((preset) => (
                <option key={preset} value={preset}>
                  {ROUTE_TIME_PRESETS[preset].label}
                </option>
              ))}
            </select>
          </div>

          <button
            type="button"
            onClick={onExit}
            aria-label="Exit Playback"
            className="p-1.5 rounded-lg text-[var(--vt-text-muted)] hover:text-[var(--vt-text)] hover:bg-[var(--vt-surface-variant)]"
          >
            <X className="w-4 h-4" />
          </button>
        </div>

        {playbackState.isLoading ? (
          <div className="py-2 text-center text-xs text-[var(--vt-text-muted)]">
            Loading route...
          </div>
        ) : playbackState.errorMessage ? (
          <div className="py-1 text-xs text-[var(--vt-text-muted)]">
            {playbackState.errorMessage}
          </div>
        ) : playbackState.points.length > 0 ? (
          <>
            <input
              type="range"
              min={0}
              max={Math.max(1, playbackState.points.length - 1)}
              value={playbackState.currentIndex}
              onChange={(e) => onSeek(Number(e.target.value))}
              className="w-full accent-cyan-500"
            />
            <div className="flex items-center justify-between gap-2">
              <button
                type="button"
                onClick={onTogglePlayPause}
                className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-[var(--vt-primary-container)] text-[var(--vt-on-primary-container)] text-xs font-semibold whitespace-nowrap"
              >
                {playbackState.isPlaying ? (
                  <>
                    <Pause className="w-3.5 h-3.5" />
                    <span>Pause</span>
                  </>
                ) : (
                  <>
                    <Play className="w-3.5 h-3.5" />
                    <span>Play</span>
                  </>
                )}
              </button>

              {currentPt && (
                <span className="text-xs font-mono text-[var(--vt-text-muted)] truncate text-center">
                  {formatShortClock(currentPt.fixTimeMs)} ·{' '}
                  {useMetricUnits
                    ? `${Math.floor(knotsToKmh(currentPt.speedKnots))} km/h`
                    : `${Math.floor(knotsToMph(currentPt.speedKnots))} mph`}{' '}
                  · {playbackState.currentIndex + 1}/{playbackState.points.length}
                </span>
              )}

              <button
                type="button"
                onClick={onCycleSpeed}
                className="px-2.5 py-1.5 rounded-lg border border-[var(--vt-border)] text-xs font-mono font-semibold hover:bg-[var(--vt-surface-variant)] whitespace-nowrap"
              >
                {playbackState.speedMultiplier}x
              </button>
            </div>
          </>
        ) : null}
      </div>
    </div>
  );
};

const SaveGeofenceModal: React.FC<{
  center: MapLatLng;
  radiusMeters: number;
  vehicles: TrackedVehicleUi[];
  onSave: (params: {
    name: string;
    description: string;
    alertOnEnter: boolean;
    alertOnExit: boolean;
    assignedDeviceId: number | null;
    syncToServer: boolean;
  }) => Promise<void>;
  onDismiss: () => void;
}> = ({ center, radiusMeters, vehicles, onSave, onDismiss }) => {
  const [name, setName] = useState('');
  const [description, setDescription] = useState('');
  const [alertOnEnter, setAlertOnEnter] = useState(true);
  const [alertOnExit, setAlertOnExit] = useState(true);
  const [assignedDeviceId, setAssignedDeviceId] = useState<number | null>(null);
  const [syncToServer, setSyncToServer] = useState(true);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!name.trim()) return;
    if (
      (alertOnEnter || alertOnExit) &&
      typeof Notification !== 'undefined' &&
      Notification.permission === 'default'
    ) {
      Notification.requestPermission().catch(() => {});
    }
    await onSave({
      name,
      description,
      alertOnEnter,
      alertOnExit,
      assignedDeviceId,
      syncToServer
    });
  };

  return (
    <ModalShell open onClose={onDismiss} title="Save Geofence Zone">
      <form onSubmit={handleSubmit} className="space-y-3.5">
        <p className="text-xs font-mono text-[var(--vt-primary)]">
          {center.latitude.toFixed(5)}, {center.longitude.toFixed(5)} · Radius{' '}
          {Math.round(radiusMeters)} m
        </p>

        <div>
          <label className="block text-xs font-medium text-[var(--vt-text-muted)] mb-1">
            Zone Name
          </label>
          <input
            type="text"
            value={name}
            onChange={(e) => setName(e.target.value)}
            placeholder="e.g. Main Warehouse"
            autoFocus
            className="w-full px-3.5 py-2 text-sm rounded-xl border border-[var(--vt-border)] bg-[var(--vt-bg)] text-[var(--vt-text)] focus:outline-none focus:ring-2 focus:ring-cyan-500"
          />
        </div>

        <div>
          <label className="block text-xs font-medium text-[var(--vt-text-muted)] mb-1">
            Notes (Optional)
          </label>
          <input
            type="text"
            value={description}
            onChange={(e) => setDescription(e.target.value)}
            className="w-full px-3.5 py-2 text-sm rounded-xl border border-[var(--vt-border)] bg-[var(--vt-bg)] text-[var(--vt-text)] focus:outline-none focus:ring-2 focus:ring-cyan-500"
          />
        </div>

        <div className="space-y-2 pt-1 text-sm">
          <label className="flex items-center gap-2 cursor-pointer">
            <input
              type="checkbox"
              checked={alertOnEnter}
              onChange={(e) => setAlertOnEnter(e.target.checked)}
              className="w-4 h-4 accent-cyan-500"
            />
            <span>Notify on Enter</span>
          </label>
          <label className="flex items-center gap-2 cursor-pointer">
            <input
              type="checkbox"
              checked={alertOnExit}
              onChange={(e) => setAlertOnExit(e.target.checked)}
              className="w-4 h-4 accent-cyan-500"
            />
            <span>Notify on Exit</span>
          </label>
          <label className="flex items-center gap-2 cursor-pointer">
            <input
              type="checkbox"
              checked={syncToServer}
              onChange={(e) => setSyncToServer(e.target.checked)}
              className="w-4 h-4 accent-cyan-500"
            />
            <span>Also sync to Traccar</span>
          </label>
        </div>

        {vehicles.length > 0 && (
          <div>
            <label className="block text-xs font-medium text-[var(--vt-text-muted)] mb-1">
              Monitor Vehicle
            </label>
            <select
              value={assignedDeviceId ?? ''}
              onChange={(e) => {
                const val = e.target.value;
                setAssignedDeviceId(val ? Number(val) : null);
              }}
              className="w-full px-3.5 py-2 text-sm rounded-xl border border-[var(--vt-border)] bg-[var(--vt-bg)] text-[var(--vt-text)]"
            >
              <option value="">All Vehicles</option>
              {vehicles.map((v) => (
                <option key={v.device.id} value={v.device.id}>
                  {v.device.name}
                </option>
              ))}
            </select>
          </div>
        )}

        <div className="flex justify-end gap-2 pt-2">
          <button
            type="button"
            onClick={onDismiss}
            className="px-4 py-2 text-sm font-medium rounded-lg border border-[var(--vt-border)] hover:bg-[var(--vt-surface-variant)] transition-colors"
          >
            Cancel
          </button>
          <button
            type="submit"
            disabled={!name.trim()}
            className="px-4 py-2 text-sm font-semibold rounded-lg bg-[var(--vt-primary)] text-[var(--vt-on-primary)] disabled:opacity-40 hover:opacity-90 transition-opacity"
          >
            Save Zone
          </button>
        </div>
      </form>
    </ModalShell>
  );
};
