import React, { useMemo, useState } from 'react';
import {
  Car,
  Edit3,
  History,
  MapPin,
  MoreVertical,
  Navigation,
  OctagonX,
  Phone,
  Plus,
  Power,
  Search,
  Share2,
  UserPlus,
  X
} from 'lucide-react';
import {
  DeviceEntity,
  MOVEMENT_STATE_LABELS,
  MovementState,
  TrackedVehicleUi,
  VehicleSymbol
} from '../types/viewtrack';
import { useViewTrack } from '../context/ViewTrackContext';
import { formatLocalTime } from '../domain/trackingMath';
import {
  AddDeviceDialog,
  AssignDriverDialog,
  callDriverPhone,
  EngineCommandConfirmDialog,
  getStatusHex,
  openGoogleMapsDirections,
  shareVehicleLocation,
  VehicleSymbolIcon
} from '../components/CommonComponents';
import { EnginePinVerifyDialog } from '../components/SecurityGate';

enum FleetStatusFilter {
  ALL = 'ALL',
  MOVING = 'MOVING',
  PARKED = 'PARKED',
  ENGINE_CUT = 'ENGINE_CUT',
  OFFLINE = 'OFFLINE'
}

const FILTER_LABELS: Record<FleetStatusFilter, string> = {
  [FleetStatusFilter.ALL]: 'All',
  [FleetStatusFilter.MOVING]: 'Moving',
  [FleetStatusFilter.PARKED]: 'Parked',
  [FleetStatusFilter.ENGINE_CUT]: 'Engine Cut',
  [FleetStatusFilter.OFFLINE]: 'Offline'
};

export const FleetScreen: React.FC<{
  onLocateOnMap: (deviceId: number) => void;
  onOpenPlayback: (deviceId: number) => void;
  onOpenConnectDialog: () => void;
}> = ({ onLocateOnMap, onOpenPlayback, onOpenConnectDialog }) => {
  const {
    vehicles,
    connectionStatus,
    commandBusyDeviceId,
    config,
    verifyEnginePin,
    sendEngineCommand,
    saveDriverAssignment,
    removeDriverAssignment,
    addDevice
  } = useViewTrack();

  const [showAddDeviceDialog, setShowAddDeviceDialog] = useState(false);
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
  const [searchQuery, setSearchQuery] = useState('');
  const [activeFilter, setActiveFilter] = useState<FleetStatusFilter>(FleetStatusFilter.ALL);
  const [localToast, setLocalToast] = useState<string | null>(null);

  const isConnected = connectionStatus.status === 'connected';
  const hasCustomEnginePin = config.enginePinHash.trim().length > 0;

  const counts = useMemo(() => {
    const moving = vehicles.filter((v) => v.movementState === MovementState.MOVING).length;
    const parkedShort = vehicles.filter(
      (v) => v.movementState === MovementState.PARKED_UNDER_15M
    ).length;
    const parkedLong = vehicles.filter(
      (v) => v.movementState === MovementState.PARKED_OVER_15M
    ).length;
    const engineCut = vehicles.filter((v) => v.device.engineCut).length;
    const offline = vehicles.filter(
      (v) => v.device.status.toLowerCase() === 'offline'
    ).length;
    return { moving, parkedShort, parkedLong, engineCut, offline };
  }, [vehicles]);

  const filteredVehicles = useMemo(() => {
    const q = searchQuery.trim().toLowerCase();
    return vehicles.filter((v) => {
      const matchesFilter = (() => {
        switch (activeFilter) {
          case FleetStatusFilter.ALL:
            return true;
          case FleetStatusFilter.MOVING:
            return v.movementState === MovementState.MOVING;
          case FleetStatusFilter.PARKED:
            return v.movementState !== MovementState.MOVING;
          case FleetStatusFilter.ENGINE_CUT:
            return v.device.engineCut;
          case FleetStatusFilter.OFFLINE:
            return v.device.status.toLowerCase() === 'offline';
        }
      })();
      const matchesQuery =
        q === '' ||
        v.device.name.toLowerCase().includes(q) ||
        v.device.uniqueId.toLowerCase().includes(q) ||
        v.driverName.toLowerCase().includes(q) ||
        v.driverPhone.toLowerCase().includes(q);
      return matchesFilter && matchesQuery;
    });
  }, [vehicles, searchQuery, activeFilter]);

  const triggerToast = (msg: string) => {
    setLocalToast(msg);
    window.setTimeout(() => {
      setLocalToast((curr) => (curr === msg ? null : curr));
    }, 3000);
  };

  return (
    <div className="relative h-full w-full overflow-y-auto px-3 sm:px-6 pb-24">
      <div className="max-w-3xl mx-auto pt-3 space-y-3">
        {/* Search & Filter Controls */}
        {vehicles.length > 0 && (
          <div className="space-y-2">
            <div className="relative">
              <Search className="w-4 h-4 absolute left-3.5 top-1/2 -translate-y-1/2 text-[var(--vt-text-muted)]" />
              <input
                type="text"
                value={searchQuery}
                onChange={(e) => setSearchQuery(e.target.value)}
                placeholder="Search vehicle, ID, or driver"
                className="w-full pl-10 pr-10 py-2.5 text-sm rounded-xl border border-[var(--vt-border)] bg-[var(--vt-surface)] text-[var(--vt-text)] focus:outline-none focus:ring-2 focus:ring-cyan-500"
              />
              {searchQuery && (
                <button
                  type="button"
                  onClick={() => setSearchQuery('')}
                  aria-label="Clear search"
                  className="absolute right-2.5 top-1/2 -translate-y-1/2 p-1 text-[var(--vt-text-muted)] hover:text-[var(--vt-text)]"
                >
                  <X className="w-4 h-4" />
                </button>
              )}
            </div>

            <div className="flex items-center gap-2 overflow-x-auto pb-1">
              {(Object.values(FleetStatusFilter) as FleetStatusFilter[]).map((filter) => {
                const count = (() => {
                  switch (filter) {
                    case FleetStatusFilter.ALL:
                      return vehicles.length;
                    case FleetStatusFilter.MOVING:
                      return counts.moving;
                    case FleetStatusFilter.PARKED:
                      return counts.parkedShort + counts.parkedLong;
                    case FleetStatusFilter.ENGINE_CUT:
                      return counts.engineCut;
                    case FleetStatusFilter.OFFLINE:
                      return counts.offline;
                  }
                })();
                const active = activeFilter === filter;
                return (
                  <button
                    key={filter}
                    type="button"
                    onClick={() => setActiveFilter(filter)}
                    className={`px-3 py-1.5 rounded-lg text-xs font-semibold border transition-colors whitespace-nowrap shrink-0 ${
                      active
                        ? 'bg-[var(--vt-primary-container)] border-[var(--vt-primary)] text-[var(--vt-on-primary-container)]'
                        : 'bg-[var(--vt-surface)] border-[var(--vt-border)] text-[var(--vt-text-muted)] hover:text-[var(--vt-text)]'
                    }`}
                  >
                    {FILTER_LABELS[filter]} ({count})
                  </button>
                );
              })}
            </div>
          </div>
        )}

        {/* Vehicle List or Empty States */}
        {vehicles.length === 0 ? (
          <div className="mt-6 rounded-2xl border border-[var(--vt-border)] bg-[var(--vt-surface)] p-6 text-center space-y-3">
            <Car className="w-11 h-11 mx-auto text-[var(--vt-primary)]" />
            <h2 className="text-lg font-semibold font-display">
              {isConnected ? 'No Traccar Vehicles Registered' : 'Connect Your Traccar Account'}
            </h2>
            <p className="text-sm text-[var(--vt-text-muted)] max-w-md mx-auto">
              {isConnected
                ? 'Click Add Vehicle to register a new tracker IMEI on your Traccar account.'
                : 'Sign in with your Traccar username and password to sync your fleet and store telemetry locally.'}
            </p>
            <div>
              {!isConnected ? (
                <button
                  type="button"
                  onClick={onOpenConnectDialog}
                  className="px-5 py-2.5 rounded-xl bg-[var(--vt-primary)] text-[var(--vt-on-primary)] text-sm font-semibold hover:opacity-90 transition-opacity"
                >
                  Sign In
                </button>
              ) : (
                <button
                  type="button"
                  onClick={() => setShowAddDeviceDialog(true)}
                  className="px-5 py-2.5 rounded-xl bg-[var(--vt-primary)] text-[var(--vt-on-primary)] text-sm font-semibold hover:opacity-90 transition-opacity"
                >
                  Add Vehicle
                </button>
              )}
            </div>
          </div>
        ) : filteredVehicles.length === 0 ? (
          <div className="mt-4 rounded-2xl border border-[var(--vt-border)] bg-[var(--vt-surface)] p-5 text-center space-y-2">
            <Search className="w-6 h-6 mx-auto text-[var(--vt-primary)]" />
            <p className="text-sm font-semibold">No matching vehicles</p>
            <button
              type="button"
              onClick={() => {
                setSearchQuery('');
                setActiveFilter(FleetStatusFilter.ALL);
              }}
              className="text-xs font-semibold text-[var(--vt-primary)] hover:underline"
            >
              Reset Search &amp; Filters
            </button>
          </div>
        ) : (
          <div className="space-y-2">
            {filteredVehicles.map((vehicle) => (
              <FleetVehicleCard
                key={vehicle.device.id}
                vehicle={vehicle}
                isCommandBusy={commandBusyDeviceId === vehicle.device.id}
                onLocate={() => onLocateOnMap(vehicle.device.id)}
                onPlayback={() => onOpenPlayback(vehicle.device.id)}
                onEditDriver={() => setEditingDriverVehicle(vehicle)}
                onCutEngine={() => setPendingEngineDialog({ device: vehicle.device, cut: true })}
                onStartEngine={() => setPendingEngineDialog({ device: vehicle.device, cut: false })}
                onFeedback={triggerToast}
              />
            ))}
          </div>
        )}
      </div>

      {/* Add Device FAB */}
      {isConnected && (
        <button
          type="button"
          onClick={() => setShowAddDeviceDialog(true)}
          aria-label="Register Device"
          className="fixed right-5 bottom-20 md:bottom-6 z-20 inline-flex items-center gap-2 px-4 py-3.5 rounded-2xl bg-[var(--vt-primary)] text-[var(--vt-on-primary)] shadow-xl hover:opacity-90 transition-opacity font-semibold text-sm"
        >
          <Plus className="w-5 h-5" />
          <span className="hidden sm:inline">Add Vehicle</span>
        </button>
      )}

      {localToast && (
        <div className="fixed bottom-24 left-1/2 -translate-x-1/2 z-40 px-4 py-2 rounded-xl bg-[var(--vt-surface)] border border-[var(--vt-border)] shadow-xl text-xs font-medium">
          {localToast}
        </div>
      )}

      {showAddDeviceDialog && (
        <AddDeviceDialog
          onAdd={(name: string, uniqueId: string, symbol: VehicleSymbol) => {
            setShowAddDeviceDialog(false);
            addDevice(name, uniqueId, symbol);
          }}
          onDismiss={() => setShowAddDeviceDialog(false)}
        />
      )}

      {editingDriverVehicle && (
        <AssignDriverDialog
          vehicleName={editingDriverVehicle.device.name}
          currentName={editingDriverVehicle.driverName}
          currentPhone={editingDriverVehicle.driverPhone}
          onSave={(name, phone) => {
            const devId = editingDriverVehicle.device.id;
            setEditingDriverVehicle(null);
            saveDriverAssignment(devId, name, phone);
          }}
          onRemove={() => {
            const devId = editingDriverVehicle.device.id;
            setEditingDriverVehicle(null);
            removeDriverAssignment(devId);
          }}
          onDismiss={() => setEditingDriverVehicle(null)}
        />
      )}

      {pendingEngineDialog && (
        <EngineCommandConfirmDialog
          deviceName={pendingEngineDialog.device.name}
          isCutCommand={pendingEngineDialog.cut}
          requireLockNotice={config.engineLockEnabled && hasCustomEnginePin}
          onConfirm={() => {
            const { device, cut } = pendingEngineDialog;
            setPendingEngineDialog(null);
            if (config.engineLockEnabled && hasCustomEnginePin) {
              setPinError(null);
              setPendingPinChallenge({ device, cut });
            } else {
              sendEngineCommand(device, cut);
            }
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
              sendEngineCommand(target.device, target.cut);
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
    </div>
  );
};

const FleetVehicleCard: React.FC<{
  vehicle: TrackedVehicleUi;
  isCommandBusy: boolean;
  onLocate: () => void;
  onPlayback: () => void;
  onEditDriver: () => void;
  onCutEngine: () => void;
  onStartEngine: () => void;
  onFeedback: (msg: string) => void;
}> = ({
  vehicle,
  isCommandBusy,
  onLocate,
  onPlayback,
  onEditDriver,
  onCutEngine,
  onStartEngine,
  onFeedback
}) => {
  const [menuOpen, setMenuOpen] = useState(false);
  const dev = vehicle.device;
  const statusColor = getStatusHex(vehicle.movementState);
  const hasDriver = vehicle.driverName.trim() !== '' || vehicle.driverPhone.trim() !== '';
  const statusLabel = vehicle.parkedDurationText || MOVEMENT_STATE_LABELS[vehicle.movementState];
  const metaParts = [
    statusLabel,
    vehicle.driverName.trim() || dev.uniqueId,
    formatLocalTime(dev.lastUpdateMs)
  ];

  return (
    <div className="rounded-2xl border border-[var(--vt-border)] bg-[var(--vt-surface)] px-3 py-2.5">
      {/* Row 1: Header & telemetry */}
      <div className="flex items-center gap-2.5">
        <button
          type="button"
          onClick={onLocate}
          disabled={!vehicle.hasValidCoordinate}
          className="flex-1 min-w-0 flex items-center gap-2.5 text-left rounded-lg hover:bg-[var(--vt-surface-variant)]/50 p-1 -m-1 transition-colors disabled:opacity-60"
        >
          <div
            className="w-9 h-9 rounded-full flex items-center justify-center shrink-0"
            style={{ backgroundColor: `${statusColor}28`, color: statusColor }}
          >
            <VehicleSymbolIcon symbol={dev.vehicleSymbol} className="w-4 h-4" />
          </div>
          <div className="min-w-0 flex-1">
            <div className="flex items-center gap-1.5">
              <span className="text-sm font-semibold truncate">{dev.name}</span>
              <span
                className="w-2 h-2 rounded-full shrink-0"
                style={{ backgroundColor: statusColor }}
              />
            </div>
            <p className="text-[11px] text-[var(--vt-text-muted)] truncate">
              {metaParts.join(' • ')}
            </p>
          </div>
          <span className="text-sm font-bold font-mono text-[var(--vt-primary)] whitespace-nowrap shrink-0">
            {vehicle.formattedSpeed}
          </span>
        </button>

        {vehicle.driverPhone.trim() ? (
          <button
            type="button"
            onClick={() => callDriverPhone(vehicle.driverName, vehicle.driverPhone, onFeedback)}
            aria-label="Call driver"
            title={`Call ${vehicle.driverName || 'driver'}`}
            className="p-2 rounded-lg text-emerald-500 hover:bg-emerald-500/10 transition-colors shrink-0"
          >
            <Phone className="w-4 h-4" />
          </button>
        ) : (
          <button
            type="button"
            onClick={onEditDriver}
            aria-label="Assign driver"
            title="Assign driver"
            className="p-2 rounded-lg text-[var(--vt-text-muted)] hover:text-[var(--vt-text)] hover:bg-[var(--vt-surface-variant)] transition-colors shrink-0"
          >
            <UserPlus className="w-4 h-4" />
          </button>
        )}
      </div>

      {/* Row 2: Action bar */}
      <div className="flex items-center gap-1 mt-2 pt-1.5 border-t border-[var(--vt-border)]/60">
        <button
          type="button"
          onClick={onLocate}
          disabled={!vehicle.hasValidCoordinate}
          title="Show on map"
          aria-label="Show on map"
          className="p-2 rounded-lg text-[var(--vt-text-muted)] hover:text-[var(--vt-text)] hover:bg-[var(--vt-surface-variant)] disabled:opacity-40 transition-colors"
        >
          <MapPin className="w-4 h-4" />
        </button>
        <button
          type="button"
          onClick={onPlayback}
          title="Route playback"
          aria-label="Route playback"
          className="p-2 rounded-lg text-[var(--vt-text-muted)] hover:text-[var(--vt-text)] hover:bg-[var(--vt-surface-variant)] transition-colors"
        >
          <History className="w-4 h-4" />
        </button>
        <button
          type="button"
          onClick={() => openGoogleMapsDirections(dev.latitude, dev.longitude)}
          disabled={!vehicle.hasValidCoordinate}
          title="Find in Google Maps"
          aria-label="Find in Google Maps"
          className="p-2 rounded-lg text-[var(--vt-text-muted)] hover:text-[var(--vt-text)] hover:bg-[var(--vt-surface-variant)] disabled:opacity-40 transition-colors"
        >
          <Navigation className="w-4 h-4" />
        </button>
        <button
          type="button"
          onClick={() =>
            shareVehicleLocation({
              vehicleName: dev.name,
              latitude: dev.latitude,
              longitude: dev.longitude,
              formattedSpeed: vehicle.formattedSpeed,
              statusLabel,
              lastUpdateMs: dev.lastUpdateMs,
              onFeedback
            })
          }
          disabled={!vehicle.hasValidCoordinate}
          title="Share live location"
          aria-label="Share live location"
          className="p-2 rounded-lg text-[var(--vt-primary)] hover:bg-cyan-500/10 disabled:opacity-40 transition-colors"
        >
          <Share2 className="w-4 h-4" />
        </button>

        <div className="flex-1" />

        <button
          type="button"
          disabled={isCommandBusy}
          onClick={dev.engineCut ? onStartEngine : onCutEngine}
          className={`inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg text-xs font-semibold text-white disabled:opacity-40 hover:opacity-90 transition-opacity whitespace-nowrap shrink-0 ${
            dev.engineCut ? 'bg-emerald-500' : 'bg-red-500'
          }`}
        >
          {dev.engineCut ? <Power className="w-3.5 h-3.5" /> : <OctagonX className="w-3.5 h-3.5" />}
          <span>{dev.engineCut ? 'Start' : 'Cut'}</span>
        </button>

        <div className="relative">
          <button
            type="button"
            onClick={() => setMenuOpen((o) => !o)}
            aria-label="More vehicle actions"
            className="p-2 rounded-lg text-[var(--vt-text-muted)] hover:text-[var(--vt-text)] hover:bg-[var(--vt-surface-variant)] transition-colors"
          >
            <MoreVertical className="w-4 h-4" />
          </button>

          {menuOpen && (
            <>
              <div
                className="fixed inset-0 z-30"
                onClick={() => setMenuOpen(false)}
                aria-hidden="true"
              />
              <div className="absolute right-0 bottom-full mb-1 z-40 w-44 rounded-xl border border-[var(--vt-border)] bg-[var(--vt-surface)] shadow-xl py-1 text-xs">
                <button
                  type="button"
                  onClick={() => {
                    setMenuOpen(false);
                    onEditDriver();
                  }}
                  className="w-full flex items-center gap-2 px-3 py-2 hover:bg-[var(--vt-surface-variant)] text-left"
                >
                  {hasDriver ? (
                    <Edit3 className="w-3.5 h-3.5" />
                  ) : (
                    <UserPlus className="w-3.5 h-3.5" />
                  )}
                  <span>{hasDriver ? 'Edit Driver' : 'Assign Driver'}</span>
                </button>
                <button
                  type="button"
                  disabled={isCommandBusy}
                  onClick={() => {
                    setMenuOpen(false);
                    onCutEngine();
                  }}
                  className="w-full flex items-center gap-2 px-3 py-2 hover:bg-[var(--vt-surface-variant)] text-left text-red-500 disabled:opacity-40"
                >
                  <OctagonX className="w-3.5 h-3.5" />
                  <span>Cut Engine</span>
                </button>
                <button
                  type="button"
                  disabled={isCommandBusy}
                  onClick={() => {
                    setMenuOpen(false);
                    onStartEngine();
                  }}
                  className="w-full flex items-center gap-2 px-3 py-2 hover:bg-[var(--vt-surface-variant)] text-left text-emerald-500 disabled:opacity-40"
                >
                  <Power className="w-3.5 h-3.5" />
                  <span>Start Engine</span>
                </button>
              </div>
            </>
          )}
        </div>
      </div>
    </div>
  );
};
