import React, { useEffect, useRef, useState } from 'react';
import { ChevronDown, Check } from 'lucide-react';
import { Link } from 'react-router-dom';

// ============================================================
// BRAND
// ============================================================
export const brand = {
  dark: '#3A1A5C',
  mid: '#6B4D8C',
  accent: '#8873AD',
  soft: '#F2F0F8',
  softBorder: '#E3DEF0',
};

export type Tone = 'red' | 'amber' | 'green' | 'blue' | 'purple' | 'pink' | 'gray' | 'darkPurple' | 'lightPurple';

const toneMap: Record<
  Tone,
  { dot: string; solidBg: string; solidText: string; softBg: string; softText: string; softBorder: string }> = {
  red: { dot: 'bg-rose-500', solidBg: 'bg-rose-500', solidText: 'text-white', softBg: 'bg-rose-50', softText: 'text-rose-600', softBorder: 'border-rose-100' },
  amber: { dot: 'bg-amber-500', solidBg: 'bg-amber-500', solidText: 'text-white', softBg: 'bg-amber-50', softText: 'text-amber-600', softBorder: 'border-amber-100' },
  green: { dot: 'bg-emerald-500', solidBg: 'bg-emerald-500', solidText: 'text-white', softBg: 'bg-emerald-50', softText: 'text-emerald-600', softBorder: 'border-emerald-100' },
  blue: { dot: 'bg-sky-500', solidBg: 'bg-sky-500', solidText: 'text-white', softBg: 'bg-sky-50', softText: 'text-sky-600', softBorder: 'border-sky-100' },
  pink: { dot: 'bg-pink-500', solidBg: 'bg-pink-500', solidText: 'text-white', softBg: 'bg-pink-50', softText: 'text-pink-600', softBorder: 'border-pink-100' },
  purple: { dot: 'bg-[#8873AD]', solidBg: 'bg-[#6B4D8C]', solidText: 'text-white', softBg: 'bg-[#F2F0F8]', softText: 'text-[#8873AD]', softBorder: 'border-[#E3DEF0]' },
  gray: { dot: 'bg-gray-400', solidBg: 'bg-gray-400', solidText: 'text-white', softBg: 'bg-gray-100', softText: 'text-gray-500', softBorder: 'border-gray-200' },
  darkPurple: { dot: 'bg-[#3A1A5C]', solidBg: 'bg-[#3A1A5C]', solidText: 'text-white', softBg: 'bg-[#F2F0F8]', softText: 'text-[#3A1A5C]', softBorder: 'border-[#E3DEF0]' },
  lightPurple: { dot: 'bg-[#8873AD]', solidBg: 'bg-[#8873AD]', solidText: 'text-white', softBg: 'bg-[#F2F0F8]', softText: 'text-[#8873AD]', softBorder: 'border-[#E3DEF0]' },
};

export const getTone = (tone: Tone) => toneMap[tone];

export const toneHex: Record<Tone, string> = {
  red: '#F43F5E',
  amber: '#F59E0B',
  green: '#10B981',
  blue: '#0EA5E9',
  purple: '#6B4D8C',
  pink: '#EC4899',
  gray: '#9CA3AF',
  darkPurple: '#3A1A5C',
  lightPurple: '#8873AD',
};

export type Severity = 'CRITICAL' | 'WARNING' | 'INFO' | 'SUCCESS';

export const severityTone: Record<Severity, Tone> = {
  CRITICAL: 'red',
  WARNING: 'amber',
  INFO: 'blue',
  SUCCESS: 'green',
};

// ============================================================
// BASE LAYOUT
// ============================================================

export const PageContainer = ({ children }: { children: React.ReactNode }) => (
  <div className="max-w-[1600px] mx-auto flex flex-col gap-6">{children}</div>
);

export const Card = ({ children, className = '' }: {
  children: React.ReactNode;
  className?: string;
}) => <div className={`bg-white rounded-2xl p-6 shadow-sm ${className}`}>{children}</div>;

export const SectionHeader = ({ title, subtitle, badge }: { title: string; subtitle?: string; badge?: React.ReactNode }) => (
  <div className="flex items-start justify-between gap-3 mb-4">
    <div className="min-w-0 flex-1">
      <h2 className="text-xs font-bold text-gray-900 tracking-wide uppercase">{title}</h2>
      {subtitle && <p className="text-sm text-gray-600 mt-0.5 truncate">{subtitle}</p>}
    </div>
    {badge && <div className="flex-shrink-0">{badge}</div>}
  </div>
);

// ============================================================
// BADGES AND MARKERS
// ============================================================

export const Pill = ({ tone = 'purple', children }: { tone?: Tone; children: React.ReactNode }) => {
  const t = getTone(tone);
  return (
    <span className={`inline-flex items-center justify-center text-center text-xs font-semibold px-3 py-1 rounded-full ${t.solidBg} ${t.solidText}`}>{children}</span>
  );
};

export const SoftPill = ({ tone = 'green', children }: { tone?: Tone; children: React.ReactNode }) => {
  const t = getTone(tone);
  return (
    <span className={`inline-flex items-center justify-center text-center text-xs font-semibold px-3 py-1 rounded-full ${t.softBg} ${t.softText}`}>{children}</span>
  );
};

export const IconTile = ({ tone = 'purple', children }: { tone?: Tone; children: React.ReactNode }) => {
  const t = getTone(tone);
  return (
    <div className={`w-10 h-10 rounded-xl ${t.softBg} flex items-center justify-center flex-shrink-0`}>
      <span className={t.softText}>{children}</span>
    </div>
  );
};

export const Dot = ({ tone = 'purple', className = '' }: { tone?: Tone; className?: string }) => {
  const t = getTone(tone);
  return <span className={`inline-block rounded-full ${t.dot} ${className}`} />;
};

export const PrimaryButton = ({
  children,
  onClick,
  icon,
  className = '',
}: {
  children: React.ReactNode;
  onClick?: () => void;
  icon?: React.ReactNode;
  className?: string;
}) => (
  <button
    onClick={onClick}
    className={`flex items-center justify-center gap-2 bg-[#6B4D8C] hover:bg-[#5A3F75] transition-colors text-white text-sm font-semibold px-5 py-2.5 rounded-xl ${className}`}
  >
    {icon}
    {children}
  </button>
);

export const Dropdown = ({
  value,
  onChange,
  options,
  className = '',
}: {
  value: string;
  onChange: (value: string) => void;
  options: { value: string; label: string }[];
  className?: string;
}) => {
  const [open, setOpen] = useState(false);
  const ref = useRef<HTMLDivElement>(null);

  useEffect(() => {
    const onDocClick = (e: MouseEvent) => {
      if (ref.current && !ref.current.contains(e.target as Node)) setOpen(false);
    };
    const onKey = (e: KeyboardEvent) => e.key === 'Escape' && setOpen(false);
    document.addEventListener('mousedown', onDocClick);
    document.addEventListener('keydown', onKey);
    return () => {
      document.removeEventListener('mousedown', onDocClick);
      document.removeEventListener('keydown', onKey);
    };
  }, []);

  const selected = options.find((o) => o.value === value);

  return (
    <div ref={ref} className={`relative ${className}`}>
      <button
        type="button"
        onClick={() => setOpen((o) => !o)}
        aria-haspopup="listbox"
        aria-expanded={open}
        className={`flex items-center justify-between gap-3 min-w-[190px] bg-white border rounded-xl pl-4 pr-3 py-2.5 text-sm font-medium transition-colors focus:outline-none focus:ring-2 focus:ring-[#8873AD]/20 ${
          open ? 'border-[#8873AD] text-[#3A1A5C]' : 'border-gray-200 text-gray-600 hover:border-gray-300'
        }`}
      >
        <span className="truncate">{selected?.label}</span>
        <ChevronDown size={16} className={`text-gray-400 transition-transform ${open ? 'rotate-180' : ''}`} />
      </button>

      {open && (
        <ul
          role="listbox"
          className="absolute right-0 z-20 mt-2 w-full min-w-[190px] bg-white border border-[#E3DEF0] rounded-xl shadow-lg p-1.5"
        >
          {options.map((o) => {
            const active = o.value === value;
            return (
              <li key={o.value}>
                <button
                  type="button"
                  role="option"
                  aria-selected={active}
                  onClick={() => {
                    onChange(o.value);
                    setOpen(false);
                  }}
                  className={`w-full flex items-center justify-between gap-2 px-3 py-2 rounded-lg text-sm text-left transition-colors ${
                    active ? 'bg-[#F2F0F8] text-[#3A1A5C] font-semibold' : 'text-gray-600 hover:bg-[#F2F0F8]/60'
                  }`}
                >
                  {o.label}
                  {active && <Check size={14} className="text-[#6B4D8C]" />}
                </button>
              </li>
            );
          })}
        </ul>
      )}
    </div>
  );
};

// ============================================================
// EMPTY STATE
// ============================================================

export const EmptyState = ({ icon, text }: { icon: React.ReactNode; text: string }) => (
  <div className="flex flex-col items-center justify-center py-8 text-center">
    <span className="text-gray-300">{icon}</span>
    <p className="text-sm text-gray-400 mt-2">{text}</p>
  </div>
);

export const ShowAllLink = ({ to, count }: { to: string; count: number }) => (
  <Link to={to} className="block text-center text-sm font-medium text-[#6B4D8C] hover:underline pt-3">
    Zobacz wszystkie ({count})
  </Link>
);

// ============================================================
// ALERT ROW
// ============================================================

export const AlertListRow = ({
  icon,
  severity,
  categoryLabel,
  title,
  time,
  isRead,
}: {
  icon: React.ReactNode;
  severity: Severity;
  categoryLabel: string;
  title: string;
  time: string;
  isRead: boolean;
}) => {
  const isSos = severity === 'CRITICAL';
  const tone: Tone = isRead ? 'gray' : isSos ? 'red' : 'purple';
  const t = getTone(tone);
  const bar = getTone(isSos ? 'red' : 'darkPurple');

  return (
    <div
      className={`relative flex items-center gap-4 pl-6 pr-5 py-4 rounded-xl overflow-hidden transition-colors ${
        isRead ? 'bg-gray-50 border border-gray-100' : 'bg-white shadow-sm border border-transparent'
      }`}
    >
      {!isRead && <span className={`absolute left-0 inset-y-0 w-1 ${bar.solidBg}`} />}

      <IconTile tone={tone}>{icon}</IconTile>

      <div className="flex-1 min-w-0">
        <div className="flex items-center gap-2">
          <span className={`text-xs font-semibold tracking-wide ${isRead ? 'text-gray-400' : t.softText}`}>
            {categoryLabel}
          </span>
        </div>
        <p className={`text-sm mt-0.5 ${isRead ? 'text-gray-400' : 'text-gray-700 font-medium'}`}>{title}</p>
      </div>

      <div className="flex flex-col items-end flex-shrink-0 gap-0.5">
        <span className="text-xs text-gray-400 italic">{time}</span>
        {!isRead && <span className={`text-[10px] font-bold ${t.softText}`}>NOWE</span>}
      </div>
    </div>
  );
};