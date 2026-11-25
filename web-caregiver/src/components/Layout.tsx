import React, { useState, useEffect } from 'react';
import { Home, Bell, Calendar, FileText, Menu, X, LogOut, LoaderCircle } from 'lucide-react';
import { NavLink, Outlet, useLocation } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import logoImage from '../assets/logo_light.svg';
import { ROUTE_NAMES, ROUTES } from '../routes';
import { formatDate, formatTime } from '../i18n/format';
import { useIntlLocale } from '../i18n/useIntlLocale';
import { logout } from '../firebase';
import { unsubscribeFromPush } from '../features/alerts/push-subscription';
import { SeniorSwitcher } from '../features/login/SeniorSwitcher';
import { useSeniors } from '../features/seniors/seniors-context';
import { NoSeniorsState } from '../features/seniors/NoSeniorsState';
import { useAddSeniorFlow } from '../features/seniors/useAddSeniorFlow';
import { AccountMenu } from '../features/account/AccountMenu';
import { OnboardingPrompt } from '../features/account/OnboardingModal';

// Ticks every second on its own, so the rest of the layout does not re-render with it
const HeaderClock = () => {
  // Re-renders the clock right away when the language changes
  useIntlLocale();
  const [currentTime, setCurrentTime] = useState(() => new Date());

  useEffect(() => {
    const timer = setInterval(() => setCurrentTime(new Date()), 1000);
    return () => clearInterval(timer);
  }, []);

  const dateString = formatDate(currentTime, {
    weekday: 'short',
    day: 'numeric',
    month: 'long',
    year: 'numeric',
  });

  const timeString = formatTime(currentTime, {
    hour: '2-digit',
    minute: '2-digit',
    second: '2-digit',
  });

  return (
    <>
      <span className="hidden md:block truncate font-semibold text-gray-800 text-sm lg:text-base capitalize">
        {dateString}
      </span>
      <span className="text-gray-400 text-sm tabular-nums flex-shrink-0 hidden md:block">{timeString}</span>
    </>
  );
};

export const Layout = () => {
  const { seniors, isLoading: seniorsLoading, loadFailed: seniorsLoadFailed } = useSeniors();
  const hasNoSeniors = !seniorsLoading && !seniorsLoadFailed && seniors.length === 0;
  const { openAddSenior: openFirstSenior, modals: firstSeniorModals } = useAddSeniorFlow();
  const [isSidebarOpen, setIsSidebarOpen] = useState(false);
  const [isLoggingOut, setIsLoggingOut] = useState(false);
  const [logoutError, setLogoutError] = useState<string | null>(null);
  const location = useLocation();
  const { t } = useTranslation('layout');

  const handleLogout = async () => {
    setIsLoggingOut(true);
    setLogoutError(null);
    try {
      await unsubscribeFromPush();
      await logout();
    } catch {
      setLogoutError(t('logoutError'));
    } finally {
      setIsLoggingOut(false);
    }
  };

  const currentPageTitle = t(`routes.${ROUTE_NAMES[location.pathname] ?? 'dashboard'}`);

  const navItems = [
    { to: ROUTES.dashboard, icon: <Home size={20} />, label: t('nav.dashboard') },
    { to: ROUTES.alerts, icon: <Bell size={20} />, label: t('nav.alerts') },
    { to: ROUTES.calendar, icon: <Calendar size={20} />, label: t('nav.calendar') },
    { to: ROUTES.reports, icon: <FileText size={20} />, label: t('nav.reports') },
  ] as const;

  return (
    <div className="flex h-screen bg-[#F5F5F9] font-sans text-gray-800 overflow-hidden" data-page-title={currentPageTitle}>
      {isSidebarOpen && (
        <div
          className="fixed inset-0 bg-black/50 z-20 lg:hidden"
          onClick={() => setIsSidebarOpen(false)}
        />
      )}

      <aside
        className={`fixed inset-y-0 left-0 z-30 w-64 bg-[#3A1A5C] text-white flex flex-col transform transition-transform duration-300 ease-in-out lg:static lg:translate-x-0 ${
          isSidebarOpen ? 'translate-x-0' : '-translate-x-full'
        }`}
      >
        <div className="pt-5 pb-6 pl-6 pr-4 flex items-center justify-between">
          <div className="flex items-center gap-3 font-bold text-xl">
            <div className="w-9 h-9 rounded-lg overflow-hidden flex items-center justify-center flex-shrink-0">
              <img
                src={logoImage}
                alt={t('logoAlt')}
                className="w-full h-full object-cover"
              />
            </div>
            <span>Grandly</span>
          </div>
          <button
            onClick={() => setIsSidebarOpen(false)}
            className="lg:hidden text-gray-300 hover:text-white"
          >
            <X size={24} />
          </button>
        </div>

        <div className="px-4 py-4">
          <SeniorSwitcher onNavigate={() => setIsSidebarOpen(false)} />
        </div>

        <nav className="flex-1 px-4 pt-4 py-2 space-y-1 overflow-y-auto">
          {navItems.map((item) => (
            <NavItem
              key={item.to}
              icon={item.icon}
              label={item.label}
              to={item.to}
              onClick={() => setIsSidebarOpen(false)}
            />
          ))}
        </nav>
      </aside>

      <div className="flex-1 flex flex-col min-w-0">
        <header className="h-16 bg-white flex items-center justify-between px-4 lg:px-8 border-b border-gray-100 flex-shrink-0">
          <div className="flex min-w-0 items-center gap-2 lg:gap-4">
            <button
              onClick={() => setIsSidebarOpen(true)}
              className="lg:hidden p-2 -ml-2 text-gray-600 hover:text-[#8873AD]"
            >
              <Menu size={24} />
            </button>

            <Calendar size={20} className="text-[#8873AD] hidden md:block flex-shrink-0" />
            <HeaderClock />

            {!hasNoSeniors && (
              <div className="min-w-0 lg:hidden md:ml-5 md:pl-6 md:border-l md:border-gray-200">
                <SeniorSwitcher variant="topbar" />
              </div>
            )}
          </div>

          <div className="flex items-center gap-3 lg:gap-4">
            <div className="pl-3 lg:pl-4 border-l border-gray-200">
              <AccountMenu />
              <OnboardingPrompt />
            </div>
            {logoutError && (
              <span role="alert" className="text-xs text-rose-600 hidden md:block">
                {logoutError}
              </span>
            )}
            <button
              type="button"
              onClick={handleLogout}
              disabled={isLoggingOut}
              title={t('logout')}
              aria-label={t('logout')}
              className="group flex items-center justify-center rounded-lg p-1.5 text-gray-400 cursor-pointer transition-colors duration-200 hover:text-[#6B4D8C] focus-visible:outline-none focus-visible:ring-4 focus-visible:ring-[#8873AD]/20 disabled:cursor-not-allowed disabled:opacity-50"
            >
              {isLoggingOut ? (
                <LoaderCircle size={18} className="animate-spin" />
              ) : (
                <LogOut size={18} className="transition-transform duration-200 group-hover:translate-x-0.5" />
              )}
            </button>
          </div>
        </header>

        <main className="flex-1 overflow-y-auto p-4 lg:p-8 bg-[#F5F5F9]">
          {hasNoSeniors ? <NoSeniorsState onAddSenior={openFirstSenior} /> : <Outlet />}
          {firstSeniorModals}
        </main>
      </div>
    </div>
  );
};

const NavItem = ({
  icon,
  label,
  to,
  onClick,
}: {
  icon: React.ReactNode;
  label: string;
  to: string;
  onClick?: () => void;
}) => (
  <NavLink
    to={to}
    className={({ isActive }) =>
      `w-full flex items-center justify-between px-4 py-3 rounded-lg text-sm font-medium transition-colors ${
        isActive ? 'bg-[#6B4D8C] text-white' : 'text-gray-300 hover:bg-[#4A2470]'
      }`
    }
    onClick={onClick}
  >
    <div className="flex items-center gap-3 truncate">
      {icon} <span className="truncate">{label}</span>
    </div>
  </NavLink>
);
