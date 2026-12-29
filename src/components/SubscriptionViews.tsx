import React, { useState } from 'react';
import {
  AlertTriangle,
  Loader2,
  LogOut,
  Mail,
  Phone,
  RefreshCw,
  ShieldAlert,
  WifiOff
} from 'lucide-react';
import { SubscriptionPlan } from '../types/viewtrack';
import { ModalShell } from './CommonComponents';

export const SUPPORT_PHONE = '0755595489';
export const SUPPORT_EMAIL = '2026.viewtrack@gmail.com';
const DAY_MS = 24 * 60 * 60 * 1000;
export const WARNING_THRESHOLD_MS = 14 * DAY_MS;

export function formatAccessUntilDate(expMs: number): string {
  try {
    return new Intl.DateTimeFormat(undefined, {
      year: 'numeric',
      month: 'short',
      day: 'numeric'
    }).format(new Date(expMs));
  } catch {
    return new Date(expMs).toDateString();
  }
}

export function buildExpiryWarningMessage(plan: SubscriptionPlan, remainingMs: number): string {
  const days = Math.floor(Math.max(0, remainingMs) / DAY_MS);
  const when = days === 0 ? 'today' : days === 1 ? 'in 1 day' : `in ${days} days`;
  if (plan === 'trial') {
    return `Your free trial ends ${when}. Contact ${SUPPORT_PHONE} to subscribe.`;
  }
  return `Your subscription ends ${when}. Contact ${SUPPORT_PHONE} to renew.`;
}

export const SubscriptionVerifyingScreen: React.FC = () => {
  return (
    <div className="min-h-screen w-screen bg-[var(--vt-bg)] text-[var(--vt-text)] flex items-center justify-center p-6">
      <div className="w-full max-w-sm rounded-2xl border border-[var(--vt-border)] bg-[var(--vt-surface)] p-7 shadow-2xl flex flex-col items-center text-center gap-4">
        <img
          src="/viewtrack-logo.jpg"
          alt="ViewTrack"
          className="w-14 h-14 rounded-2xl object-cover shadow-md"
        />
        <div className="flex items-center gap-2.5 text-sm font-medium text-[var(--vt-text)]">
          <Loader2 className="w-4 h-4 animate-spin text-[var(--vt-primary)]" />
          <span>Verifying your subscription...</span>
        </div>
        <p className="text-xs text-[var(--vt-text-muted)]">
          Checking account access with ViewTrack.
        </p>
      </div>
    </div>
  );
};

export const SubscriptionBlockedScreen: React.FC<{
  mode: 'expired' | 'network';
  isChecking: boolean;
  onRetry: () => void;
  onSignOut: () => void;
}> = ({ mode, isChecking, onRetry, onSignOut }) => {
  const isNetwork = mode === 'network';

  return (
    <div className="min-h-screen w-screen bg-[var(--vt-bg)] text-[var(--vt-text)] flex items-center justify-center p-5">
      <div className="w-full max-w-md rounded-2xl border border-[var(--vt-border)] bg-[var(--vt-surface)] p-6 sm:p-7 shadow-2xl space-y-5">
        <div className="flex items-center gap-3.5">
          <div
            className={`w-12 h-12 rounded-2xl flex items-center justify-center shrink-0 ${
              isNetwork
                ? 'bg-amber-500/15 text-amber-400 border border-amber-500/30'
                : 'bg-red-500/15 text-red-400 border border-red-500/30'
            }`}
          >
            {isNetwork ? <WifiOff className="w-6 h-6" /> : <ShieldAlert className="w-6 h-6" />}
          </div>
          <div className="min-w-0">
            <div className="text-xs font-mono uppercase tracking-wider text-[var(--vt-text-muted)]">
              ViewTrack Access
            </div>
            <h1 className="text-lg font-bold font-display text-[var(--vt-text)] leading-snug">
              {isNetwork ? 'Connection Required' : 'Subscription Inactive'}
            </h1>
          </div>
        </div>

        <p className="text-sm text-[var(--vt-text)] leading-relaxed">
          {isNetwork
            ? "Can't verify your subscription. Check your internet connection."
            : "Your subscription has expired or hasn't been activated."}
        </p>

        <div className="rounded-xl border border-[var(--vt-border)] bg-[var(--vt-surface-variant)]/50 p-3.5 space-y-2">
          <a
            href={`tel:${SUPPORT_PHONE}`}
            className="flex items-center gap-2.5 text-sm font-medium text-[var(--vt-primary)] hover:underline py-1"
          >
            <Phone className="w-4 h-4 shrink-0" />
            <span>Phone: {SUPPORT_PHONE}</span>
          </a>
          <a
            href={`mailto:${SUPPORT_EMAIL}`}
            className="flex items-center gap-2.5 text-sm font-medium text-[var(--vt-primary)] hover:underline py-1 break-all"
          >
            <Mail className="w-4 h-4 shrink-0" />
            <span>Email: {SUPPORT_EMAIL}</span>
          </a>
        </div>

        <div className="flex flex-col sm:flex-row gap-2.5 pt-1">
          <button
            type="button"
            disabled={isChecking}
            onClick={onRetry}
            className="flex-1 py-2.5 px-4 rounded-xl bg-[var(--vt-primary)] text-[var(--vt-on-primary)] text-sm font-semibold hover:opacity-90 disabled:opacity-60 transition-opacity flex items-center justify-center gap-2"
          >
            {isChecking ? (
              <Loader2 className="w-4 h-4 animate-spin" />
            ) : (
              <RefreshCw className="w-4 h-4" />
            )}
            <span>{isNetwork ? 'Try again' : 'Check again'}</span>
          </button>

          <button
            type="button"
            disabled={isChecking}
            onClick={onSignOut}
            className="flex-1 py-2.5 px-4 rounded-xl border border-[var(--vt-border)] text-sm font-semibold hover:bg-[var(--vt-surface-variant)] disabled:opacity-60 transition-colors flex items-center justify-center gap-2"
          >
            <LogOut className="w-4 h-4" />
            <span>Sign out</span>
          </button>
        </div>
      </div>
    </div>
  );
};

export const SubscriptionWarningBanner: React.FC<{
  plan: SubscriptionPlan;
  remainingMs: number;
}> = ({ plan, remainingMs }) => {
  const [contactOpen, setContactOpen] = useState(false);

  if (remainingMs <= 0 || remainingMs > WARNING_THRESHOLD_MS) {
    return null;
  }

  const message = buildExpiryWarningMessage(plan, remainingMs);

  return (
    <>
      <button
        type="button"
        onClick={() => setContactOpen(true)}
        className="w-full shrink-0 px-3 sm:px-5 py-2 bg-amber-500/15 border-b border-amber-500/35 text-amber-900 dark:text-amber-200 hover:bg-amber-500/20 transition-colors flex items-center justify-center gap-2 text-xs sm:text-sm font-medium text-center cursor-pointer z-20"
      >
        <AlertTriangle className="w-4 h-4 shrink-0 text-amber-700 dark:text-amber-400" />
        <span>{message}</span>
      </button>

      <ModalShell
        open={contactOpen}
        onClose={() => setContactOpen(false)}
        title="Renew or Subscribe"
      >
        <div className="space-y-4">
          <p className="text-sm text-[var(--vt-text-muted)]">{message}</p>
          <div className="space-y-2.5">
            <a
              href={`tel:${SUPPORT_PHONE}`}
              className="w-full flex items-center justify-between gap-3 px-4 py-3 rounded-xl bg-[var(--vt-primary)] text-[var(--vt-on-primary)] text-sm font-semibold hover:opacity-90 transition-opacity"
            >
              <span className="flex items-center gap-2.5">
                <Phone className="w-4 h-4" />
                <span>Call {SUPPORT_PHONE}</span>
              </span>
              <span className="text-xs opacity-80">Phone</span>
            </a>

            <a
              href={`mailto:${SUPPORT_EMAIL}`}
              className="w-full flex items-center justify-between gap-3 px-4 py-3 rounded-xl border border-[var(--vt-border)] bg-[var(--vt-surface-variant)] text-sm font-semibold hover:bg-[var(--vt-surface)] transition-colors"
            >
              <span className="flex items-center gap-2.5 truncate">
                <Mail className="w-4 h-4 shrink-0 text-[var(--vt-primary)]" />
                <span className="truncate">{SUPPORT_EMAIL}</span>
              </span>
              <span className="text-xs text-[var(--vt-text-muted)] shrink-0">Email</span>
            </a>
          </div>
        </div>
      </ModalShell>
    </>
  );
};
