import React, { useEffect, useState } from 'react';
import {
  AlertTriangle,
  Bus,
  Car,
  OctagonX,
  Power,
  X
} from 'lucide-react';
import {
  MOVEMENT_STATE_LABELS,
  MovementState,
  VehicleSymbol
} from '../types/viewtrack';
import { formatLocalTime } from '../domain/trackingMath';

export function openExternalUrl(url: string) {
  const a = document.createElement('a');
  a.href = url;
  a.target = '_blank';
  a.rel = 'noopener noreferrer';
  document.body.appendChild(a);
  a.click();
  document.body.removeChild(a);
}

export function openGoogleMapsDirections(latitude: number, longitude: number) {
  const coords = `${latitude.toFixed(6)},${longitude.toFixed(6)}`;
  openExternalUrl(`https://www.google.com/maps/dir/?api=1&destination=${coords}`);
}

export async function shareVehicleLocation(params: {
  vehicleName: string;
  latitude: number;
  longitude: number;
  formattedSpeed: string;
  statusLabel: string;
  lastUpdateMs: number;
  onFeedback: (msg: string) => void;
}) {
  const coords = `${params.latitude.toFixed(6)},${params.longitude.toFixed(6)}`;
  const mapsUrl = `https://maps.google.com/?q=${coords}`;
  const timeText = formatLocalTime(params.lastUpdateMs);
  const message = [
    `ViewTrack Live Location: ${params.vehicleName}`,
    `Status: ${params.statusLabel} · ${params.formattedSpeed}`,
    `Updated: ${timeText}`,
    `Map: ${mapsUrl}`
  ].join('\n');

  if (typeof navigator !== 'undefined' && typeof navigator.share === 'function') {
    try {
      await navigator.share({
        title: `Live location: ${params.vehicleName}`,
        text: message
      });
      return;
    } catch {
      // Fall back to clipboard if user cancels or share fails
    }
  }

  try {
    await navigator.clipboard.writeText(message);
    params.onFeedback('Location link copied to clipboard');
  } catch {
    params.onFeedback(`Map: ${mapsUrl}`);
  }
}

export async function callDriverPhone(
  driverName: string,
  phone: string,
  onFeedback: (msg: string) => void
) {
  const sanitized = phone.trim();
  if (!sanitized) return;
  try {
    window.location.href = `tel:${sanitized}`;
  } catch {
    try {
      await navigator.clipboard.writeText(sanitized);
      onFeedback(`${driverName || 'Driver'} phone copied`);
    } catch {
      onFeedback(sanitized);
    }
  }
}

export function getStatusHex(state: MovementState): string {
  switch (state) {
    case MovementState.MOVING:
      return '#22C55E';
    case MovementState.PARKED_UNDER_15M:
      return '#FACC15';
    case MovementState.PARKED_OVER_15M:
      return '#EF4444';
  }
}

export const VehicleSymbolIcon: React.FC<{
  symbol: VehicleSymbol;
  className?: string;
  style?: React.CSSProperties;
}> = ({ symbol, className = 'w-5 h-5', style }) => {
  if (symbol === VehicleSymbol.MOTORCYCLE) {
    // Clean motorcycle/two-wheeler SVG icon
    return (
      <svg
        viewBox="0 0 24 24"
        fill="none"
        stroke="currentColor"
        strokeWidth="2"
        strokeLinecap="round"
        strokeLinejoin="round"
        className={className}
        style={style}
        aria-hidden="true"
      >
        <circle cx="5.5" cy="17.5" r="3" />
        <circle cx="18.5" cy="17.5" r="3" />
        <path d="M8.5 17.5h5l3-7h-4l-2 4H6" />
        <path d="M14 7.5h3l1.5 3" />
      </svg>
    );
  }
  if (symbol === VehicleSymbol.MINIVAN) {
    return <Bus className={className} style={style} aria-hidden="true" />;
  }
  return <Car className={className} style={style} aria-hidden="true" />;
};

export const MovementStatusText: React.FC<{
  movementState: MovementState;
  parkedText: string | null;
}> = ({ movementState, parkedText }) => {
  const color = getStatusHex(movementState);
  const label = parkedText || MOVEMENT_STATE_LABELS[movementState];
  return (
    <span className="inline-flex items-center gap-2 text-xs font-semibold" style={{ color }}>
      <span
        className="inline-block w-2 h-2 rounded-full shrink-0"
        style={{ backgroundColor: color }}
        aria-hidden="true"
      />
      <span>{label}</span>
    </span>
  );
};

export const ModalShell: React.FC<{
  open: boolean;
  onClose: () => void;
  title: string;
  children: React.ReactNode;
  maxWidthClass?: string;
}> = ({ open, onClose, title, children, maxWidthClass = 'max-w-md' }) => {
  useEffect(() => {
    if (!open) return;
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') onClose();
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [open, onClose]);

  if (!open) return null;

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/60 backdrop-blur-xs"
      role="dialog"
      aria-modal="true"
      aria-label={title}
      onClick={(e) => {
        if (e.target === e.currentTarget) onClose();
      }}
    >
      <div
        className={`w-full ${maxWidthClass} rounded-2xl border border-[var(--vt-border)] bg-[var(--vt-surface)] text-[var(--vt-text)] shadow-2xl overflow-hidden`}
      >
        <div className="flex items-center justify-between px-5 py-4 border-b border-[var(--vt-border)]">
          <h2 className="text-lg font-semibold font-display">{title}</h2>
          <button
            type="button"
            onClick={onClose}
            aria-label="Close dialog"
            className="p-1.5 rounded-lg text-[var(--vt-text-muted)] hover:text-[var(--vt-text)] hover:bg-[var(--vt-surface-variant)] transition-colors"
          >
            <X className="w-5 h-5" />
          </button>
        </div>
        <div className="p-5">{children}</div>
      </div>
    </div>
  );
};

export const EngineCommandConfirmDialog: React.FC<{
  deviceName: string;
  isCutCommand: boolean;
  requireLockNotice: boolean;
  onConfirm: () => void;
  onDismiss: () => void;
}> = ({ deviceName, isCutCommand, requireLockNotice, onConfirm, onDismiss }) => {
  const accentColor = isCutCommand ? '#EF4444' : '#10B981';
  const title = isCutCommand ? 'Cut Vehicle Engine?' : 'Start / Resume Engine?';
  const baseBody = isCutCommand
    ? `This sends an immediate 'engineStop' immobilizer command to ${deviceName} via Traccar. Only trigger when the vehicle is safe to stop.`
    : `This sends an 'engineResume' command to ${deviceName} via Traccar to re-enable ignition.`;

  return (
    <ModalShell open onClose={onDismiss} title={title}>
      <div className="space-y-4">
        <div className="flex items-start gap-3">
          <div
            className="p-2.5 rounded-xl shrink-0"
            style={{ backgroundColor: `${accentColor}20`, color: accentColor }}
          >
            {isCutCommand ? (
              <AlertTriangle className="w-5 h-5" />
            ) : (
              <Power className="w-5 h-5" />
            )}
          </div>
          <div className="space-y-2 text-sm text-[var(--vt-text-muted)]">
            <p className="text-[var(--vt-text)]">{baseBody}</p>
            {requireLockNotice && (
              <p className="text-xs font-medium text-amber-500">
                Security PIN confirmation will be required next.
              </p>
            )}
          </div>
        </div>
        <div className="flex justify-end gap-2 pt-2">
          <button
            type="button"
            onClick={onDismiss}
            className="px-4 py-2 text-sm font-medium rounded-lg border border-[var(--vt-border)] text-[var(--vt-text)] hover:bg-[var(--vt-surface-variant)] transition-colors whitespace-nowrap"
          >
            Cancel
          </button>
          <button
            type="button"
            onClick={onConfirm}
            className="inline-flex items-center gap-1.5 px-4 py-2 text-sm font-semibold rounded-lg text-white transition-opacity hover:opacity-90 whitespace-nowrap"
            style={{ backgroundColor: accentColor }}
          >
            {isCutCommand ? <OctagonX className="w-4 h-4" /> : <Power className="w-4 h-4" />}
            <span>{isCutCommand ? 'Send Engine Cut' : 'Send Engine Start'}</span>
          </button>
        </div>
      </div>
    </ModalShell>
  );
};

export const AddDeviceDialog: React.FC<{
  onAdd: (name: string, uniqueId: string, symbol: VehicleSymbol) => void;
  onDismiss: () => void;
}> = ({ onAdd, onDismiss }) => {
  const [name, setName] = useState('');
  const [uniqueId, setUniqueId] = useState('');
  const [symbol, setSymbol] = useState<VehicleSymbol>(VehicleSymbol.CAR);

  const canSubmit = name.trim().length > 0 && uniqueId.trim().length > 0;

  return (
    <ModalShell open onClose={onDismiss} title="Register Traccar Device">
      <form
        onSubmit={(e) => {
          e.preventDefault();
          if (canSubmit) onAdd(name, uniqueId, symbol);
        }}
        className="space-y-4"
      >
        <div>
          <label className="block text-xs font-medium text-[var(--vt-text-muted)] mb-1.5">
            Vehicle Name
          </label>
          <input
            type="text"
            value={name}
            onChange={(e) => setName(e.target.value)}
            placeholder="e.g. Delivery Van 04"
            className="w-full px-3.5 py-2.5 text-sm rounded-xl border border-[var(--vt-border)] bg-[var(--vt-bg)] text-[var(--vt-text)] focus:outline-none focus:ring-2 focus:ring-cyan-500"
            autoFocus
          />
        </div>
        <div>
          <label className="block text-xs font-medium text-[var(--vt-text-muted)] mb-1.5">
            Device Identifier (IMEI / ID)
          </label>
          <input
            type="text"
            value={uniqueId}
            onChange={(e) => setUniqueId(e.target.value)}
            placeholder="e.g. 864291048291044"
            className="w-full px-3.5 py-2.5 text-sm font-mono rounded-xl border border-[var(--vt-border)] bg-[var(--vt-bg)] text-[var(--vt-text)] focus:outline-none focus:ring-2 focus:ring-cyan-500"
          />
        </div>
        <div>
          <label className="block text-xs font-medium text-[var(--vt-text-muted)] mb-1.5">
            Vehicle Type
          </label>
          <div className="grid grid-cols-3 gap-2">
            {(
              [
                { value: VehicleSymbol.CAR, label: 'Car' },
                { value: VehicleSymbol.MOTORCYCLE, label: 'Motorcycle' },
                { value: VehicleSymbol.MINIVAN, label: 'Minivan' }
              ] as const
            ).map((opt) => {
              const active = symbol === opt.value;
              return (
                <button
                  key={opt.value}
                  type="button"
                  onClick={() => setSymbol(opt.value)}
                  className={`flex items-center justify-center gap-1.5 px-3 py-2 text-xs font-medium rounded-xl border transition-colors ${
                    active
                      ? 'border-cyan-500 bg-cyan-500/15 text-cyan-500'
                      : 'border-[var(--vt-border)] text-[var(--vt-text-muted)] hover:text-[var(--vt-text)]'
                  }`}
                >
                  <VehicleSymbolIcon symbol={opt.value} className="w-4 h-4" />
                  <span>{opt.label}</span>
                </button>
              );
            })}
          </div>
        </div>
        <div className="flex justify-end gap-2 pt-2">
          <button
            type="button"
            onClick={onDismiss}
            className="px-4 py-2 text-sm font-medium rounded-lg border border-[var(--vt-border)] text-[var(--vt-text)] hover:bg-[var(--vt-surface-variant)] transition-colors"
          >
            Cancel
          </button>
          <button
            type="submit"
            disabled={!canSubmit}
            className="px-4 py-2 text-sm font-semibold rounded-lg bg-[var(--vt-primary)] text-[var(--vt-on-primary)] disabled:opacity-40 hover:opacity-90 transition-opacity"
          >
            Register
          </button>
        </div>
      </form>
    </ModalShell>
  );
};

export const AssignDriverDialog: React.FC<{
  vehicleName: string;
  currentName: string;
  currentPhone: string;
  onSave: (name: string, phone: string) => void;
  onRemove: () => void;
  onDismiss: () => void;
}> = ({ vehicleName, currentName, currentPhone, onSave, onRemove, onDismiss }) => {
  const [name, setName] = useState(currentName);
  const [phone, setPhone] = useState(currentPhone);

  const hasExisting = currentName.trim().length > 0 || currentPhone.trim().length > 0;
  const canSave = name.trim().length > 0 || phone.trim().length > 0;

  return (
    <ModalShell open onClose={onDismiss} title={`Driver for ${vehicleName}`}>
      <form
        onSubmit={(e) => {
          e.preventDefault();
          if (canSave) onSave(name.trim(), phone.trim());
        }}
        className="space-y-4"
      >
        <p className="text-xs text-[var(--vt-text-muted)]">
          Saved locally in your browser for quick calling and fleet search.
        </p>
        <div>
          <label className="block text-xs font-medium text-[var(--vt-text-muted)] mb-1.5">
            Driver Name
          </label>
          <input
            type="text"
            value={name}
            onChange={(e) => setName(e.target.value)}
            placeholder="e.g. Samuel Kato"
            className="w-full px-3.5 py-2.5 text-sm rounded-xl border border-[var(--vt-border)] bg-[var(--vt-bg)] text-[var(--vt-text)] focus:outline-none focus:ring-2 focus:ring-cyan-500"
            autoFocus
          />
        </div>
        <div>
          <label className="block text-xs font-medium text-[var(--vt-text-muted)] mb-1.5">
            Phone Number
          </label>
          <input
            type="tel"
            value={phone}
            onChange={(e) => setPhone(e.target.value)}
            placeholder="e.g. +256700123456"
            className="w-full px-3.5 py-2.5 text-sm font-mono rounded-xl border border-[var(--vt-border)] bg-[var(--vt-bg)] text-[var(--vt-text)] focus:outline-none focus:ring-2 focus:ring-cyan-500"
          />
        </div>

        <div className="flex items-center justify-between pt-2">
          <div>
            {hasExisting && (
              <button
                type="button"
                onClick={onRemove}
                className="text-xs font-semibold text-red-500 hover:underline"
              >
                Remove Driver
              </button>
            )}
          </div>
          <div className="flex gap-2">
            <button
              type="button"
              onClick={onDismiss}
              className="px-4 py-2 text-sm font-medium rounded-lg border border-[var(--vt-border)] text-[var(--vt-text)] hover:bg-[var(--vt-surface-variant)] transition-colors"
            >
              Cancel
            </button>
            <button
              type="submit"
              disabled={!canSave}
              className="px-4 py-2 text-sm font-semibold rounded-lg bg-[var(--vt-primary)] text-[var(--vt-on-primary)] disabled:opacity-40 hover:opacity-90 transition-opacity"
            >
              Save Driver
            </button>
          </div>
        </div>
      </form>
    </ModalShell>
  );
};
