import React, { useEffect, useState } from 'react';
import {
  ArrowLeft,
  BarChart3,
  Bell,
  Car,
  History,
  LocateFixed,
  Map as MapIcon,
  Settings as SettingsIcon
} from 'lucide-react';
import { AppRoute } from './types/viewtrack';
import { useViewTrack, ViewTrackProvider } from './context/ViewTrackContext';
import { LoginScreen } from './screens/LoginScreen';
import { LiveTrackingMapScreen } from './screens/LiveTrackingMapScreen';
import { FleetScreen } from './screens/FleetScreen';
import { ReportsScreen } from './screens/ReportsScreen';
import { GeofencesScreen } from './screens/GeofencesScreen';
import { AlertsScreen } from './screens/AlertsScreen';
import { SettingsScreen } from './screens/SettingsScreen';
import { ConnectTraccarDialog } from './components/ConnectTraccarDialog';
import { ModalShell, openExternalUrl } from './components/CommonComponents';
import {
  SubscriptionBlockedScreen,
  SubscriptionVerifyingScreen,
  SubscriptionWarningBanner,
  WARNING_THRESHOLD_MS
} from './components/SubscriptionViews';
import { formatVersionName } from './domain/driveUpdateParser';

const TOP_TABS: Array<{
  route: Exclude<AppRoute, 'settings'>;
  label: string;
  Icon: React.ComponentType<{ className?: string }>;
}> = [
  { route: 'map', label: 'Live Map', Icon: MapIcon },
  { route: 'fleet', label: 'Fleet', Icon: Car },
  { route: 'reports', label: 'Reports', Icon: BarChart3 },
  { route: 'geofences', label: 'Geofences', Icon: LocateFixed },
  { route: 'alerts', label: 'Alerts', Icon: Bell }
];

const ROUTE_TITLES: Record<AppRoute, string> = {
  map: 'ViewTrack',
  fleet: 'Fleet Vehicles',
  reports: 'Reports',
  geofences: 'Geofence Zones',
  alerts: 'Alerts & Events',
  settings: 'Settings'
};

const ViewTrackAppShell: React.FC = () => {
  const {
    config,
    updateState,
    connectionStatus,
    unreadAlertCount,
    selectedDeviceId,
    playbackState,
    feedbackBanner,
    isAuthBusy,
    isCheckingAutoLogin,
    authError,
    showLoginPage,
    currentReleaseNumber,
    subscriptionUi,
    clearFeedbackBanner,
    clearAuthError,
    connect,
    disconnect,
    recheckSubscription,
    selectDevice,
    openPlaybackForDevice,
    exitPlaybackMode
  } = useViewTrack();

  const [currentRoute, setCurrentRoute] = useState<AppRoute>('map');
  const [previousRoute, setPreviousRoute] = useState<Exclude<AppRoute, 'settings'>>('map');
  const [showConnectDialog, setShowConnectDialog] = useState(false);
  const [dismissedUpdateVersion, setDismissedUpdateVersion] = useState<number | null>(null);
  const [loginFeedback, setLoginFeedback] = useState<string | null>(null);

  // Auto-dismiss feedback toast
  useEffect(() => {
    if (!feedbackBanner) return;
    const t = window.setTimeout(clearFeedbackBanner, 3200);
    return () => window.clearTimeout(t);
  }, [feedbackBanner, clearFeedbackBanner]);

  // Reset route when returning to login screen
  useEffect(() => {
    if (showLoginPage) {
      setShowConnectDialog(false);
      setCurrentRoute('map');
    }
  }, [showLoginPage]);

  // Auto-close connect dialog once connected
  useEffect(() => {
    if (showConnectDialog && connectionStatus.status === 'connected' && !isAuthBusy) {
      setShowConnectDialog(false);
      clearAuthError();
    }
  }, [showConnectDialog, connectionStatus.status, isAuthBusy, clearAuthError]);

  const navigateTab = (route: Exclude<AppRoute, 'settings'>) => {
    setPreviousRoute(route);
    setCurrentRoute(route);
  };

  const openSettings = () => {
    if (currentRoute !== 'settings') {
      setPreviousRoute(currentRoute);
      setCurrentRoute('settings');
    }
  };

  const openConnect = () => {
    clearAuthError();
    setShowConnectDialog(true);
  };

  const pendingVersion = updateState.availableVersionNumber;
  const pendingUrl = updateState.availableDownloadUrl;
  const showUpdateModal =
    !showConnectDialog &&
    pendingVersion !== null &&
    pendingVersion > currentReleaseNumber &&
    Boolean(pendingUrl) &&
    dismissedUpdateVersion !== pendingVersion;

  if (showLoginPage) {
    return (
      <>
        <LoginScreen
          currentConfig={config}
          isBusy={isAuthBusy}
          isCheckingAutoLogin={isCheckingAutoLogin}
          errorMessage={authError}
          onConnect={(cfg) => {
            connect(cfg);
          }}
          onFeedback={(msg) => {
            setLoginFeedback(msg);
            window.setTimeout(() => setLoginFeedback(null), 2500);
          }}
        />
        {(loginFeedback || feedbackBanner) && (
          <div className="fixed bottom-5 left-1/2 -translate-x-1/2 z-50 px-4 py-2 rounded-xl bg-[var(--vt-surface)] border border-[var(--vt-border)] shadow-xl text-xs font-medium">
            {loginFeedback || feedbackBanner}
          </div>
        )}
      </>
    );
  }

  if (!showLoginPage && subscriptionUi.phase === 'verifying') {
    return <SubscriptionVerifyingScreen />;
  }

  if (
    !showLoginPage &&
    (subscriptionUi.phase === 'blocked_expired' || subscriptionUi.phase === 'blocked_network')
  ) {
    return (
      <SubscriptionBlockedScreen
        mode={subscriptionUi.phase === 'blocked_network' ? 'network' : 'expired'}
        isChecking={subscriptionUi.isChecking}
        onRetry={() => {
          recheckSubscription();
        }}
        onSignOut={() => {
          disconnect();
        }}
      />
    );
  }

  const showExpiryWarningBanner = Boolean(
    subscriptionUi.phase === 'allowed' &&
      subscriptionUi.data &&
      !subscriptionUi.data.admin &&
      subscriptionUi.remainingMs !== null &&
      subscriptionUi.remainingMs > 0 &&
      subscriptionUi.remainingMs <= WARNING_THRESHOLD_MS
  );

  return (
    <div className="h-screen w-screen flex flex-col bg-[var(--vt-bg)] text-[var(--vt-text)] overflow-hidden">
      {showExpiryWarningBanner && subscriptionUi.data && subscriptionUi.remainingMs !== null && (
        <SubscriptionWarningBanner
          plan={subscriptionUi.data.plan}
          remainingMs={subscriptionUi.remainingMs}
        />
      )}

      {/* Top App Bar */}
      <header className="h-14 shrink-0 border-b border-[var(--vt-border)] bg-[var(--vt-surface)] px-3 sm:px-5 flex items-center justify-between gap-2 z-20">
        <div className="flex items-center gap-2.5 min-w-0">
          {currentRoute === 'settings' ? (
            <button
              type="button"
              onClick={() => setCurrentRoute(previousRoute)}
              aria-label="Back"
              className="p-2 -ml-1 rounded-xl hover:bg-[var(--vt-surface-variant)] transition-colors"
            >
              <ArrowLeft className="w-5 h-5" />
            </button>
          ) : (
            <img
              src="/viewtrack-logo.jpg"
              alt="ViewTrack"
              className="w-8 h-8 rounded-lg object-cover shrink-0"
            />
          )}
          <h1 className="text-lg font-bold font-display truncate">
            {ROUTE_TITLES[currentRoute]}
          </h1>
        </div>

        <div className="flex items-center gap-1 shrink-0">
          {currentRoute === 'map' && (
            <button
              type="button"
              onClick={() => {
                if (playbackState.isActive) {
                  exitPlaybackMode();
                } else {
                  openPlaybackForDevice(selectedDeviceId);
                }
              }}
              aria-label="Historical Route Playback"
              title="Historical Route Playback"
              className={`p-2 rounded-xl transition-colors ${
                playbackState.isActive
                  ? 'bg-[var(--vt-primary-container)] text-[var(--vt-primary)]'
                  : 'text-[var(--vt-text)] hover:bg-[var(--vt-surface-variant)]'
              }`}
            >
              <History className="w-5 h-5" />
            </button>
          )}
          {currentRoute !== 'settings' && (
            <button
              type="button"
              onClick={openSettings}
              aria-label="Settings"
              title="Settings"
              className="p-2 rounded-xl text-[var(--vt-text)] hover:bg-[var(--vt-surface-variant)] transition-colors"
            >
              <SettingsIcon className="w-5 h-5" />
            </button>
          )}
        </div>
      </header>

      {/* Main Layout: Sidebar Rail (md+) + Content */}
      <div className="flex-1 min-h-0 flex overflow-hidden">
        {currentRoute !== 'settings' && (
          <nav
            aria-label="Primary navigation"
            className="hidden md:flex flex-col w-20 shrink-0 border-r border-[var(--vt-border)] bg-[var(--vt-surface)] py-3 items-center gap-2"
          >
            {TOP_TABS.map(({ route, label, Icon }) => {
              const active = currentRoute === route;
              return (
                <button
                  key={route}
                  type="button"
                  onClick={() => navigateTab(route)}
                  className={`relative w-16 py-2 rounded-xl flex flex-col items-center justify-center gap-1 transition-colors ${
                    active
                      ? 'bg-[var(--vt-primary-container)] text-[var(--vt-primary)]'
                      : 'text-[var(--vt-text-muted)] hover:text-[var(--vt-text)] hover:bg-[var(--vt-surface-variant)]'
                  }`}
                >
                  <div className="relative">
                    <Icon className="w-5 h-5" />
                    {route === 'alerts' && unreadAlertCount > 0 && (
                      <span className="absolute -top-1.5 -right-2.5 min-w-[16px] h-4 px-1 rounded-full bg-red-500 text-white text-[10px] font-bold font-mono flex items-center justify-center">
                        {unreadAlertCount > 99 ? '99+' : unreadAlertCount}
                      </span>
                    )}
                  </div>
                  <span className="text-[11px] font-medium whitespace-nowrap">{label}</span>
                </button>
              );
            })}
          </nav>
        )}

        <main className="flex-1 min-w-0 min-h-0 relative overflow-hidden">
          {currentRoute === 'map' && <LiveTrackingMapScreen onOpenConnectDialog={openConnect} />}
          {currentRoute === 'fleet' && (
            <FleetScreen
              onLocateOnMap={(devId) => {
                exitPlaybackMode();
                selectDevice(devId);
                navigateTab('map');
              }}
              onOpenPlayback={(devId) => {
                openPlaybackForDevice(devId);
                navigateTab('map');
              }}
              onOpenConnectDialog={openConnect}
            />
          )}
          {currentRoute === 'reports' && (
            <ReportsScreen onNavigateToMap={() => navigateTab('map')} />
          )}
          {currentRoute === 'geofences' && (
            <GeofencesScreen onNavigateToMap={() => navigateTab('map')} />
          )}
          {currentRoute === 'alerts' && <AlertsScreen />}
          {currentRoute === 'settings' && <SettingsScreen onOpenConnectDialog={openConnect} />}
        </main>
      </div>

      {/* Bottom Navigation Bar (Mobile) */}
      {currentRoute !== 'settings' && (
        <nav
          aria-label="Mobile navigation"
          className="md:hidden h-16 shrink-0 border-t border-[var(--vt-border)] bg-[var(--vt-surface)] px-1 flex items-center justify-around z-20"
        >
          {TOP_TABS.map(({ route, label, Icon }) => {
            const active = currentRoute === route;
            return (
              <button
                key={route}
                type="button"
                onClick={() => navigateTab(route)}
                className={`relative flex-1 py-1.5 rounded-xl flex flex-col items-center justify-center gap-0.5 transition-colors ${
                  active ? 'text-[var(--vt-primary)]' : 'text-[var(--vt-text-muted)]'
                }`}
              >
                <div className="relative">
                  <Icon className="w-5 h-5" />
                  {route === 'alerts' && unreadAlertCount > 0 && (
                    <span className="absolute -top-1.5 -right-2.5 min-w-[16px] h-4 px-1 rounded-full bg-red-500 text-white text-[10px] font-bold font-mono flex items-center justify-center">
                      {unreadAlertCount > 99 ? '99+' : unreadAlertCount}
                    </span>
                  )}
                </div>
                <span className="text-[11px] font-medium whitespace-nowrap">{label}</span>
              </button>
            );
          })}
        </nav>
      )}

      {/* Feedback Snackbar */}
      {feedbackBanner && (
        <div
          role="status"
          className="fixed bottom-20 md:bottom-5 left-1/2 -translate-x-1/2 z-50 px-4 py-2.5 rounded-xl bg-[var(--vt-surface)] border border-[var(--vt-border)] shadow-2xl text-xs font-medium max-w-sm text-center"
        >
          {feedbackBanner}
        </div>
      )}

      {showConnectDialog && (
        <ConnectTraccarDialog
          currentConfig={config}
          isBusy={isAuthBusy}
          errorMessage={authError}
          onConnect={(cfg) => {
            connect(cfg);
          }}
          onDismiss={() => {
            setShowConnectDialog(false);
            clearAuthError();
          }}
        />
      )}

      {showUpdateModal && pendingVersion !== null && pendingUrl && (
        <ModalShell
          open
          onClose={() => setDismissedUpdateVersion(pendingVersion)}
          title={`Update ${updateState.availableVersionName || formatVersionName(pendingVersion)} Available`}
        >
          <div className="space-y-4">
            <p className="text-sm text-[var(--vt-text-muted)]">
              A newer release (
              {updateState.availableVersionName || formatVersionName(pendingVersion)} —{' '}
              {updateState.availableFileName || `ViewTrack_VT${pendingVersion}.apk`}) was found on
              Google Drive. Current version is {formatVersionName(currentReleaseNumber)}.
            </p>
            <div className="flex justify-end gap-2">
              <button
                type="button"
                onClick={() => setDismissedUpdateVersion(pendingVersion)}
                className="px-4 py-2 rounded-lg border border-[var(--vt-border)] text-sm font-medium hover:bg-[var(--vt-surface-variant)]"
              >
                Later
              </button>
              <button
                type="button"
                onClick={() => {
                  setDismissedUpdateVersion(pendingVersion);
                  openExternalUrl(pendingUrl);
                }}
                className="px-4 py-2 rounded-lg bg-[var(--vt-primary)] text-[var(--vt-on-primary)] text-sm font-semibold hover:opacity-90"
              >
                Download
              </button>
            </div>
          </div>
        </ModalShell>
      )}
    </div>
  );
};

export function App() {
  return (
    <ViewTrackProvider>
      <ViewTrackAppShell />
    </ViewTrackProvider>
  );
}

export default App;
