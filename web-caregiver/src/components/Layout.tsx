import React, { useState, useEffect } from 'react';
import { Home, Bell, Calendar, FileText, Menu, X, LogOut, LoaderCircle } from 'lucide-react';
import { NavLink, Outlet, useLocation } from 'react-router-dom';
import logoImage from '../assets/logo_light.svg';
import { ROUTE_LABELS, ROUTES } from '../routes';
import { logout } from '../firebase';
import { unsubscribeFromPush } from '../features/alerts/push-subscription';
import { useAuth } from '../auth/AuthContext';
import type { Caregiver } from '../api/caregivers';
import { SeniorSwitcher } from '../features/login/SeniorSwitcher';
import { useSeniors } from '../features/seniors/seniors-context';
import { NoSeniorsState } from '../features/seniors/NoSeniorsState';
import { useAddSeniorFlow } from '../features/seniors/useAddSeniorFlow';

// Names may be empty when the Google account has no display name, so the email is the fallback
const getDisplayName = (caregiver: Caregiver | null): string => {
  if (!caregiver) return 'Opiekun';
  const fullName = [caregiver.first_name, caregiver.last_name].filter(Boolean).join(' ');
  return fullName || caregiver.email;
};

const getInitials = (caregiver: Caregiver | null): string => {
  if (!caregiver) return 'OP';
  const initials = [caregiver.first_name, caregiver.last_name]
    .filter(Boolean)
    .map((name) => name[0])
    .join('');
  return (initials || caregiver.email[0]).toUpperCase();
};

export const Layout = () => {
  const { caregiver } = useAuth();
  const { seniors, isLoading: seniorsLoading, loadFailed: seniorsLoadFailed } = useSeniors();
  const hasNoSeniors = !seniorsLoading && !seniorsLoadFailed && seniors.length === 0;
  // Owned here so the pairing modal survives NoSeniorsState unmounting after the first senior is added
  const { openAddSenior: openFirstSenior, modals: firstSeniorModals } = useAddSeniorFlow();
  const [isSidebarOpen, setIsSidebarOpen] = useState(false);
  const [isLoggingOut, setIsLoggingOut] = useState(false);
  const [logoutError, setLogoutError] = useState<string | null>(null);
  const [currentTime, setCurrentTime] = useState(new Date());
  const location = useLocation();

  const handleLogout = async () => {
    setIsLoggingOut(true);
    setLogoutError(null);
    try {
      await unsubscribeFromPush();
      await logout();
    } catch {
      setLogoutError('Nie udało się wylogować. Spróbuj ponownie.');
    } finally {
      setIsLoggingOut(false);
    }
  };

  useEffect(() => {
    const timer = setInterval(() => setCurrentTime(new Date()), 1000);
    return () => clearInterval(timer);
  }, []);

  const currentPageTitle = ROUTE_LABELS[location.pathname] ?? 'Dashboard';

  const dateString = currentTime.toLocaleDateString('pl-PL', {
    weekday: 'short',
    day: 'numeric',
    month: 'long',
    year: 'numeric',
  });

  const timeString = currentTime.toLocaleTimeString('pl-PL', {
    hour: '2-digit',
    minute: '2-digit',
    second: '2-digit',
  });

  const navItems = [
    { to: ROUTES.dashboard, icon: <Home size={20} />, label: 'Dashboard' },
    { to: ROUTES.alerts, icon: <Bell size={20} />, label: 'Powiadomienia' },
    { to: ROUTES.calendar, icon: <Calendar size={20} />, label: 'Kalendarz' },
    { to: ROUTES.reports, icon: <FileText size={20} />, label: 'Raporty Zdrowotne' },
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
                alt="Logo"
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
          {/* No overflow-hidden here: it would clip the senior switcher's dropdown */}
          <div className="flex min-w-0 items-center gap-2 lg:gap-4">
            <button
              onClick={() => setIsSidebarOpen(true)}
              className="lg:hidden p-2 -ml-2 text-gray-600 hover:text-[#8873AD]"
            >
              <Menu size={24} />
            </button>

            {/* Below md the date gives way to the switcher */}
            <Calendar size={20} className="text-[#8873AD] hidden md:block flex-shrink-0" />
            <span className="hidden md:block truncate font-semibold text-gray-800 text-sm lg:text-base capitalize">
              {dateString}
            </span>
            {/* tabular-nums: equal-width digits, so the ticking seconds don't shift what follows */}
            <span className="text-gray-400 text-sm tabular-nums flex-shrink-0 hidden md:block">{timeString}</span>

            {/* The sidebar, with its own switcher, is hidden below lg; the divider only when the date is shown */}
            {!hasNoSeniors && (
              <div className="min-w-0 lg:hidden md:ml-5 md:pl-6 md:border-l md:border-gray-200">
                <SeniorSwitcher variant="topbar" />
              </div>
            )}
          </div>

          <div className="flex items-center gap-3 lg:gap-4">
            <div className="flex items-center gap-2 lg:gap-3 pl-3 lg:pl-4 border-l border-gray-200">
              <div className="w-8 h-8 lg:w-10 lg:h-10 rounded-full bg-gradient-to-br from-[#3A1A5C] to-[#8873AD] text-white flex items-center justify-center font-bold text-sm lg:text-base flex-shrink-0">
                {getInitials(caregiver)}
              </div>
              <div className="hidden sm:block text-sm min-w-0 max-w-48">
                <p className="font-semibold text-gray-800 truncate" title={getDisplayName(caregiver)}>
                  {getDisplayName(caregiver)}
                </p>
                <p className="text-xs text-gray-400">Opiekun</p>
              </div>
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
              title="Wyloguj się"
              aria-label="Wyloguj się"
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
