import React, { useState } from 'react';
import { BellRing, LocateFixed, Map, MapPinPlus, Trash2 } from 'lucide-react';
import { GeofenceEntity, MapLatLng } from '../types/viewtrack';
import { useViewTrack } from '../context/ViewTrackContext';

export const GeofencesScreen: React.FC<{
  onNavigateToMap: () => void;
}> = ({ onNavigateToMap }) => {
  const {
    geofences,
    vehicles,
    startGeofencePlacement,
    focusOnLatLng,
    toggleGeofence,
    deleteGeofence
  } = useViewTrack();

  const [notifPermission, setNotifPermission] = useState<NotificationPermission>(() =>
    typeof Notification !== 'undefined' ? Notification.permission : 'granted'
  );

  const handleRequestNotifications = async () => {
    if (typeof Notification === 'undefined') return;
    try {
      const res = await Notification.requestPermission();
      setNotifPermission(res);
    } catch {
      // Ignore permission rejection
    }
  };

  const handlePlaceOnMap = () => {
    const firstValid = vehicles.find((v) => v.hasValidCoordinate);
    const center: MapLatLng | null = firstValid
      ? { latitude: firstValid.device.latitude, longitude: firstValid.device.longitude }
      : null;
    startGeofencePlacement(center);
    onNavigateToMap();
  };

  const handleFocusOnMap = (zone: GeofenceEntity) => {
    focusOnLatLng({ latitude: zone.centerLat, longitude: zone.centerLng });
    onNavigateToMap();
  };

  return (
    <div className="relative h-full w-full overflow-y-auto px-4 pb-24">
      <div className="max-w-3xl mx-auto pt-3 space-y-3">
        {typeof Notification !== 'undefined' && notifPermission !== 'granted' && (
          <div className="rounded-2xl border border-amber-500/60 bg-amber-500/15 p-3.5 flex items-center gap-3">
            <BellRing className="w-5 h-5 text-amber-500 shrink-0" />
            <div className="flex-1 min-w-0">
              <div className="text-sm font-semibold">Enable Zone Notifications</div>
              <p className="text-xs text-[var(--vt-text-muted)]">
                Grant browser notification access to receive alerts when vehicles enter or leave a
                geofence.
              </p>
            </div>
            <button
              type="button"
              onClick={handleRequestNotifications}
              className="px-3.5 py-2 rounded-xl bg-[var(--vt-primary)] text-[var(--vt-on-primary)] text-xs font-semibold shrink-0 hover:opacity-90"
            >
              Allow
            </button>
          </div>
        )}

        {geofences.length === 0 ? (
          <div className="mt-6 rounded-2xl border border-[var(--vt-border)] bg-[var(--vt-surface)] p-6 text-center space-y-3">
            <LocateFixed className="w-11 h-11 mx-auto text-[var(--vt-primary)]" />
            <h2 className="text-lg font-semibold font-display">No Geofence Zones Yet</h2>
            <p className="text-sm text-[var(--vt-text-muted)] max-w-md mx-auto">
              Create a geofence directly on the map and get instant alerts when vehicles enter or
              exit.
            </p>
            <button
              type="button"
              onClick={handlePlaceOnMap}
              className="inline-flex items-center gap-2 px-5 py-2.5 rounded-xl bg-[var(--vt-primary)] text-[var(--vt-on-primary)] text-sm font-semibold hover:opacity-90 transition-opacity"
            >
              <MapPinPlus className="w-4 h-4" />
              <span>Create Geofence on Map</span>
            </button>
          </div>
        ) : (
          <div className="space-y-2.5">
            {geofences.map((zone) => {
              const assignedVehicle =
                vehicles.find((v) => v.device.id === zone.assignedDeviceId)?.device.name ||
                'All Vehicles';
              const triggers = [
                zone.alertOnEnter ? 'On Enter' : null,
                zone.alertOnExit ? 'On Exit' : null
              ].filter(Boolean);

              return (
                <div
                  key={zone.id}
                  className="rounded-2xl border bg-[var(--vt-surface)] p-4 space-y-2.5"
                  style={{
                    borderColor: zone.isEnabled ? 'rgba(6, 182, 212, 0.5)' : 'var(--vt-border)'
                  }}
                >
                  <div className="flex items-center justify-between gap-3">
                    <div className="min-w-0 flex-1">
                      <h3 className="text-base font-semibold font-display truncate">{zone.name}</h3>
                      <p className="text-xs font-medium text-[var(--vt-primary)]">
                        Radius {Math.round(zone.radiusMeters)} m • {assignedVehicle}
                      </p>
                    </div>
                    <label className="relative inline-flex items-center cursor-pointer shrink-0">
                      <input
                        type="checkbox"
                        checked={zone.isEnabled}
                        onChange={() => toggleGeofence(zone)}
                        className="sr-only peer"
                        aria-label={`Toggle ${zone.name}`}
                      />
                      <div className="w-11 h-6 bg-[var(--vt-surface-variant)] border border-[var(--vt-border)] rounded-full peer peer-checked:bg-[var(--vt-primary)] after:content-[''] after:absolute after:top-0.5 after:left-0.5 after:bg-white after:rounded-full after:h-5 after:w-5 after:transition-all peer-checked:after:translate-x-5" />
                    </label>
                  </div>

                  {zone.description.trim() && (
                    <p className="text-xs text-[var(--vt-text-muted)]">{zone.description}</p>
                  )}

                  <p className="text-xs text-[var(--vt-text-muted)]">
                    Alerts: {triggers.length > 0 ? triggers.join(' • ') : 'Disabled'}
                  </p>

                  <div className="flex items-center justify-between pt-1">
                    <button
                      type="button"
                      onClick={() => handleFocusOnMap(zone)}
                      className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg border border-[var(--vt-border)] text-xs font-semibold hover:bg-[var(--vt-surface-variant)] transition-colors"
                    >
                      <Map className="w-3.5 h-3.5 text-[var(--vt-primary)]" />
                      <span>Show on Map</span>
                    </button>
                    <button
                      type="button"
                      onClick={() => deleteGeofence(zone)}
                      aria-label={`Delete ${zone.name}`}
                      className="p-2 rounded-lg text-red-500 hover:bg-red-500/10 transition-colors"
                    >
                      <Trash2 className="w-4 h-4" />
                    </button>
                  </div>
                </div>
              );
            })}
          </div>
        )}
      </div>

      <button
        type="button"
        onClick={handlePlaceOnMap}
        aria-label="Add Geofence on Map"
        className="fixed right-5 bottom-20 md:bottom-6 z-20 inline-flex items-center gap-2 px-4 py-3.5 rounded-2xl bg-[var(--vt-primary)] text-[var(--vt-on-primary)] shadow-xl hover:opacity-90 transition-opacity font-semibold text-sm"
      >
        <MapPinPlus className="w-5 h-5" />
        <span className="hidden sm:inline">New Zone</span>
      </button>
    </div>
  );
};
