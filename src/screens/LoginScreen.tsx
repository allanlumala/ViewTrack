import React, { useEffect, useState } from 'react';
import {
  Download,
  Eye,
  EyeOff,
  HelpCircle,
  Loader2,
  Lock,
  Mail,
  Phone,
  Smartphone,
  User
} from 'lucide-react';
import { TraccarAuthMode, TraccarConnectionConfig } from '../types/viewtrack';
import { CURRENT_VERSION_NAME } from '../data/localStore';

export const LoginScreen: React.FC<{
  currentConfig: TraccarConnectionConfig;
  isBusy: boolean;
  isCheckingAutoLogin: boolean;
  errorMessage: string | null;
  onConnect: (cfg: TraccarConnectionConfig) => void;
  onFeedback: (msg: string) => void;
}> = ({
  currentConfig,
  isBusy,
  isCheckingAutoLogin,
  errorMessage,
  onConnect,
  onFeedback
}) => {
  const [username, setUsername] = useState(currentConfig.email);
  const [password, setPassword] = useState('');
  const [rememberMe, setRememberMe] = useState(
    currentConfig.email.trim() === '' ? true : currentConfig.autoConnect
  );
  const [showPassword, setShowPassword] = useState(false);
  const [apkInfo, setApkInfo] = useState<{ available: boolean; sizeBytes: number | null }>({
    available: false,
    sizeBytes: null
  });

  useEffect(() => {
    let active = true;
    fetch('/api/apk-status')
      .then((r) => (r.ok ? r.json() : null))
      .then((data: { available?: boolean; sizeBytes?: number | null } | null) => {
        if (active && data && typeof data.available === 'boolean') {
          setApkInfo({
            available: data.available,
            sizeBytes: typeof data.sizeBytes === 'number' ? data.sizeBytes : null
          });
        }
      })
      .catch(() => {});
    return () => {
      active = false;
    };
  }, []);

  const contactName = 'Allan Lumala';
  const contactPhone = '+256755595489';
  const contactEmail = '2026.viewtrack@gmail.com';

  const canSubmit =
    !isBusy && !isCheckingAutoLogin && username.trim().length > 0 && password.length > 0;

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

  const copyContact = async (label: string, value: string) => {
    try {
      await navigator.clipboard.writeText(value);
      onFeedback(`${label} copied`);
    } catch {
      onFeedback(value);
    }
  };

  return (
    <div className="relative min-h-screen w-full flex flex-col items-center justify-center px-5 py-8 bg-[var(--vt-bg)] text-[var(--vt-text)] overflow-y-auto">
      {/* Subtle radial cyan glow matching Android LoginScreen */}
      <div
        className="pointer-events-none absolute inset-x-0 top-0 h-80 opacity-20 dark:opacity-25"
        style={{
          background:
            'radial-gradient(circle at 50% 20%, rgba(6, 182, 212, 0.45), transparent 65%)'
        }}
        aria-hidden="true"
      />

      <div className="relative w-full max-w-[460px] flex flex-col items-center gap-5">
        {/* Brand Header */}
        <div className="p-2.5 rounded-3xl bg-[var(--vt-surface)] border border-cyan-500/45 shadow-lg">
          <img
            src="/viewtrack-logo.jpg"
            alt="ViewTrack logo"
            className="w-16 h-16 rounded-2xl object-cover"
          />
        </div>

        <div className="text-center space-y-1">
          <div className="inline-flex items-center gap-2">
            <h1 className="text-2xl font-bold font-display tracking-tight">ViewTrack</h1>
            <span className="px-2 py-0.5 rounded-md bg-[var(--vt-primary-container)] text-[var(--vt-on-primary-container)] text-[11px] font-mono font-semibold">
              {CURRENT_VERSION_NAME}
            </span>
          </div>
          <p className="text-sm text-[var(--vt-text-muted)]">
            Real-time fleet telemetry, geofences &amp; alerts
          </p>
        </div>

        {/* Sign In Card */}
        <div className="w-full rounded-3xl border border-[var(--vt-border)] bg-[var(--vt-surface)]/95 p-6 shadow-xl">
          <form onSubmit={handleSubmit} className="space-y-4">
            <h2 className="text-lg font-semibold font-display">Sign In</h2>

            {isCheckingAutoLogin && (
              <div className="flex items-center gap-3 p-3 rounded-xl bg-cyan-500/12 border border-cyan-500/35 text-xs">
                <Loader2 className="w-4 h-4 animate-spin text-[var(--vt-primary)] shrink-0" />
                <span>Signing in with saved credentials...</span>
              </div>
            )}

            <div>
              <label
                htmlFor="login-username"
                className="block text-xs font-medium text-[var(--vt-text-muted)] mb-1.5"
              >
                Username
              </label>
              <div className="relative">
                <User className="w-4 h-4 absolute left-3.5 top-1/2 -translate-y-1/2 text-[var(--vt-text-muted)]" />
                <input
                  id="login-username"
                  type="text"
                  value={username}
                  onChange={(e) => setUsername(e.target.value)}
                  disabled={isBusy || isCheckingAutoLogin}
                  placeholder="Traccar username or email"
                  autoComplete="username"
                  className="w-full pl-10 pr-3.5 py-2.5 text-sm rounded-xl border border-[var(--vt-border)] bg-[var(--vt-bg)] text-[var(--vt-text)] focus:outline-none focus:ring-2 focus:ring-cyan-500 disabled:opacity-50"
                />
              </div>
            </div>

            <div>
              <label
                htmlFor="login-password"
                className="block text-xs font-medium text-[var(--vt-text-muted)] mb-1.5"
              >
                Password
              </label>
              <div className="relative">
                <Lock className="w-4 h-4 absolute left-3.5 top-1/2 -translate-y-1/2 text-[var(--vt-text-muted)]" />
                <input
                  id="login-password"
                  type={showPassword ? 'text' : 'password'}
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                  disabled={isBusy || isCheckingAutoLogin}
                  placeholder="Password"
                  autoComplete="current-password"
                  className="w-full pl-10 pr-10 py-2.5 text-sm rounded-xl border border-[var(--vt-border)] bg-[var(--vt-bg)] text-[var(--vt-text)] focus:outline-none focus:ring-2 focus:ring-cyan-500 disabled:opacity-50"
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

            <label className="flex items-center gap-2.5 text-sm cursor-pointer select-none py-1">
              <input
                type="checkbox"
                checked={rememberMe}
                onChange={(e) => setRememberMe(e.target.checked)}
                disabled={isBusy || isCheckingAutoLogin}
                className="w-4 h-4 rounded border-[var(--vt-border)] accent-cyan-500"
              />
              <span>Remember me on this device</span>
            </label>

            {errorMessage && (
              <div className="p-3 rounded-xl bg-red-500/15 text-red-500 text-xs font-medium">
                {errorMessage}
              </div>
            )}

            <button
              type="submit"
              disabled={!canSubmit}
              className="w-full h-12 rounded-xl bg-[var(--vt-primary)] text-[var(--vt-on-primary)] text-sm font-semibold flex items-center justify-center gap-2 disabled:opacity-40 hover:opacity-90 transition-opacity"
            >
              {isBusy || isCheckingAutoLogin ? (
                <Loader2 className="w-5 h-5 animate-spin" />
              ) : (
                'Sign In'
              )}
            </button>
          </form>
        </div>

        {/* Compact Help / Account Creation Banner */}
        <div className="w-full rounded-2xl border border-[var(--vt-border)] bg-[var(--vt-surface)]/90 px-4 py-3 space-y-2">
          <div className="flex items-center justify-between gap-2">
            <div className="flex items-center gap-1.5">
              <HelpCircle className="w-4 h-4 text-[var(--vt-primary)] shrink-0" />
              <span className="text-xs font-semibold">Help / Account Creation</span>
            </div>
            <span className="text-xs text-[var(--vt-text-muted)] truncate">{contactName}</span>
          </div>

          <div className="flex flex-wrap items-center gap-2 pt-0.5">
            <a
              href={`tel:${contactPhone}`}
              onClick={() => copyContact('Phone number', contactPhone)}
              className="inline-flex items-center gap-1.5 px-2.5 py-2 rounded-lg text-xs font-mono hover:bg-[var(--vt-surface-variant)] transition-colors"
            >
              <Phone className="w-3.5 h-3.5 text-[var(--vt-primary)] shrink-0" />
              <span>{contactPhone}</span>
            </a>
            <a
              href={`mailto:${contactEmail}?subject=${encodeURIComponent('ViewTrack Account & Support')}`}
              onClick={() => copyContact('Email address', contactEmail)}
              className="inline-flex items-center gap-1.5 px-2.5 py-2 rounded-lg text-xs font-mono hover:bg-[var(--vt-surface-variant)] transition-colors truncate"
            >
              <Mail className="w-3.5 h-3.5 text-[var(--vt-primary)] shrink-0" />
              <span className="truncate">{contactEmail}</span>
            </a>
          </div>
        </div>

        {/* Direct Android APK Download (shown when public/viewtrack.apk is hosted) */}
        {apkInfo.available && (
          <a
            href="/viewtrack.apk"
            download="viewtrack.apk"
            className="w-full rounded-2xl border border-[var(--vt-primary)]/40 bg-[var(--vt-surface)]/90 px-4 py-3 flex items-center justify-between gap-3 hover:bg-[var(--vt-surface-variant)] transition-colors"
          >
            <div className="flex items-center gap-2.5 min-w-0">
              <div className="p-2 rounded-xl bg-[var(--vt-primary-container)] text-[var(--vt-primary)] shrink-0">
                <Smartphone className="w-4 h-4" />
              </div>
              <div className="min-w-0">
                <div className="text-xs font-semibold">Download Android App (.apk)</div>
                <div className="text-[11px] text-[var(--vt-text-muted)] font-mono">
                  viewtrack.apk
                  {apkInfo.sizeBytes
                    ? ` · ${(apkInfo.sizeBytes / (1024 * 1024)).toFixed(1)} MB`
                    : ''}
                </div>
              </div>
            </div>
            <Download className="w-4 h-4 text-[var(--vt-primary)] shrink-0" />
          </a>
        )}
      </div>
    </div>
  );
};
