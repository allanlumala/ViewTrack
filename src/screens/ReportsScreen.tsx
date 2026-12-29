import React, { useEffect, useState } from 'react';
import {
  BarChart3,
  Car,
  Check,
  ChevronDown,
  History,
  Loader2,
  Navigation,
  RefreshCw
} from 'lucide-react';
import {
  REPORT_RANGE_LABELS,
  ReportRangePreset,
  TraccarStopReport,
  TraccarTripReport
} from '../types/viewtrack';
import { useViewTrack } from '../context/ViewTrackContext';
import {
  formatDurationShort,
  formatShortClock,
  knotsToKmh,
  knotsToMph,
  parseIsoTimestamp
} from '../domain/trackingMath';
import { openGoogleMapsDirections } from '../components/CommonComponents';

enum ReportsSection {
  TRIPS = 'TRIPS',
  STOPS = 'STOPS'
}

export const ReportsScreen: React.FC<{
  onNavigateToMap: () => void;
}> = ({ onNavigateToMap }) => {
  const {
    vehicles,
    selectedDeviceId,
    reportsState,
    config,
    loadReportsForDevice,
    selectDevice,
    openTripPlayback
  } = useViewTrack();

  const [activeSection, setActiveSection] = useState<ReportsSection>(ReportsSection.TRIPS);
  const [deviceMenuOpen, setDeviceMenuOpen] = useState(false);

  const effectiveDeviceId =
    reportsState.selectedDeviceId ?? selectedDeviceId ?? vehicles[0]?.device.id ?? null;
  const selectedVehicle = vehicles.find((v) => v.device.id === effectiveDeviceId) ?? null;

  useEffect(() => {
    if (
      effectiveDeviceId !== null &&
      reportsState.selectedDeviceId !== effectiveDeviceId &&
      !reportsState.isLoading
    ) {
      loadReportsForDevice(effectiveDeviceId, reportsState.rangePreset);
    }
  }, [
    effectiveDeviceId,
    reportsState.selectedDeviceId,
    reportsState.isLoading,
    reportsState.rangePreset,
    loadReportsForDevice
  ]);

  const useMetricUnits = config.useMetricUnits;

  return (
    <div className="h-full w-full overflow-y-auto px-4 pb-10">
      <div className="max-w-3xl mx-auto pt-3 space-y-3">
        {/* Vehicle Picker & Refresh */}
        <div className="flex items-center gap-2">
          <div className="relative flex-1 min-w-0">
            <button
              type="button"
              disabled={vehicles.length === 0}
              onClick={() => setDeviceMenuOpen((o) => !o)}
              className="w-full h-12 px-3 rounded-xl border border-[var(--vt-border)] bg-[var(--vt-surface)] flex items-center justify-between gap-2 text-left disabled:opacity-50"
            >
              <span className="flex items-center gap-2 min-w-0">
                <Car className="w-4 h-4 text-[var(--vt-primary)] shrink-0" />
                <span className="text-sm font-semibold truncate">
                  {selectedVehicle?.device.name || 'No vehicle selected'}
                </span>
              </span>
              <ChevronDown className="w-4 h-4 text-[var(--vt-text-muted)] shrink-0" />
            </button>

            {deviceMenuOpen && (
              <>
                <div
                  className="fixed inset-0 z-30"
                  onClick={() => setDeviceMenuOpen(false)}
                  aria-hidden="true"
                />
                <div className="absolute left-0 right-0 top-full mt-1 z-40 rounded-xl border border-[var(--vt-border)] bg-[var(--vt-surface)] shadow-xl max-h-64 overflow-y-auto py-1">
                  {vehicles.map((v) => {
                    const isSelected = v.device.id === effectiveDeviceId;
                    return (
                      <button
                        key={v.device.id}
                        type="button"
                        onClick={() => {
                          setDeviceMenuOpen(false);
                          loadReportsForDevice(v.device.id, reportsState.rangePreset);
                        }}
                        className="w-full flex items-center justify-between gap-2 px-3 py-2.5 text-sm hover:bg-[var(--vt-surface-variant)] text-left"
                      >
                        <span className="truncate">{v.device.name}</span>
                        {isSelected && <Check className="w-4 h-4 text-[var(--vt-primary)] shrink-0" />}
                      </button>
                    );
                  })}
                </div>
              </>
            )}
          </div>

          <button
            type="button"
            disabled={reportsState.isLoading || effectiveDeviceId === null}
            onClick={() => loadReportsForDevice(effectiveDeviceId, reportsState.rangePreset)}
            aria-label="Refresh reports"
            className="h-12 w-12 rounded-xl border border-[var(--vt-border)] bg-[var(--vt-surface)] flex items-center justify-center text-[var(--vt-text)] hover:bg-[var(--vt-surface-variant)] disabled:opacity-40 transition-colors shrink-0"
          >
            {reportsState.isLoading ? (
              <Loader2 className="w-5 h-5 animate-spin text-[var(--vt-primary)]" />
            ) : (
              <RefreshCw className="w-5 h-5" />
            )}
          </button>
        </div>

        {/* Date Range Chips */}
        <div className="flex items-center gap-2 overflow-x-auto pb-1">
          {(Object.values(ReportRangePreset) as ReportRangePreset[]).map((preset) => {
            const active = reportsState.rangePreset === preset;
            return (
              <button
                key={preset}
                type="button"
                onClick={() => loadReportsForDevice(effectiveDeviceId, preset)}
                className={`px-3.5 py-1.5 rounded-lg text-xs font-semibold border transition-colors whitespace-nowrap shrink-0 ${
                  active
                    ? 'bg-[var(--vt-primary-container)] border-[var(--vt-primary)] text-[var(--vt-on-primary-container)]'
                    : 'bg-[var(--vt-surface)] border-[var(--vt-border)] text-[var(--vt-text-muted)] hover:text-[var(--vt-text)]'
                }`}
              >
                {REPORT_RANGE_LABELS[preset]}
              </button>
            );
          })}
        </div>

        {vehicles.length === 0 ? (
          <div className="mt-6 rounded-2xl border border-[var(--vt-border)] bg-[var(--vt-surface)] p-6 text-center space-y-2">
            <BarChart3 className="w-11 h-11 mx-auto text-[var(--vt-primary)]" />
            <h2 className="text-lg font-semibold font-display">No Vehicles Available</h2>
            <p className="text-sm text-[var(--vt-text-muted)] max-w-md mx-auto">
              Sign in and sync a vehicle to view daily summaries, trips, and stop durations.
            </p>
          </div>
        ) : (
          <div className="space-y-3">
            {/* Summary Metrics Card */}
            <SummaryMetricsCard
              rangeLabel={REPORT_RANGE_LABELS[reportsState.rangePreset]}
              summary={reportsState.summary}
              trips={reportsState.trips}
              stops={reportsState.stops}
              useMetricUnits={useMetricUnits}
            />

            {reportsState.isOfflineFallback && (
              <div className="rounded-xl border border-amber-500/50 bg-amber-500/15 px-3.5 py-2.5 text-xs">
                Showing offline cached summary only. Connect to Traccar for full trip and stop
                lists.
              </div>
            )}

            {reportsState.errorMessage && (
              <div className="rounded-xl bg-red-500/15 text-red-500 px-3.5 py-2.5 text-xs font-medium">
                {reportsState.errorMessage}
              </div>
            )}

            {/* Trips / Stops Section Tabs */}
            <div className="flex items-center gap-2">
              {(
                [
                  {
                    key: ReportsSection.TRIPS,
                    label: `Trips (${reportsState.trips.length})`
                  },
                  {
                    key: ReportsSection.STOPS,
                    label: `Stops (${reportsState.stops.length})`
                  }
                ] as const
              ).map((sec) => {
                const active = activeSection === sec.key;
                return (
                  <button
                    key={sec.key}
                    type="button"
                    onClick={() => setActiveSection(sec.key)}
                    className={`px-3.5 py-1.5 rounded-lg text-xs font-semibold border transition-colors whitespace-nowrap ${
                      active
                        ? 'bg-[var(--vt-primary-container)] border-[var(--vt-primary)] text-[var(--vt-on-primary-container)]'
                        : 'bg-[var(--vt-surface)] border-[var(--vt-border)] text-[var(--vt-text-muted)] hover:text-[var(--vt-text)]'
                    }`}
                  >
                    {sec.label}
                  </button>
                );
              })}
            </div>

            {reportsState.isLoading &&
            reportsState.trips.length === 0 &&
            reportsState.stops.length === 0 ? (
              <div className="py-10 flex justify-center">
                <Loader2 className="w-6 h-6 animate-spin text-[var(--vt-primary)]" />
              </div>
            ) : activeSection === ReportsSection.TRIPS ? (
              reportsState.trips.length === 0 ? (
                <EmptyReportSectionCard
                  title="No Trips Recorded"
                  message={`No completed trips were returned for ${REPORT_RANGE_LABELS[reportsState.rangePreset].toLowerCase()}.`}
                />
              ) : (
                <div className="space-y-2.5">
                  {reportsState.trips.map((trip, idx) => (
                    <TripReportCard
                      key={`${trip.startTime || ''}_${idx}`}
                      trip={trip}
                      useMetricUnits={useMetricUnits}
                      onPlayRoute={() => {
                        if (effectiveDeviceId !== null) {
                          selectDevice(effectiveDeviceId);
                          openTripPlayback(effectiveDeviceId, trip.startTime, trip.endTime);
                          onNavigateToMap();
                        }
                      }}
                    />
                  ))}
                </div>
              )
            ) : reportsState.stops.length === 0 ? (
              <EmptyReportSectionCard
                title="No Stops Recorded"
                message={`No stops were returned for ${REPORT_RANGE_LABELS[reportsState.rangePreset].toLowerCase()}.`}
              />
            ) : (
              <div className="space-y-2.5">
                {reportsState.stops.map((stop, idx) => (
                  <StopReportCard
                    key={`${stop.startTime || ''}_${idx}`}
                    stop={stop}
                    onFindOnMaps={() => {
                      if (stop.latitude != null && stop.longitude != null) {
                        openGoogleMapsDirections(stop.latitude, stop.longitude);
                      }
                    }}
                  />
                ))}
              </div>
            )}
          </div>
        )}
      </div>
    </div>
  );
};

const SummaryMetricsCard: React.FC<{
  rangeLabel: string;
  summary: ReturnType<typeof useViewTrack>['reportsState']['summary'];
  trips: TraccarTripReport[];
  stops: TraccarStopReport[];
  useMetricUnits: boolean;
}> = ({ rangeLabel, summary, trips, stops, useMetricUnits }) => {
  const totalDistanceMeters =
    summary?.distance ?? trips.reduce((acc, t) => acc + (t.distance ?? 0), 0);
  const distanceLabel = useMetricUnits
    ? `${(totalDistanceMeters / 1000).toFixed(1)} km`
    : `${(totalDistanceMeters / 1609.344).toFixed(1)} mi`;

  const maxTripSpeed = trips.reduce((m, t) => Math.max(m, t.maxSpeed ?? 0), 0);
  const maxSpeedKnots = summary?.maxSpeed ?? maxTripSpeed;
  const tripAvgList = trips.map((t) => t.averageSpeed).filter((v): v is number => v != null);
  const avgSpeedKnots =
    summary?.averageSpeed ??
    (tripAvgList.length > 0
      ? tripAvgList.reduce((a, b) => a + b, 0) / tripAvgList.length
      : 0);

  const speedUnit = useMetricUnits ? 'km/h' : 'mph';
  const maxSpeedVal = useMetricUnits ? knotsToKmh(maxSpeedKnots) : knotsToMph(maxSpeedKnots);
  const avgSpeedVal = useMetricUnits ? knotsToKmh(avgSpeedKnots) : knotsToMph(avgSpeedKnots);

  const tripDriving = trips.reduce((acc, t) => acc + (t.duration ?? 0), 0);
  const drivingMs = tripDriving > 0 ? tripDriving : summary?.engineHours ?? 0;
  const parkedMs = stops.reduce((acc, s) => acc + (s.duration ?? 0), 0);

  return (
    <div className="rounded-2xl border border-[var(--vt-border)] bg-[var(--vt-surface)] p-4 space-y-3">
      <div className="flex items-center justify-between gap-2">
        <span className="text-sm font-semibold font-display">Summary • {rangeLabel}</span>
        <span className="text-xl font-bold font-mono text-[var(--vt-primary)]">
          {distanceLabel}
        </span>
      </div>
      <div className="grid grid-cols-2 sm:grid-cols-4 gap-2">
        <ReportMetricTile label="Top Speed" value={`${Math.round(maxSpeedVal)} ${speedUnit}`} />
        <ReportMetricTile label="Avg Speed" value={`${Math.round(avgSpeedVal)} ${speedUnit}`} />
        <ReportMetricTile label="Driving" value={formatDurationShort(drivingMs)} />
        <ReportMetricTile label="Parked" value={formatDurationShort(parkedMs)} />
      </div>
    </div>
  );
};

const ReportMetricTile: React.FC<{ label: string; value: string }> = ({ label, value }) => (
  <div className="rounded-xl bg-[var(--vt-surface-variant)] px-2.5 py-2 text-center">
    <div className="text-sm font-bold font-mono truncate">{value}</div>
    <div className="text-[11px] text-[var(--vt-text-muted)]">{label}</div>
  </div>
);

const TripReportCard: React.FC<{
  trip: TraccarTripReport;
  useMetricUnits: boolean;
  onPlayRoute: () => void;
}> = ({ trip, useMetricUnits, onPlayRoute }) => {
  const startMs = parseIsoTimestamp(trip.startTime);
  const endMs = parseIsoTimestamp(trip.endTime);
  const distMeters = trip.distance ?? 0;
  const distStr = useMetricUnits
    ? `${(distMeters / 1000).toFixed(2)} km`
    : `${(distMeters / 1609.344).toFixed(2)} mi`;
  const maxKnots = trip.maxSpeed ?? 0;
  const maxSpeed = Math.floor(useMetricUnits ? knotsToKmh(maxKnots) : knotsToMph(maxKnots));
  const speedUnit = useMetricUnits ? 'km/h' : 'mph';

  return (
    <div className="rounded-2xl border border-[var(--vt-border)] bg-[var(--vt-surface)] p-3.5 space-y-2">
      <div className="flex items-center justify-between gap-2">
        <span className="text-sm font-semibold font-mono truncate">
          {startMs ? formatShortClock(startMs) : '--'} → {endMs ? formatShortClock(endMs) : '--'}
        </span>
        <span className="text-sm font-bold font-mono text-emerald-500 whitespace-nowrap">
          {distStr}
        </span>
      </div>
      <div className="text-xs text-[var(--vt-text-muted)]">
        Duration: {formatDurationShort(trip.duration ?? 0)} • Top: {maxSpeed} {speedUnit}
      </div>
      {(trip.startAddress?.trim() || trip.endAddress?.trim()) && (
        <div className="text-xs text-[var(--vt-text-muted)] space-y-0.5">
          <div className="truncate">From: {trip.startAddress?.trim() || 'Unknown'}</div>
          <div className="truncate">To: {trip.endAddress?.trim() || 'Unknown'}</div>
        </div>
      )}
      <button
        type="button"
        onClick={onPlayRoute}
        className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg border border-[var(--vt-border)] text-xs font-semibold hover:bg-[var(--vt-surface-variant)] transition-colors"
      >
        <History className="w-3.5 h-3.5 text-[var(--vt-primary)]" />
        <span>Play Route on Map</span>
      </button>
    </div>
  );
};

const StopReportCard: React.FC<{
  stop: TraccarStopReport;
  onFindOnMaps: () => void;
}> = ({ stop, onFindOnMaps }) => {
  const startMs = parseIsoTimestamp(stop.startTime);
  const endMs = parseIsoTimestamp(stop.endTime);
  const hasCoords = stop.latitude != null && stop.longitude != null;
  const locationLabel =
    stop.address?.trim() ||
    (hasCoords
      ? `GPS: ${stop.latitude!.toFixed(5)}, ${stop.longitude!.toFixed(5)}`
      : 'Unknown location');

  return (
    <div className="rounded-2xl border border-[var(--vt-border)] bg-[var(--vt-surface)] p-3.5 space-y-2">
      <div className="flex items-center justify-between gap-2">
        <span className="text-sm font-semibold font-mono truncate">
          {startMs ? formatShortClock(startMs) : '--'} → {endMs ? formatShortClock(endMs) : '--'}
        </span>
        <span className="text-sm font-bold font-mono text-amber-500 whitespace-nowrap">
          {formatDurationShort(stop.duration ?? 0)}
        </span>
      </div>
      <div className="text-xs text-[var(--vt-text-muted)]">{locationLabel}</div>
      {hasCoords && (
        <button
          type="button"
          onClick={onFindOnMaps}
          className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-[var(--vt-primary-container)] text-[var(--vt-on-primary-container)] text-xs font-semibold hover:opacity-90 transition-opacity"
        >
          <Navigation className="w-3.5 h-3.5" />
          <span>Find Stop</span>
        </button>
      )}
    </div>
  );
};

const EmptyReportSectionCard: React.FC<{ title: string; message: string }> = ({
  title,
  message
}) => (
  <div className="rounded-2xl border border-[var(--vt-border)] bg-[var(--vt-surface)] p-6 text-center space-y-1.5">
    <BarChart3 className="w-8 h-8 mx-auto text-[var(--vt-primary)]" />
    <h3 className="text-sm font-semibold font-display">{title}</h3>
    <p className="text-xs text-[var(--vt-text-muted)]">{message}</p>
  </div>
);
