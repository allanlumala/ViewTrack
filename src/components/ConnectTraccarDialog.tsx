import React, { useState } from 'react';
import { Eye, EyeOff, Loader2, Lock, User } from 'lucide-react';
import { TraccarAuthMode, TraccarConnectionConfig } from '../types/viewtrack';
import { ModalShell } from './CommonComponents';

export const ConnectTraccarDialog: React.FC<{
  currentConfig: TraccarConnectionConfig;
  isBusy: boolean;
  errorMessage: string | null;
  onConnect: (cfg: TraccarConnectionConfig) => void;
  onDismiss: () => void;
}> = ({ currentConfig, isBusy, errorMessage, onConnect, onDismiss }) => {
  const [username, setUsername] = useState(currentConfig.email);
  const [password, setPassword] = useState(currentConfig.password);
  const [rememberMe, setRememberMe] = useState(
    currentConfig.email.trim() === '' ? true : currentConfig.autoConnect
  );
  const [showPassword, setShowPassword] = useState(false);

  const canSubmit = !isBusy && username.trim().length > 0 && password.length > 0;

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    if (!canSubmit) return;
    onConnect({
      ...currentConfig,
      email: username.trim(),
      password,
      authMode: TraccarAuthMode.EMAIL_PASSWORD,
      autoConnect: rememberMe
    });
  };

  return (
    <ModalShell open onClose={onDismiss} title="Sign in to ViewTrack">
      <form onSubmit={handleSubmit} className="space-y-4">
        <div>
          <label className="block text-xs font-medium text-[var(--vt-text-muted)] mb-1.5">
            Username
          </label>
          <div className="relative">
            <User className="w-4 h-4 absolute left-3.5 top-1/2 -translate-y-1/2 text-[var(--vt-text-muted)]" />
            <input
              type="text"
              value={username}
              onChange={(e) => setUsername(e.target.value)}
              disabled={isBusy}
              placeholder="Traccar email or username"
              className="w-full pl-10 pr-3.5 py-2.5 text-sm rounded-xl border border-[var(--vt-border)] bg-[var(--vt-bg)] text-[var(--vt-text)] focus:outline-none focus:ring-2 focus:ring-cyan-500"
              autoFocus
            />
          </div>
        </div>

        <div>
          <label className="block text-xs font-medium text-[var(--vt-text-muted)] mb-1.5">
            Password
          </label>
          <div className="relative">
            <Lock className="w-4 h-4 absolute left-3.5 top-1/2 -translate-y-1/2 text-[var(--vt-text-muted)]" />
            <input
              type={showPassword ? 'text' : 'password'}
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              disabled={isBusy}
              placeholder="Password"
              className="w-full pl-10 pr-10 py-2.5 text-sm rounded-xl border border-[var(--vt-border)] bg-[var(--vt-bg)] text-[var(--vt-text)] focus:outline-none focus:ring-2 focus:ring-cyan-500"
            />
            <button
              type="button"
              onClick={() => setShowPassword((s) => !s)}
              aria-label="Toggle password visibility"
              className="absolute right-2.5 top-1/2 -translate-y-1/2 p-1 text-[var(--vt-text-muted)] hover:text-[var(--vt-text)]"
            >
              {showPassword ? <EyeOff className="w-4 h-4" /> : <Eye className="w-4 h-4" />}
            </button>
          </div>
        </div>

        <label className="flex items-center gap-2.5 text-sm cursor-pointer select-none">
          <input
            type="checkbox"
            checked={rememberMe}
            onChange={(e) => setRememberMe(e.target.checked)}
            disabled={isBusy}
            className="w-4 h-4 rounded border-[var(--vt-border)] accent-cyan-500"
          />
          <span>Remember me on this device</span>
        </label>

        {errorMessage && (
          <div className="p-3 rounded-xl bg-red-500/15 text-red-500 text-xs font-medium">
            {errorMessage}
          </div>
        )}

        <div className="flex justify-end gap-2 pt-2">
          <button
            type="button"
            onClick={onDismiss}
            disabled={isBusy}
            className="px-4 py-2 text-sm font-medium rounded-lg border border-[var(--vt-border)] text-[var(--vt-text)] hover:bg-[var(--vt-surface-variant)] transition-colors"
          >
            Cancel
          </button>
          <button
            type="submit"
            disabled={!canSubmit}
            className="inline-flex items-center justify-center gap-2 px-5 py-2 text-sm font-semibold rounded-lg bg-[var(--vt-primary)] text-[var(--vt-on-primary)] disabled:opacity-40 hover:opacity-90 transition-opacity"
          >
            {isBusy ? <Loader2 className="w-4 h-4 animate-spin" /> : 'Sign In'}
          </button>
        </div>
      </form>
    </ModalShell>
  );
};
