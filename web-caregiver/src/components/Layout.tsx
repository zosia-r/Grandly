import React, { useState, useEffect } from 'react';
import { Home, Bell, Calendar, FileText, Settings, Menu, X } from 'lucide-react';

type View = 'dashboard' | 'alerts' | 'calendar' | 'reports';

export const Layout = ({
  children,
  title = 'Dashboard',
  activeView,
  setActiveView,
}: {
  children: React.ReactNode;
  title?: string;
  activeView: View;
  setActiveView: (view: View) => void;
}) => {
  const [isSidebarOpen, setIsSidebarOpen] = useState(false);
  const [currentTime, setCurrentTime] = useState(new Date());

  useEffect(() => {
    const timer = setInterval(() => setCurrentTime(new Date()), 1000);
    return () => clearInterval(timer);
  }, []);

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
    { key: 'dashboard', icon: <Home size={20} />, label: 'Dashboard' },
    { key: 'alerts', icon: <Bell size={20} />, label: 'Powiadomienia' },
    { key: 'calendar', icon: <Calendar size={20} />, label: 'Kalendarz & Leki' },
    { key: 'reports', icon: <FileText size={20} />, label: 'Raporty Zdrowotne' },
  ] as const;

  return (
    <div className="flex h-screen bg-[#F5F5F9] font-sans text-gray-800 overflow-hidden">
      {isSidebarOpen && (
        <div
          className="fixed inset-0 bg-black/50 z-20 lg:hidden"
          onClick={() => setIsSidebarOpen(false)}
        />
      )}

      <aside
        className={`fixed inset-y-0 left-0 z-30 w-64 bg-[#2A1B4E] text-white flex flex-col transform transition-transform duration-300 ease-in-out lg:static lg:translate-x-0 ${
          isSidebarOpen ? 'translate-x-0' : '-translate-x-full'
        }`}
      >
        <div className="p-6 flex items-center justify-between">
          <div className="flex items-center gap-3 font-bold text-xl">
            <div className="w-8 h-8 bg-purple-600 rounded-lg"></div>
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
          <p className="text-xs text-gray-400 mb-3 uppercase">Podopieczny</p>
          <div className="flex items-center gap-3 bg-[#3D2D63] p-3 rounded-xl">
            <div className="w-10 h-10 rounded-full bg-gray-500 overflow-hidden flex-shrink-0" />
            <div className="min-w-0">
              <p className="font-semibold text-sm truncate">Jan Kowalski</p>
              <p className="text-xs text-green-400 flex items-center gap-1">
                <span className="w-2 h-2 bg-green-400 rounded-full flex-shrink-0"></span> Aktywny
              </p>
            </div>
          </div>
        </div>

        <nav className="flex-1 px-4 py-2 space-y-1 overflow-y-auto">
          {navItems.map((item) => {
            const isActive =
              item.key === 'dashboard'
                ? activeView === 'dashboard'
                : item.key === 'alerts'
                  ? activeView === 'alerts'
                  : item.key === 'calendar'
                    ? activeView === 'calendar'
                    : item.key === 'reports'
                      ? activeView === 'reports'
                      : false;

            return (
              <NavItem
                key={item.key}
                icon={item.icon}
                label={item.label}
                active={isActive}
                onClick={() => {
                  if (item.key === 'dashboard') setActiveView('dashboard');
                  if (item.key === 'alerts') setActiveView('alerts');
                  if (item.key === 'calendar') setActiveView('calendar');
                  if (item.key === 'reports') setActiveView('reports');
                  setIsSidebarOpen(false);
                }}
              />
            );
          })}
        </nav>
      </aside>

      <div className="flex-1 flex flex-col min-w-0">
        <header className="h-16 bg-white flex items-center justify-between px-4 lg:px-8 border-b border-gray-100 flex-shrink-0">
          <div className="flex items-center gap-2 lg:gap-4 truncate">
            <button
              onClick={() => setIsSidebarOpen(true)}
              className="lg:hidden p-2 -ml-2 text-gray-600 hover:text-purple-600"
            >
              <Menu size={24} />
            </button>

            <Calendar size={20} className="text-purple-600 hidden sm:block flex-shrink-0" />
            <span className="font-semibold text-gray-800 text-sm lg:text-base capitalize">
              {dateString}
            </span>
            <span className="text-gray-400 text-sm hidden sm:block">{timeString}</span>
            <div className="h-4 w-px bg-gray-300 mx-1 lg:mx-2 hidden sm:block"></div>
            <span className="text-sm text-gray-400 hidden md:block truncate">
              OpiekaCare &gt; <strong className="text-gray-800">{title}</strong>
            </span>
          </div>

          <div className="flex items-center gap-3 lg:gap-4">
            <button className="relative p-2 text-gray-500 hover:text-purple-600 transition-colors">
              <Bell size={20} />
            </button>
            <div className="flex items-center gap-2 lg:gap-3 pl-3 lg:pl-4 border-l border-gray-200">
              <div className="w-8 h-8 lg:w-10 lg:h-10 rounded-full bg-purple-600 text-white flex items-center justify-center font-bold text-sm lg:text-base flex-shrink-0">
                OP
              </div>
              <div className="hidden sm:block text-sm">
                <p className="font-semibold text-gray-800">Opiekun</p>
                <p className="text-xs text-gray-500">Administrator</p>
              </div>
            </div>
          </div>
        </header>

        <main className="flex-1 overflow-y-auto p-4 lg:p-8 bg-[#F5F5F9]">
          {children}
        </main>
      </div>
    </div>
  );
};

const NavItem = ({
  icon,
  label,
  active,
  onClick,
}: {
  icon: React.ReactNode;
  label: string;
  active?: boolean;
  onClick?: () => void;
}) => (
  <button
    type="button"
    onClick={onClick}
    className={`w-full flex items-center justify-between px-4 py-3 rounded-lg text-sm font-medium transition-colors ${
      active ? 'bg-purple-500 text-white' : 'text-gray-300 hover:bg-[#3D2D63]'
    }`}
  >
    <div className="flex items-center gap-3 truncate">
      {icon} <span className="truncate">{label}</span>
    </div>
  </button>
);