import React, { useEffect, useState } from 'react';
import {
  Copy,
  Download,
  Fingerprint,
  HelpCircle,
  Loader2,
  Mail,
  Phone,
  Smartphone,
  User
} from 'lucide-react';
import { MAP_TYPE_META, TraccarMapType } from '../types/viewtrack';
import { useViewTrack } from '../context/ViewTrackContext';
import { formatLocalTime } from '../domain/trackingMath';
import { formatVersionName, parseReleaseNumber } from '../domain/driveUpdateParser';
import { CURRENT_VERSION_CODE, CURRENT_VERSION_NAME } from '../data/localStore';
import { SetEnginePinDialog } from '../components/SecurityGate';
import { openExternalUrl } from '../components/CommonComponents';
import { formatAccessUntilDate } from '../components/SubscriptionViews';

export const SettingsScreen: React.FC<{
  onOpenConnectDialog: () => void;
}> = ({ onOpenConnectDialog }) => {
  const {
    config,
    connectionStatus,
    lastSyncTimeMs,
    subscriptionUi,
    updateState,
    isCheckingUpdates,
    disconnect,
    setUseMetricUnits,
    setPollIntervalSeconds,
    setMapType,
    setDarkMode,
    setEngineLockEnabled,
    saveEnginePin,
    clearEnginePin,
    saveAndCheckForUpdates,
    clearLocalCache
  } = useViewTrack();

  const [showPinSetupDialog, setShowPinSetupDialog] = useState(false);
  const [copyToast, setCopyToast] = useState<string | null>(null);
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

  const currentReleaseNum = parseReleaseNumber(CURRENT_VERSION_NAME) ?? CURRENT_VERSION_CODE;
  const currentVersionLabel = formatVersionName(currentReleaseNum);
  const hasPin = config.enginePinHash.trim().length > 0;
  const showAccessUntil = Boolean(
    subscriptionUi.data && !subscriptionUi.data.admin && subscriptionUi.data.exp > 0
  );

  const copyText = async (label: string, value: string) => {
    try {
      await navigator.clipboard.writeText(value);
      setCopyToast(`${label} copied`);
    } catch {
      setCopyToast(value);
    }
    window.setTimeout(() => setCopyToast(null), 2500);
  };

  return (
    <div className="h-full w-full overflow-y-auto px-4 pb-10">
      <div className="max-w-2xl mx-auto pt-4 space-y-3.5">
        {/* Traccar Account */}
        <section className="rounded-2xl border border-[var(--vt-border)] bg-[var(--vt-surface)] p-4 space-y-3">
          <h2 className="text-base font-semibold font-display">Traccar Account</h2>
          <p className="text-sm text-[var(--vt-text-muted)]">
            {connectionStatus.status === 'connected'
              ? `Signed in as ${connectionStatus.userLabel}`
              : connectionStatus.status === 'connecting'
                ? 'Signing in...'
                : connectionStatus.status === 'error'
                  ? `Error: ${connectionStatus.message}`
                  : 'Not signed in'}
          </p>
          {showAccessUntil && subscriptionUi.data && (
            <p className="text-xs font-medium text-[var(--vt-text)]">
              Access until {formatAccessUntilDate(subscriptionUi.data.exp)}
            </p>
          )}
          {lastSyncTimeMs !== null && (
            <p className="text-xs font-mono text-[var(--vt-primary)]">
              Last telemetry sync: {formatLocalTime(lastSyncTimeMs)}
            </p>
          )}
          <div className="flex gap-2">
            {connectionStatus.status === 'connected' ? (
              <button
                type="button"
                onClick={disconnect}
                className="flex-1 py-2.5 px-4 rounded-xl border border-[var(--vt-border)] text-sm font-semibold hover:bg-[var(--vt-surface-variant)] transition-colors"
              >
                Sign Out
              </button>
            ) : (
              <button
                type="button"
                onClick={onOpenConnectDialog}
                className="flex-1 py-2.5 px-4 rounded-xl bg-[var(--vt-primary)] text-[var(--vt-on-primary)] text-sm font-semibold hover:opacity-90 transition-opacity"
              >
                Sign In
              </button>
            )}
          </div>
        </section>

        {/* Appearance */}
        <section className="rounded-2xl border border-[var(--vt-border)] bg-[var(--vt-surface)] p-4 space-y-2.5">
          <h2 className="text-base font-semibold font-display">Appearance</h2>
          <p className="text-xs text-[var(--vt-text-muted)]">
            {config.darkMode
              ? 'Dark mode active (current default look)'
              : 'Light mode active (white background)'}
          </p>
          <div className="flex gap-2">
            <button
              type="button"
              onClick={() => setDarkMode(true)}
              className={`px-3.5 py-1.5 rounded-lg text-xs font-semibold border transition-colors ${
                config.darkMode
                  ? 'bg-[var(--vt-primary-container)] border-[var(--vt-primary)] text-[var(--vt-on-primary-container)]'
                  : 'border-[var(--vt-border)] text-[var(--vt-text-muted)]'
              }`}
            >
              Dark Mode
            </button>
            <button
              type="button"
              onClick={() => setDarkMode(false)}
              className={`px-3.5 py-1.5 rounded-lg text-xs font-semibold border transition-colors ${
                !config.darkMode
                  ? 'bg-[var(--vt-primary-container)] border-[var(--vt-primary)] text-[var(--vt-on-primary-container)]'
                  : 'border-[var(--vt-border)] text-[var(--vt-text-muted)]'
              }`}
            >
              Light Mode
            </button>
          </div>
        </section>

        {/* Telemetry & Polling */}
        <section className="rounded-2xl border border-[var(--vt-border)] bg-[var(--vt-surface)] p-4 space-y-3.5">
          <h2 className="text-base font-semibold font-display">Telemetry &amp; Polling</h2>

          <div className="flex items-center justify-between gap-3">
            <div>
              <div className="text-sm font-medium">Metric Speed Units (km/h)</div>
              <div className="text-xs text-[var(--vt-text-muted)]">
                Disable for miles per hour (mph)
              </div>
            </div>
            <label className="relative inline-flex items-center cursor-pointer shrink-0">
              <input
                type="checkbox"
                checked={config.useMetricUnits}
                onChange={(e) => setUseMetricUnits(e.target.checked)}
                className="sr-only peer"
                aria-label="Metric Speed Units"
              />
              <div className="w-11 h-6 bg-[var(--vt-surface-variant)] border border-[var(--vt-border)] rounded-full peer peer-checked:bg-[var(--vt-primary)] after:content-[''] after:absolute after:top-0.5 after:left-0.5 after:bg-white after:rounded-full after:h-5 after:w-5 after:transition-all peer-checked:after:translate-x-5" />
            </label>
          </div>

          <div className="space-y-1.5">
            <div className="text-sm font-medium">Fallback Sync Interval</div>
            <div className="flex flex-wrap gap-2">
              {[3, 5, 10, 30].map((sec) => {
                const active = config.pollIntervalSeconds === sec;
                return (
                  <button
                    key={sec}
                    type="button"
                    onClick={() => setPollIntervalSeconds(sec)}
                    className={`px-3 py-1.5 rounded-lg text-xs font-mono font-semibold border transition-colors ${
                      active
                        ? 'bg-[var(--vt-primary-container)] border-[var(--vt-primary)] text-[var(--vt-on-primary-container)]'
                        : 'border-[var(--vt-border)] text-[var(--vt-text-muted)]'
                    }`}
                  >
                    {sec}s
                  </button>
                );
              })}
            </div>
          </div>

          <div className="space-y-1.5">
            <div className="text-sm font-medium">Traccar Map Type</div>
            <div className="flex flex-wrap gap-2">
              {(Object.values(TraccarMapType) as TraccarMapType[]).map((mt) => {
                const active = config.mapType === mt;
                return (
                  <button
                    key={mt}
                    type="button"
                    onClick={() => setMapType(mt)}
                    className={`px-3 py-1.5 rounded-lg text-xs font-semibold border transition-colors ${
                      active
                        ? 'bg-[var(--vt-primary-container)] border-[var(--vt-primary)] text-[var(--vt-on-primary-container)]'
                        : 'border-[var(--vt-border)] text-[var(--vt-text-muted)]'
                    }`}
                  >
                    {MAP_TYPE_META[mt].label}
                  </button>
                );
              })}
            </div>
          </div>
        </section>

        {/* Security & Engine Lock */}
        <section className="rounded-2xl border border-[var(--vt-border)] bg-[var(--vt-surface)] p-4 space-y-3">
          <div className="flex items-center gap-2">
            <Fingerprint className="w-5 h-5 text-[var(--vt-primary)]" />
            <h2 className="text-base font-semibold font-display">Security &amp; Engine Lock</h2>
          </div>

          <div className="flex items-center justify-between gap-3">
            <div>
              <div className="text-sm font-medium">Lock Engine Cut / Start</div>
              <div className="text-xs text-[var(--vt-text-muted)]">
                Require ViewTrack PIN confirmation before sending engine commands
              </div>
            </div>
            <label className="relative inline-flex items-center cursor-pointer shrink-0">
              <input
                type="checkbox"
                checked={config.engineLockEnabled}
                onChange={(e) => {
                  const next = e.target.checked;
                  if (next && !hasPin) {
                    setShowPinSetupDialog(true);
                  }
                  setEngineLockEnabled(next);
                }}
                className="sr-only peer"
                aria-label="Lock Engine Cut or Start"
              />
              <div className="w-11 h-6 bg-[var(--vt-surface-variant)] border border-[var(--vt-border)] rounded-full peer peer-checked:bg-[var(--vt-primary)] after:content-[''] after:absolute after:top-0.5 after:left-0.5 after:bg-white after:rounded-full after:h-5 after:w-5 after:transition-all peer-checked:after:translate-x-5" />
            </label>
          </div>

          <button
            type="button"
            onClick={() => setShowPinSetupDialog(true)}
            className="w-full py-2.5 px-4 rounded-xl border border-[var(--vt-border)] text-sm font-semibold hover:bg-[var(--vt-surface-variant)] transition-colors"
          >
            {hasPin ? 'Change / Remove Custom PIN' : 'Set Optional 4–6 Digit PIN'}
          </button>
        </section>

        {/* App Updates Card */}
        <section className="rounded-2xl border border-[var(--vt-border)] bg-[var(--vt-surface)] px-4 py-3 flex items-center justify-between gap-3">
          <div className="min-w-0 space-y-1">
            <div className="flex items-center gap-2 flex-wrap">
              <span className="px-2.5 py-1 rounded-lg bg-[var(--vt-primary-container)] border border-[var(--vt-primary)]/40 text-xs font-mono font-bold text-[var(--vt-primary)]">
                {currentVersionLabel}
              </span>
              <span className="text-xs text-[var(--vt-text-muted)] truncate">
                {updateState.lastCheckMessage || 'Releases follow ViewTrack VTn'}
              </span>
            </div>
            {updateState.availableDownloadUrl && (
              <button
                type="button"
                onClick={() => openExternalUrl(updateState.availableDownloadUrl!)}
                className="mt-1 text-xs font-semibold text-[var(--vt-primary)] hover:underline"
              >
                Download {updateState.availableVersionName || 'Update'}
              </button>
            )}
          </div>
          <button
            type="button"
            disabled={isCheckingUpdates || !updateState.driveFolderInput.trim()}
            onClick={() =>
              saveAndCheckForUpdates(updateState.driveFolderInput, updateState.driveApiKey)
            }
            className="inline-flex items-center gap-2 px-4 py-2 rounded-xl bg-[var(--vt-primary)] text-[var(--vt-on-primary)] text-xs font-semibold disabled:opacity-40 hover:opacity-90 transition-opacity whitespace-nowrap shrink-0"
          >
            {isCheckingUpdates ? (
              <>
                <Loader2 className="w-3.5 h-3.5 animate-spin" />
                <span>Checking...</span>
              </>
            ) : (
              <span>Check Now</span>
            )}
          </button>
        </section>

        {/* Android APK Download */}
        <section className="rounded-2xl border border-[var(--vt-border)] bg-[var(--vt-surface)] p-4 flex items-center justify-between gap-3">
          <div className="flex items-center gap-3 min-w-0">
            <div className="p-2.5 rounded-xl bg-[var(--vt-primary-container)] text-[var(--vt-primary)] shrink-0">
              <Smartphone className="w-4 h-4" />
            </div>
            <div className="min-w-0">
              <div className="text-sm font-semibold font-display">Android App (.apk)</div>
              <div className="text-xs text-[var(--vt-text-muted)]">
                {apkInfo.available
                  ? `Direct download (${
                      apkInfo.sizeBytes
                        ? `${(apkInfo.sizeBytes / (1024 * 1024)).toFixed(1)} MB`
                        : 'viewtrack.apk'
                    })`
                  : 'Place signed viewtrack.apk in public/ to enable direct download'}
              </div>
            </div>
          </div>
          {apkInfo.available && (
            <a
              href="/viewtrack.apk"
              download="viewtrack.apk"
              className="inline-flex items-center gap-1.5 px-4 py-2 rounded-xl bg-[var(--vt-primary)] text-[var(--vt-on-primary)] text-xs font-semibold hover:opacity-90 transition-opacity whitespace-nowrap shrink-0"
            >
              <Download className="w-3.5 h-3.5" />
              <span>Download APK</span>
            </a>
          )}
        </section>

        {/* Help & Contact Card */}
        <section className="rounded-2xl border border-[var(--vt-border)] bg-[var(--vt-surface)] p-4 space-y-2.5">
          <div className="flex items-center gap-2">
            <HelpCircle className="w-5 h-5 text-[var(--vt-primary)]" />
            <h2 className="text-base font-semibold font-display">Help &amp; Contact</h2>
          </div>
          <p className="text-xs text-[var(--vt-text-muted)]">
            Need assistance with your fleet or account? Reach out directly:
          </p>

          <div className="divide-y divide-[var(--vt-border)]/60">
            <div className="flex items-center gap-3 py-2">
              <User className="w-4 h-4 text-[var(--vt-primary)] shrink-0" />
              <div className="min-w-0 flex-1">
                <div className="text-[11px] text-[var(--vt-text-muted)]">Name</div>
                <div className="text-sm">Allan Lumala</div>
              </div>
            </div>

            <div className="flex items-center gap-3 py-2">
              <Phone className="w-4 h-4 text-[var(--vt-primary)] shrink-0" />
              <a
                href="tel:+256755595489"
                className="min-w-0 flex-1 hover:text-[var(--vt-primary)] transition-colors"
              >
                <div className="text-[11px] text-[var(--vt-text-muted)]">Contact</div>
                <div className="text-sm font-mono">+256755595489</div>
              </a>
              <button
                type="button"
                onClick={() => copyText('Phone number', '+256755595489')}
                aria-label="Copy phone number"
                className="p-2 rounded-lg text-[var(--vt-text-muted)] hover:text-[var(--vt-text)] hover:bg-[var(--vt-surface-variant)]"
              >
                <Copy className="w-4 h-4" />
              </button>
            </div>

            <div className="flex items-center gap-3 py-2">
              <Mail className="w-4 h-4 text-[var(--vt-primary)] shrink-0" />
              <a
                href={`mailto:2026.viewtrack@gmail.com?subject=${encodeURIComponent(
                  'ViewTrack Account & Support'
                )}`}
                className="min-w-0 flex-1 hover:text-[var(--vt-primary)] transition-colors"
              >
                <div className="text-[11px] text-[var(--vt-text-muted)]">Email</div>
                <div className="text-sm font-mono truncate">2026.viewtrack@gmail.com</div>
              </a>
              <button
                type="button"
                onClick={() => copyText('Email address', '2026.viewtrack@gmail.com')}
                aria-label="Copy email address"
                className="p-2 rounded-lg text-[var(--vt-text-muted)] hover:text-[var(--vt-text)] hover:bg-[var(--vt-surface-variant)]"
              >
                <Copy className="w-4 h-4" />
              </button>
            </div>
          </div>
        </section>

        {/* Local Storage Card */}
        <section className="rounded-2xl border border-[var(--vt-border)] bg-[var(--vt-surface)] p-4 space-y-3">
          <h2 className="text-base font-semibold font-display">On-Device Storage</h2>
          <p className="text-xs text-[var(--vt-text-muted)]">
            ViewTrack stores all GPS trails, geofences, alert logs, and account settings locally
            in browser storage on this device. No cloud database is used.
          </p>
          <button
            type="button"
            onClick={clearLocalCache}
            className="w-full py-2.5 px-4 rounded-xl border border-red-500/50 text-red-500 text-sm font-semibold hover:bg-red-500/10 transition-colors"
          >
            Clear Cached Trails &amp; Alerts
          </button>
        </section>
      </div>

      {copyToast && (
        <div className="fixed bottom-24 left-1/2 -translate-x-1/2 z-40 px-4 py-2 rounded-xl bg-[var(--vt-surface)] border border-[var(--vt-border)] shadow-xl text-xs font-medium">
          {copyToast}
        </div>
      )}

      {showPinSetupDialog && (
        <SetEnginePinDialog
          hasExistingPin={hasPin}
          onSavePin={async (pin) => {
            const res = await saveEnginePin(pin);
            if (res.ok) setShowPinSetupDialog(false);
          }}
          onRemovePin={() => {
            clearEnginePin();
            setShowPinSetupDialog(false);
          }}
          onDismiss={() => setShowPinSetupDialog(false)}
        />
      )}
    </div>
  );
};
