import React from 'react';
import { ChevronDown } from 'lucide-react';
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

export const FilterSelect = ({value, onChange, options,}: {
  value: string;
  onChange: (value: string) => void;
  options: { value: string; label: string }[];
}) => (
  <div className="relative">
    <select
      value={value}
      onChange={(e) => onChange(e.target.value)}
      className="appearance-none bg-white border border-gray-200 rounded-xl pl-4 pr-9 py-2.5 text-sm font-medium text-gray-600 cursor-pointer hover:border-gray-300 focus:outline-none focus:ring-2 focus:ring-[#8873AD]/20"
    >
      {options.map((o) => (
        <option key={o.value} value={o.value}>
          {o.label}
        </option>
      ))}
    </select>
    <ChevronDown size={16} className="pointer-events-none absolute right-3 top-1/2 -translate-y-1/2 text-gray-400" />
  </div>
);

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
  const t = getTone(severityTone[severity]);
  return (
    <div className={`flex items-center gap-4 px-4 py-4 rounded-xl transition-colors ${!isRead ? t.softBg : 'hover:bg-gray-50'}`}>
      <div className={`w-9 h-9 rounded-lg ${t.solidBg} ${t.solidText} flex items-center justify-center flex-shrink-0`}>
        {icon}
      </div>
      <div className="flex-1 min-w-0">
        <div className="flex items-center gap-2">
          <span className={`text-xs font-semibold tracking-wide ${t.softText}`}>{categoryLabel}</span>
          {!isRead && <Dot tone={severityTone[severity]} className="w-1.5 h-1.5" />}
        </div>
        <p className="text-sm text-gray-700 mt-0.5">{title}</p>
      </div>
      <div className="flex flex-col items-end flex-shrink-0 gap-0.5">
        <span className="text-xs text-gray-400">{time}</span>
        {!isRead && <span className={`text-[10px] font-bold ${t.softText}`}>NOWE</span>}
      </div>
    </div>
  );
};