import React, { useState, useEffect } from 'react';
import { Home, Bell, Calendar, FileText, Menu, X, LogOut, LoaderCircle } from 'lucide-react';
import { NavLink, Outlet, useLocation } from 'react-router-dom';
import logoImage from '../assets/logo.jpg';
import { ROUTE_LABELS, ROUTES } from '../routes';
import { logout } from '../firebase';
import { useAuth } from '../auth/AuthContext';
import type { Caregiver } from '../api/caregivers';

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
  const [isSidebarOpen, setIsSidebarOpen] = useState(false);
  const [isLoggingOut, setIsLoggingOut] = useState(false);
  const [logoutError, setLogoutError] = useState<string | null>(null);
  const [currentTime, setCurrentTime] = useState(new Date());
  const location = useLocation();

  const handleLogout = async () => {
    setIsLoggingOut(true);
    setLogoutError(null);
    try {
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
    { to: ROUTES.calendar, icon: <Calendar size={20} />, label: 'Kalendarz & Leki' },
    { to: ROUTES.reports, icon: <FileText size={20} />, label: 'Raporty Zdrowotne' },
  ] as const;

  return (
    // Tło sidebara = ciemniejszy koniec gradientu z logo (#3A1A5C)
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
        <div className="p-6 flex items-center justify-between">
          <div className="flex items-center gap-3 font-bold text-xl">
            <div className="w-8 h-8 rounded-lg overflow-hidden bg-white flex items-bottom justify-center ring-1 ring-white/10">
              <img
                src={logoImage}
                alt="Logo OpiekaCare"
                className="w-full h-full object-cover"
              />
            </div>
            OpiekaCare
          </div>
          <button
            onClick={() => setIsSidebarOpen(false)}
            className="lg:hidden text-gray-300 hover:text-white"
          >
            <X size={24} />
          </button>
        </div>

        <div className="px-6 py-4">
          <div className="flex items-center gap-3 bg-[#4A2470] p-3 rounded-xl">
            <div className="w-10 h-10 rounded-full bg-gray-500 overflow-hidden flex-shrink-0" />
            <div className="min-w-0">
              <p className="font-semibold text-sm truncate">Jan Kowalski</p>
            </div>
          </div>
        </div>

        <nav className="flex-1 px-4 py-2 space-y-1 overflow-y-auto">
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
          <div className="flex items-center gap-2 lg:gap-4 truncate">
            <button
              onClick={() => setIsSidebarOpen(true)}
              className="lg:hidden p-2 -ml-2 text-gray-600 hover:text-[#8873AD]"
            >
              <Menu size={24} />
            </button>

            <Calendar size={20} className="text-[#8873AD] hidden sm:block flex-shrink-0" />
            <span className="font-semibold text-gray-800 text-sm lg:text-base capitalize">
              {dateString}
            </span>
            <span className="text-gray-400 text-sm hidden sm:block">{timeString}</span>
          </div>

          <div className="flex items-center gap-3 lg:gap-4">
            <button className="relative p-2 text-gray-500 hover:text-[#8873AD] transition-colors">
              <Bell size={20} />
            </button>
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
              className="group flex items-center gap-2 rounded-xl border border-gray-200 bg-white px-2.5 py-2 md:px-3.5 text-sm font-medium text-gray-600 shadow-sm cursor-pointer transition-all duration-200 hover:border-rose-200 hover:bg-rose-50 hover:text-rose-600 hover:shadow-[0_6px_16px_rgba(225,29,72,0.12)] focus-visible:outline-none focus-visible:ring-4 focus-visible:ring-rose-200/60 disabled:cursor-not-allowed disabled:opacity-50"
            >
              {isLoggingOut ? (
                <LoaderCircle size={18} className="animate-spin" />
              ) : (
                <LogOut size={18} className="transition-transform duration-200 group-hover:translate-x-0.5" />
              )}
              <span className="hidden md:inline">Wyloguj</span>
            </button>
          </div>
        </header>

        <main className="flex-1 overflow-y-auto p-4 lg:p-8 bg-[#F5F5F9]">
          <Outlet />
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
