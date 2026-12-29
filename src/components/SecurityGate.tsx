import React, { useState } from 'react';
import { Lock } from 'lucide-react';
import { isValidPinFormat } from '../domain/securityPin';
import { ModalShell } from './CommonComponents';

export const EnginePinVerifyDialog: React.FC<{
  title: string;
  subtitle: string;
  errorMessage: string | null;
  onSubmitPin: (pin: string) => void;
  onDismiss: () => void;
}> = ({ title, subtitle, errorMessage, onSubmitPin, onDismiss }) => {
  const [pin, setPin] = useState('');

  const handlePinChange = (raw: string) => {
    const digits = raw.replace(/\D/g, '').slice(0, 6);
    setPin(digits);
  };

  return (
    <ModalShell open onClose={onDismiss} title={title}>
      <form
        onSubmit={(e) => {
          e.preventDefault();
          if (pin.length >= 4 && pin.length <= 6) {
            onSubmitPin(pin);
          }
        }}
        className="space-y-4"
      >
        <div className="flex items-start gap-3">
          <div className="p-2.5 rounded-xl bg-cyan-500/15 text-[var(--vt-primary)] shrink-0">
            <Lock className="w-5 h-5" />
          </div>
          <p className="text-sm text-[var(--vt-text-muted)]">{subtitle}</p>
        </div>

        <div>
          <label className="block text-xs font-medium text-[var(--vt-text-muted)] mb-1.5">
            Enter 4–6 digit PIN
          </label>
          <input
            type="password"
            inputMode="numeric"
            value={pin}
            onChange={(e) => handlePinChange(e.target.value)}
            placeholder="••••"
            autoFocus
            className="w-full px-3.5 py-2.5 text-base tracking-widest font-mono rounded-xl border border-[var(--vt-border)] bg-[var(--vt-bg)] text-[var(--vt-text)] focus:outline-none focus:ring-2 focus:ring-cyan-500"
          />
          {errorMessage && (
            <p className="mt-1.5 text-xs text-red-500 font-medium">{errorMessage}</p>
          )}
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
            disabled={pin.length < 4 || pin.length > 6}
            className="px-4 py-2 text-sm font-semibold rounded-lg bg-[var(--vt-primary)] text-[var(--vt-on-primary)] disabled:opacity-40 hover:opacity-90 transition-opacity"
          >
            Unlock & Send
          </button>
        </div>
      </form>
    </ModalShell>
  );
};

export const SetEnginePinDialog: React.FC<{
  hasExistingPin: boolean;
  onSavePin: (pin: string) => Promise<void>;
  onRemovePin: () => void;
  onDismiss: () => void;
}> = ({ hasExistingPin, onSavePin, onRemovePin, onDismiss }) => {
  const [pin, setPin] = useState('');
  const [confirmPin, setConfirmPin] = useState('');
  const [error, setError] = useState<string | null>(null);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!isValidPinFormat(pin)) {
      setError('Enter 4 to 6 digits.');
      return;
    }
    if (pin !== confirmPin) {
      setError('PIN entries do not match.');
      return;
    }
    await onSavePin(pin);
  };

  return (
    <ModalShell
      open
      onClose={onDismiss}
      title={hasExistingPin ? 'Change Engine Control PIN' : 'Set Engine Control PIN'}
    >
      <form onSubmit={handleSubmit} className="space-y-4">
        <p className="text-xs text-[var(--vt-text-muted)]">
          Used as a security lock before sending Engine Cut or Start commands. Stored securely as a
          salted SHA-256 hash on this device.
        </p>

        <div>
          <label className="block text-xs font-medium text-[var(--vt-text-muted)] mb-1.5">
            New PIN (4–6 digits)
          </label>
          <input
            type="password"
            inputMode="numeric"
            value={pin}
            onChange={(e) => {
              setPin(e.target.value.replace(/\D/g, '').slice(0, 6));
              setError(null);
            }}
            autoFocus
            className="w-full px-3.5 py-2.5 text-base tracking-widest font-mono rounded-xl border border-[var(--vt-border)] bg-[var(--vt-bg)] text-[var(--vt-text)] focus:outline-none focus:ring-2 focus:ring-cyan-500"
          />
        </div>

        <div>
          <label className="block text-xs font-medium text-[var(--vt-text-muted)] mb-1.5">
            Confirm PIN
          </label>
          <input
            type="password"
            inputMode="numeric"
            value={confirmPin}
            onChange={(e) => {
              setConfirmPin(e.target.value.replace(/\D/g, '').slice(0, 6));
              setError(null);
            }}
            className="w-full px-3.5 py-2.5 text-base tracking-widest font-mono rounded-xl border border-[var(--vt-border)] bg-[var(--vt-bg)] text-[var(--vt-text)] focus:outline-none focus:ring-2 focus:ring-cyan-500"
          />
          {error && <p className="mt-1.5 text-xs text-red-500 font-medium">{error}</p>}
        </div>

        <div className="flex items-center justify-between pt-2">
          <div>
            {hasExistingPin && (
              <button
                type="button"
                onClick={onRemovePin}
                className="text-xs font-semibold text-red-500 hover:underline"
              >
                Remove Custom PIN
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
              disabled={!pin || !confirmPin}
              className="px-4 py-2 text-sm font-semibold rounded-lg bg-[var(--vt-primary)] text-[var(--vt-on-primary)] disabled:opacity-40 hover:opacity-90 transition-opacity"
            >
              Save PIN
            </button>
          </div>
        </div>
      </form>
    </ModalShell>
  );
};
