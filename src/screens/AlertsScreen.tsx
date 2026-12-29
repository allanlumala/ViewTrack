import React, { useEffect } from 'react';
import {
  Bell,
  CheckCheck,
  Download,
  LogIn,
  LogOut,
  OctagonX,
  PlusCircle,
  Power,
  RefreshCw,
  Trash2
} from 'lucide-react';
import { ALERT_EVENT_LABELS, AlertEventType } from '../types/viewtrack';
import { useViewTrack } from '../context/ViewTrackContext';
import { formatLocalTime } from '../domain/trackingMath';

function getAlertVisual(eventType: AlertEventType): {
  Icon: React.ComponentType<{ className?: string; style?: React.CSSProperties }>;
  color: string;
} {
  switch (eventType) {
    case AlertEventType.GEOFENCE_ENTER:
      return { Icon: LogIn, color: '#22C55E' };
    case AlertEventType.GEOFENCE_EXIT:
      return { Icon: LogOut, color: '#F59E0B' };
    case AlertEventType.ENGINE_CUT:
      return { Icon: OctagonX, color: '#EF4444' };
    case AlertEventType.ENGINE_START:
      return { Icon: Power, color: '#10B981' };
    case AlertEventType.DEVICE_ADDED:
      return { Icon: PlusCircle, color: '#22C55E' };
    case AlertEventType.DEVICE_REMOVED:
      return { Icon: Trash2, color: '#EF4444' };
    case AlertEventType.DEVICE_UPDATED:
      return { Icon: RefreshCw, color: '#06B6D4' };
    case AlertEventType.APP_UPDATE:
      return { Icon: Download, color: '#06B6D4' };
    case AlertEventType.SERVER_EVENT:
      return { Icon: Bell, color: '#06B6D4' };
  }
}

export const AlertsScreen: React.FC = () => {
  const { alerts, markAlertsRead, clearAlerts } = useViewTrack();

  useEffect(() => {
    if (alerts.some((a) => !a.isRead)) {
      markAlertsRead();
    }
  }, [alerts, markAlertsRead]);

  return (
    <div className="h-full w-full overflow-y-auto px-4 pb-10">
      <div className="max-w-3xl mx-auto pt-3 space-y-3">
        <div className="flex items-center justify-between gap-2">
          <h2 className="text-base font-semibold font-display">
            Local Alert History ({alerts.length})
          </h2>
          {alerts.length > 0 && (
            <div className="flex items-center gap-1">
              <button
                type="button"
                onClick={markAlertsRead}
                className="inline-flex items-center gap-1 px-2.5 py-1.5 rounded-lg text-xs font-semibold text-[var(--vt-primary)] hover:bg-[var(--vt-surface-variant)] transition-colors"
              >
                <CheckCheck className="w-3.5 h-3.5" />
                <span>Read</span>
              </button>
              <button
                type="button"
                onClick={clearAlerts}
                className="inline-flex items-center gap-1 px-2.5 py-1.5 rounded-lg text-xs font-semibold text-red-500 hover:bg-red-500/10 transition-colors"
              >
                <Trash2 className="w-3.5 h-3.5" />
                <span>Clear</span>
              </button>
            </div>
          )}
        </div>

        {alerts.length === 0 ? (
          <div className="mt-6 rounded-2xl border border-[var(--vt-border)] bg-[var(--vt-surface)] p-6 text-center space-y-2.5">
            <Bell className="w-11 h-11 mx-auto text-[var(--vt-primary)]" />
            <h3 className="text-lg font-semibold font-display">No Alerts Recorded</h3>
            <p className="text-sm text-[var(--vt-text-muted)] max-w-md mx-auto">
              Geofence enter/exit events and engine cut/start commands are stored locally on your
              device here.
            </p>
          </div>
        ) : (
          <div className="space-y-2">
            {alerts.map((alert) => {
              const { Icon, color } = getAlertVisual(alert.eventType);
              return (
                <div
                  key={alert.id}
                  className="rounded-2xl border border-[var(--vt-border)] bg-[var(--vt-surface)] p-3 flex items-center gap-3"
                >
                  <div
                    className="w-9 h-9 rounded-full flex items-center justify-center shrink-0"
                    style={{ backgroundColor: `${color}26`, color }}
                  >
                    <Icon className="w-4 h-4" />
                  </div>
                  <div className="min-w-0 flex-1">
                    <div className="text-xs font-semibold" style={{ color }}>
                      {ALERT_EVENT_LABELS[alert.eventType]}
                    </div>
                    <div className="text-sm text-[var(--vt-text)]">{alert.message}</div>
                    <div className="text-[11px] font-mono text-[var(--vt-text-muted)] mt-0.5">
                      {formatLocalTime(alert.timestampMs)}
                    </div>
                  </div>
                </div>
              );
            })}
          </div>
        )}
      </div>
    </div>
  );
};
