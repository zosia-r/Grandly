import React, { useCallback, useEffect, useId, useMemo, useRef, useState } from 'react';
import { createPortal } from 'react-dom';
import { ChevronDown, Check, Clock, X } from 'lucide-react';
import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { useDismiss } from '../hooks/useDismiss';
import { getTone, type Tone } from './tone';
import { firstAllowedTime, HOURS, isTimeAllowed, minuteOptions, normalizeTime, timeOptions } from '../validation/time';

// ============================================================
// BASE LAYOUT
// ============================================================

export const PageContainer = ({ children }: { children: React.ReactNode }) => (
  <div className="max-w-[1600px] mx-auto flex flex-col gap-6">{children}</div>
);

export const PageHeader = ({
  title,
  subtitle,
  children,
}: {
  title: React.ReactNode;
  subtitle?: React.ReactNode;
  children?: React.ReactNode;
}) => (
  <div className="flex flex-wrap items-center justify-between gap-4">
    <div>
      <h1 className="text-2xl font-bold text-gray-800">{title}</h1>
      {subtitle && <p className="text-gray-500 mt-1">{subtitle}</p>}
    </div>
    {children && <div className="ml-auto flex flex-wrap items-center justify-end gap-3">{children}</div>}
  </div>
);

export const Card = ({ children, className = '' }: {
  children: React.ReactNode;
  className?: string;
}) => <div className={`bg-white rounded-2xl p-6 shadow-sm ${className}`}>{children}</div>;

export const SectionHeader = ({
  title,
  subtitle,
  badge,
  subtitleBelow = false,
}: {
  title: string;
  subtitle?: string;
  badge?: React.ReactNode;
  subtitleBelow?: boolean;
}) => {
  const subtitleText = subtitle && (
    <p className={`text-sm text-gray-600 mt-0.5 ${subtitleBelow ? '' : 'truncate'}`}>{subtitle}</p>
  );
  return (
    <div className="mb-4">
      <div className="flex items-start justify-between gap-3">
        <div className="min-w-0 flex-1">
          <h2 className="text-xs font-bold text-gray-900 tracking-wide uppercase">{title}</h2>
          {!subtitleBelow && subtitleText}
        </div>
        {badge && <div className="flex-shrink-0">{badge}</div>}
      </div>
      {subtitleBelow && subtitleText}
    </div>
  );
};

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

export const IconTile = ({ tone = 'purple', solid = false, children }: { tone?: Tone; solid?: boolean; children: React.ReactNode }) => {
  const t = getTone(tone);
  return (
    <div className={`w-10 h-10 rounded-xl ${solid ? t.solidBg : t.softBg} flex items-center justify-center flex-shrink-0`}>
      <span className={solid ? t.solidText : t.softText}>{children}</span>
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
  type = 'button',
  disabled = false,
}: {
  children: React.ReactNode;
  onClick?: () => void;
  icon?: React.ReactNode;
  className?: string;
  type?: 'button' | 'submit';
  disabled?: boolean;
}) => (
  <button
    type={type}
    onClick={onClick}
    disabled={disabled}
    className={`flex items-center justify-center gap-2 bg-[#6B4D8C] hover:bg-[#5A3F75] disabled:opacity-50 disabled:cursor-not-allowed transition-colors text-white text-sm font-semibold px-5 py-2.5 rounded-xl ${className}`}
  >
    {icon}
    {children}
  </button>
);

const secondaryVariantClass = {
  purple: 'border-[#6B4D8C] text-[#6B4D8C] hover:bg-[#F2F0F8]',
  gray: 'border-gray-300 text-gray-600 hover:bg-gray-50',
};

export const SecondaryButton = ({
  children,
  onClick,
  className = '',
  variant = 'purple',
}: {
  children: React.ReactNode;
  onClick?: () => void;
  className?: string;
  variant?: keyof typeof secondaryVariantClass;
}) => (
  <button
    type="button"
    onClick={onClick}
    className={`flex items-center justify-center gap-2 bg-white border ${secondaryVariantClass[variant]} transition-colors text-sm font-semibold px-5 py-2.5 rounded-xl ${className}`}
  >
    {children}
  </button>
);

export const DangerButton = ({
  children,
  onClick,
  icon,
  className = '',
  type = 'button',
  disabled = false,
}: {
  children: React.ReactNode;
  onClick?: () => void;
  icon?: React.ReactNode;
  className?: string;
  type?: 'button' | 'submit';
  disabled?: boolean;
}) => (
  <button
    type={type}
    onClick={onClick}
    disabled={disabled}
    className={`flex items-center justify-center gap-2 bg-rose-600 hover:bg-rose-700 disabled:opacity-50 disabled:cursor-not-allowed transition-colors text-white text-sm font-semibold px-5 py-2.5 rounded-xl ${className}`}
  >
    {icon}
    {children}
  </button>
);

export const DangerZone = ({ subtitle, children }: { subtitle?: string; children: React.ReactNode }) => {
  const { t } = useTranslation();
  return (
    <Card className="border border-rose-200">
      <div className="mb-4">
        <h2 className="text-xs font-bold text-rose-600 tracking-wide uppercase">{t('dangerZone')}</h2>
        {subtitle && <p className="text-sm text-gray-600 mt-0.5">{subtitle}</p>}
      </div>
      {children}
    </Card>
  );
};

// ============================================================
// FORM CONTROLS
// ============================================================

export type Option<T extends string> = { value: T; label: string };
export type IconOption<T extends string> = Option<T> & { icon: React.ReactNode };

export const inputClass =
  'w-full bg-white border border-gray-200 rounded-xl px-4 py-2.5 text-sm text-gray-700 placeholder:text-gray-400 transition-colors hover:border-gray-300 focus:outline-none focus:border-[#8873AD] focus:ring-2 focus:ring-[#8873AD]/20';

// Red also while the field has focus, so the error stays visible after the form moves to it
export const invalidClass =
  '!border-rose-500 ring-2 ring-rose-500/20 bg-rose-50/60 focus:!border-rose-500 focus:!ring-rose-500/25 focus:bg-white';

export const errorTextClass = 'text-xs font-medium text-rose-600';

const LIST_MAX_HEIGHT = 240;

export const TextInput = ({ invalid, className = '', ...props }: React.InputHTMLAttributes<HTMLInputElement> & { invalid?: boolean }) => (
  <input {...props} aria-invalid={invalid} className={`${inputClass} ${invalid ? invalidClass : ''} ${className}`} />
);

export const TextArea = ({ invalid, className = '', ...props }: React.TextareaHTMLAttributes<HTMLTextAreaElement> & { invalid?: boolean }) => (
  <textarea {...props} aria-invalid={invalid} className={`${inputClass} resize-none ${invalid ? invalidClass : ''} ${className}`} />
);

export const FormField = ({
  label,
  icon,
  error,
  className = '',
  children,
}: {
  label: string;
  icon?: React.ReactNode;
  error?: string;
  className?: string;
  children: React.ReactNode;
}) => (
  <div className={`flex items-start gap-3 ${className}`}>
    <div className="w-10 flex-shrink-0 mt-[26px]">{icon && <IconTile tone="purple">{icon}</IconTile>}</div>
    <div className="flex-1 min-w-0 flex flex-col gap-1.5">
      <span className="text-sm font-semibold text-gray-700">{label}</span>
      {children}
      {error && <span className={errorTextClass}>{error}</span>}
    </div>
  </div>
);

// Where to show a list under (or above, when there is no room) the given element
const listPosition = (el: HTMLElement): React.CSSProperties => {
  const rect = el.getBoundingClientRect();
  const fitsBelow = window.innerHeight - rect.bottom >= LIST_MAX_HEIGHT + 16;
  return {
    right: window.innerWidth - rect.right,
    width: rect.width,
    ...(fitsBelow ? { top: rect.bottom + 8 } : { bottom: window.innerHeight - rect.top + 8 }),
  };
};

// Closes an open list when the page scrolls or resizes, ignoring scrolls inside the list itself
const useCloseOnScroll = (open: boolean, listRef: React.RefObject<HTMLElement | null>, close: () => void) => {
  useEffect(() => {
    if (!open) return;
    const onScroll = (e: Event) => !listRef.current?.contains(e.target as Node) && close();
    window.addEventListener('scroll', onScroll, true);
    window.addEventListener('resize', close);
    return () => {
      window.removeEventListener('scroll', onScroll, true);
      window.removeEventListener('resize', close);
    };
  }, [open, listRef, close]);
};

// Time field. A click opens a picker with two columns, hours and minutes (every `stepMinutes`);
// typing a time (9, 930, 9:30) works too. With minTime the earlier times are crossed out and cannot be
// picked, e.g. the hours that have already passed today. value in 'HH:MM' format, '' when empty
export const TimeInput = ({
  value,
  onChange,
  invalid = false,
  disabled = false,
  stepMinutes = 15,
  minTime,
  onOpen,
  placeholder,
  ...aria
}: {
  value: string;
  onChange: (value: string) => void;
  invalid?: boolean;
  disabled?: boolean;
  stepMinutes?: number;
  // Earliest time that can be picked, 'HH:MM' (inclusive)
  minTime?: string;
  // Called when the picker opens, e.g. to refresh "now" behind minTime
  onOpen?: () => void;
  placeholder?: string;
  'aria-label'?: string;
  'aria-labelledby'?: string;
}) => {
  const { t } = useTranslation();
  const pickerId = useId();
  const [open, setOpen] = useState(false);
  const [editing, setEditing] = useState(false);
  const [text, setText] = useState('');
  const [typoError, setTypoError] = useState(false);
  const [position, setPosition] = useState<React.CSSProperties>({});
  const ref = useRef<HTMLDivElement>(null);
  const inputRef = useRef<HTMLInputElement>(null);
  const listRef = useRef<HTMLDivElement>(null);
  const hoursRef = useRef<HTMLDivElement>(null);
  const minutesRef = useRef<HTMLDivElement>(null);

  const minutes = useMemo(() => minuteOptions(stepMinutes), [stepMinutes]);
  const [hour, minute] = value ? value.split(':') : ['', ''];
  const isHourAllowed = (h: string) => isTimeAllowed(`${h}:59`, minTime);
  const isMinuteAllowed = (h: string, m: string) => isTimeAllowed(`${h}:${m}`, minTime);

  const close = useCallback(() => setOpen(false), []);
  useDismiss([ref, listRef], open, close);
  useCloseOnScroll(open, listRef, close);

  // Each column scrolls to the chosen value, or to the first one that can be picked
  useEffect(() => {
    if (!open) return;
    const firstAllowed = firstAllowedTime(stepMinutes, minTime);
    const [targetHour, targetMinute] = (value || firstAllowed || '00:00').split(':');
    for (const [column, target] of [
      [hoursRef.current, targetHour],
      [minutesRef.current, targetMinute],
    ] as const) {
      const item = column?.querySelector<HTMLElement>(`[data-value="${target}"]`);
      if (column && item) column.scrollTop = item.offsetTop - column.clientHeight / 2 + item.offsetHeight / 2;
    }
  }, [open, value, minTime, stepMinutes]);

  const openPicker = () => {
    if (ref.current) setPosition(listPosition(ref.current));
    onOpen?.();
    setOpen(true);
  };

  const commitText = () => {
    if (!editing) return;
    setEditing(false);
    if (!text.trim()) return;
    const normalized = normalizeTime(text);
    if (normalized) {
      setTypoError(false);
      onChange(normalized);
    } else {
      setTypoError(true);
    }
  };

  const chooseHour = (h: string) => {
    setEditing(false);
    setTypoError(false);
    // Keeps the minutes when they can stay, otherwise the first ones that can be picked in that hour
    const keep = minute && isMinuteAllowed(h, minute) ? minute : minutes.find((m) => isMinuteAllowed(h, m));
    if (keep) onChange(`${h}:${keep}`);
  };

  const chooseMinute = (m: string) => {
    const h = hour && isMinuteAllowed(hour, m) ? hour : HOURS.find((candidate) => isMinuteAllowed(candidate, m));
    if (!h) return;
    setEditing(false);
    setTypoError(false);
    onChange(`${h}:${m}`);
    close();
  };

  // Arrows move the time by one step, skipping the times that cannot be picked
  const step = (direction: 1 | -1) => {
    const options = timeOptions(stepMinutes).filter((o) => isTimeAllowed(o, minTime));
    if (options.length === 0) return;
    let index: number;
    if (!value) {
      index = 0;
    } else {
      // The first option after the current time; a time off the grid moves to its neighbour
      const after = options.findIndex((o) => o > value);
      const atOrBefore = (after < 0 ? options.length : after) - 1;
      index = direction === 1 ? (after < 0 ? options.length - 1 : after) : options[atOrBefore] === value ? atOrBefore - 1 : atOrBefore;
    }
    onChange(options[Math.min(options.length - 1, Math.max(0, index))]);
  };

  const handleClick = () => {
    if (disabled) return;
    if (!open) {
      openPicker();
    } else if (!editing) {
      // Second click: switch to typing
      setEditing(true);
      setText(value);
      requestAnimationFrame(() => inputRef.current?.select());
    }
  };

  const handleKeyDown = (e: React.KeyboardEvent<HTMLInputElement>) => {
    if (e.key === 'ArrowDown' || e.key === 'ArrowUp') {
      e.preventDefault();
      if (!open) {
        openPicker();
        return;
      }
      setEditing(false);
      step(e.key === 'ArrowDown' ? 1 : -1);
    } else if (e.key === 'Enter') {
      e.preventDefault();
      if (editing) commitText();
      if (open) close();
      else openPicker();
    } else if (e.key === 'Escape') {
      if (open) {
        e.stopPropagation();
        setEditing(false);
        close();
      }
    } else if (e.key.length === 1 && !editing && !e.ctrlKey && !e.metaKey) {
      // Typing straight away also switches to typing
      setEditing(true);
      setText('');
      if (!open) openPicker();
    }
  };

  // A time before minTime (typed, or left from another date) is marked at once
  const tooEarly = Boolean(value) && !isTimeAllowed(value, minTime);
  const showInvalid = invalid || typoError || tooEarly;

  const cellClass = (active: boolean, allowed: boolean) =>
    `w-full rounded-lg px-2 py-1.5 text-sm tabular-nums text-center transition-colors ${
      active
        ? 'bg-[#6B4D8C] text-white font-semibold'
        : allowed
          ? 'text-gray-700 hover:bg-[#F2F0F8] cursor-pointer'
          : 'text-gray-300 line-through decoration-gray-300 cursor-not-allowed'
    }`;

  return (
    <div ref={ref} className="relative">
      <input
        ref={inputRef}
        type="text"
        inputMode="numeric"
        role="combobox"
        aria-haspopup="dialog"
        aria-expanded={open}
        aria-controls={pickerId}
        aria-invalid={showInvalid || undefined}
        aria-label={aria['aria-label']}
        aria-labelledby={aria['aria-labelledby']}
        readOnly={!editing}
        disabled={disabled}
        maxLength={5}
        placeholder={placeholder ?? t('timePlaceholder')}
        value={editing ? text : value}
        onClick={handleClick}
        onChange={(e) => setText(e.target.value)}
        onKeyDown={handleKeyDown}
        onBlur={() => {
          commitText();
          close();
        }}
        className={`${inputClass} pr-10 tabular-nums disabled:bg-gray-50 disabled:cursor-not-allowed disabled:opacity-60 ${
          editing ? 'cursor-text' : 'cursor-pointer'
        } ${showInvalid ? invalidClass : open ? '!border-[#8873AD]' : ''}`}
      />
      <Clock
        size={16}
        aria-hidden
        className="pointer-events-none absolute right-3 top-1/2 -translate-y-1/2 text-gray-400"
      />

      {open && createPortal(
        <div
          ref={listRef}
          id={pickerId}
          role="dialog"
          aria-label={aria['aria-label'] ?? t('timePlaceholder')}
          style={{ ...position, width: 'auto', minWidth: 200 }}
          // Keeps focus in the input, so clicking the picker does not end typing early
          onMouseDown={(e) => e.preventDefault()}
          className="fixed z-[60] overflow-hidden bg-white border border-[#E3DEF0] rounded-xl shadow-lg"
        >
          <div className="grid grid-cols-2 border-b border-[#EFEBF6] text-[11px] font-semibold uppercase tracking-wide text-gray-400">
            <span className="px-3 py-2 text-center">{t('timePicker.hours')}</span>
            <span className="px-3 py-2 text-center">{t('timePicker.minutes')}</span>
          </div>
          <div className="grid grid-cols-2 divide-x divide-[#EFEBF6]">
            <div ref={hoursRef} className="relative max-h-56 overflow-y-auto p-1.5 flex flex-col gap-0.5">
              {HOURS.map((h) => {
                const allowed = isHourAllowed(h);
                return (
                  <button
                    key={h}
                    type="button"
                    data-value={h}
                    tabIndex={-1}
                    disabled={!allowed}
                    aria-pressed={h === hour}
                    onClick={() => chooseHour(h)}
                    className={cellClass(h === hour, allowed)}
                  >
                    {h}
                  </button>
                );
              })}
            </div>
            <div ref={minutesRef} className="relative max-h-56 overflow-y-auto p-1.5 flex flex-col gap-0.5">
              {minutes.map((m) => {
                // Without a chosen hour a minute can be picked if any hour allows it
                const allowed = hour ? isMinuteAllowed(hour, m) : HOURS.some((h) => isMinuteAllowed(h, m));
                return (
                  <button
                    key={m}
                    type="button"
                    data-value={m}
                    tabIndex={-1}
                    disabled={!allowed}
                    aria-pressed={m === minute}
                    onClick={() => chooseMinute(m)}
                    className={cellClass(m === minute, allowed)}
                  >
                    {m}
                  </button>
                );
              })}
            </div>
          </div>
          <p className="border-t border-[#EFEBF6] px-3 py-2 text-[11px] text-gray-400">
            {t('timeTypeHint')}
          </p>
        </div>,
        document.body
      )}
    </div>
  );
};

export const SegmentedControl = <T extends string>({
  value,
  onChange,
  options,
}: {
  value: T;
  onChange: (value: T) => void;
  options: Option<T>[];
}) => (
  <div role="tablist" className="flex bg-[#F2F0F8] rounded-xl p-1">
    {options.map((o) => {
      const active = o.value === value;
      return (
        <button
          key={o.value}
          type="button"
          role="tab"
          aria-selected={active}
          onClick={() => onChange(o.value)}
          className={`flex-1 px-4 py-2 rounded-lg text-sm font-semibold transition-colors ${
            active ? 'bg-[#6B4D8C] text-white' : 'text-gray-600 hover:text-[#3A1A5C]'
          }`}
        >
          {o.label}
        </button>
      );
    })}
  </div>
);

// size 'sm': one row with the icon on the left and the label centered, for short options in narrow forms
export const OptionCardGroup = <T extends string>({
  value,
  onChange,
  options,
  size = 'md',
  className = '',
  invalid = false,
}: {
  value: T | null; // null = nothing selected yet
  onChange: (value: T) => void;
  options: IconOption<T>[];
  size?: 'sm' | 'md';
  className?: string;
  invalid?: boolean;
}) => (
  <div role="radiogroup" aria-invalid={invalid || undefined} className={`grid gap-3 ${className}`}>
    {options.map((o) => {
      const active = o.value === value;
      return (
        <button
          key={o.value}
          type="button"
          role="radio"
          aria-checked={active}
          // On the options too: the form focuses the first invalid element after a rejected submit
          aria-invalid={invalid || undefined}
          onClick={() => onChange(o.value)}
          className={`relative flex items-center justify-center gap-2 rounded-xl border text-sm ${
            size === 'sm' ? 'h-12 px-8' : 'flex-col h-28 px-3 py-4'
          } font-semibold cursor-pointer transition-colors focus-visible:outline-none focus-visible:ring-4 focus-visible:ring-[#8873AD]/20 ${
            active
              ? 'border-[#6B4D8C] bg-[#F2F0F8] text-[#3A1A5C]'
              : invalid
                ? 'border-rose-500 bg-rose-50/60 text-gray-600 ring-2 ring-rose-500/20'
                : 'border-gray-200 bg-white text-gray-600 hover:border-gray-300'
          }`}
        >
          <span
            className={`absolute right-2.5 ${size === 'sm' ? 'top-1/2 -translate-y-1/2' : 'top-2.5'} w-3.5 h-3.5 rounded-full border flex items-center justify-center ${
              active ? 'border-[#6B4D8C]' : 'border-gray-300'
            }`}
          >
            {active && <span className="w-2 h-2 rounded-full bg-[#6B4D8C]" />}
          </span>
          <span
            className={`${size === 'sm' ? 'absolute left-3.5 top-1/2 -translate-y-1/2' : ''} ${
              active ? 'text-[#6B4D8C]' : 'text-gray-400'
            }`}
          >
            {o.icon}
          </span>
          {o.label}
        </button>
      );
    })}
  </div>
);

export const SwitchTrack = ({ checked, className = '' }: { checked: boolean; className?: string }) => (
  <span
    aria-hidden
    className={`relative inline-block h-6 w-11 flex-shrink-0 rounded-full transition-colors duration-200 ${
      checked ? 'bg-[#6B4D8C]' : 'bg-[#DDD6EA]'
    } ${className}`}
  >
    <span
      className={`absolute left-0.5 top-0.5 h-5 w-5 rounded-full bg-white shadow-[0_1px_3px_rgba(26,11,46,0.25)] transition-transform duration-200 ${
        checked ? 'translate-x-5' : 'translate-x-0'
      }`}
    />
  </span>
);

export const Switch = ({
  checked,
  onChange,
  labelledBy,
  className = '',
  disabled = false,
}: {
  checked: boolean;
  onChange: (checked: boolean) => void;
  labelledBy?: string;
  className?: string;
  disabled?: boolean;
}) => (
  <button
    type="button"
    role="switch"
    aria-checked={checked}
    aria-labelledby={labelledBy}
    disabled={disabled}
    onClick={() => onChange(!checked)}
    className={`flex-shrink-0 rounded-full cursor-pointer disabled:cursor-not-allowed disabled:opacity-60 focus-visible:outline-none focus-visible:ring-4 focus-visible:ring-[#8873AD]/25 ${className}`}
  >
    <SwitchTrack checked={checked} />
  </button>
);

export const Collapse = ({ open, children }: { open: boolean; children: React.ReactNode }) => (
  <div
    inert={!open}
    className={`grid transition-[grid-template-rows,opacity] duration-200 ease-out ${
      open ? 'grid-rows-[1fr] opacity-100' : 'grid-rows-[0fr] opacity-0'
    }`}
  >
    <div className={`min-h-0 ${open ? '' : 'overflow-hidden'}`}>{children}</div>
  </div>
);

export const Dropdown = <T extends string>({
  value,
  onChange,
  options,
  className = '',
  minWidth = 'min-w-[190px]',
  placeholder,
  invalid = false,
  disabled = false,
}: {
  value: T;
  onChange: (value: T) => void;
  options: Option<T>[];
  className?: string;
  minWidth?: string;
  placeholder?: string;
  invalid?: boolean;
  disabled?: boolean;
}) => {
  const [open, setOpen] = useState(false);
  const [position, setPosition] = useState<React.CSSProperties>({});
  const ref = useRef<HTMLDivElement>(null);
  const listRef = useRef<HTMLDivElement>(null);
  const close = useCallback(() => setOpen(false), []);

  useDismiss([ref, listRef], open, setOpen);
  useCloseOnScroll(open, listRef, close);

  const toggle = () => {
    if (!open && ref.current) setPosition(listPosition(ref.current));
    setOpen((o) => !o);
  };

  const selected = options.find((o) => o.value === value);

  return (
    <div ref={ref} className={`relative ${className}`}>
      <button
        type="button"
        onClick={toggle}
        disabled={disabled}
        aria-haspopup="listbox"
        aria-expanded={open}
        aria-invalid={invalid || undefined}
        className={`flex w-full items-center justify-between gap-3 ${minWidth} bg-white disabled:bg-gray-50 disabled:cursor-not-allowed disabled:opacity-60 border rounded-xl pl-4 pr-3 py-2.5 text-sm font-medium transition-colors focus:outline-none focus:ring-2 focus:ring-[#8873AD]/20 ${
          open ? 'border-[#8873AD] text-[#3A1A5C]' : 'border-gray-200 text-gray-600 hover:border-gray-300'
        } ${invalid ? invalidClass : ''}`}
      >
        <span className={`truncate ${selected ? '' : 'text-gray-400 font-normal'}`}>{selected?.label ?? placeholder}</span>
        <ChevronDown size={16} className={`text-gray-400 transition-transform ${open ? 'rotate-180' : ''}`} />
      </button>

      {open && createPortal(
        <div
          ref={listRef}
          style={position}
          className={`fixed z-[60] ${minWidth} overflow-hidden bg-white border border-[#E3DEF0] rounded-xl shadow-lg`}
        >
        <ul role="listbox" className="max-h-60 overflow-y-auto p-1.5">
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
        </div>,
        document.body
      )}
    </div>
  );
};

// ============================================================
// MODAL
// ============================================================

const modalKeyframes = `
@keyframes modal-backdrop { from { opacity: 0; } to { opacity: 1; } }
@keyframes modal-panel {
  from { opacity: 0; transform: translateY(12px) scale(0.98); }
  to { opacity: 1; transform: translateY(0) scale(1); }
}
`;

export const Modal = ({
  onClose,
  children,
  maxWidth = 'max-w-md',
  contentClassName = 'p-6 pr-14',
  closeOnBackdrop = true,
  labelledBy,
}: {
  onClose: () => void;
  children: React.ReactNode;
  maxWidth?: string;
  contentClassName?: string;
  closeOnBackdrop?: boolean;
  labelledBy?: string;
}) => {
  const { t } = useTranslation();
  const panelRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    // With stacked modals only the top one (portaled last) closes
    const onKey = (e: KeyboardEvent) => {
      if (e.key !== 'Escape') return;
      const dialogs = document.querySelectorAll('[role="dialog"]');
      if (dialogs[dialogs.length - 1] === panelRef.current) onClose();
    };
    document.addEventListener('keydown', onKey);
    return () => document.removeEventListener('keydown', onKey);
  }, [onClose]);

  return createPortal(
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-[#1A0B2E]/45 p-4 backdrop-blur-[3px] animate-[modal-backdrop_180ms_ease-out] motion-reduce:animate-none"
      onMouseDown={(e) => closeOnBackdrop && e.target === e.currentTarget && onClose()}
    >
      <style>{modalKeyframes}</style>
      <div
        ref={panelRef}
        role="dialog"
        aria-modal="true"
        aria-labelledby={labelledBy}
        className={`relative flex w-full ${maxWidth} max-h-full flex-col overflow-hidden rounded-3xl border border-[#E3DEF0] bg-white shadow-[0_32px_80px_rgba(26,11,46,0.28)] animate-[modal-panel_220ms_cubic-bezier(0.16,1,0.3,1)] motion-reduce:animate-none`}
      >
        <button
          type="button"
          onClick={onClose}
          aria-label={t('close')}
          className="absolute right-4 top-4 z-10 flex h-8 w-8 items-center justify-center rounded-full text-slate-400 cursor-pointer transition-colors hover:bg-[#F3EFFA] hover:text-[#3A1A5C] focus-visible:outline-none focus-visible:ring-4 focus-visible:ring-[#8873AD]/20"
        >
          <X size={18} />
        </button>
        <div className={`overflow-y-auto ${contentClassName}`}>{children}</div>
      </div>
    </div>,
    document.body
  );
};

// ============================================================
// EMPTY, LOADING AND ERROR STATES
// ============================================================

export const LoadingState = ({ text }: { text: string }) => (
  <p className="text-sm text-gray-400 py-6 text-center">{text}</p>
);

export const ErrorBanner = ({ message, onRetry }: { message: string; onRetry: () => void }) => {
  const { t } = useTranslation();
  return (
    <div className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-sm text-rose-700">
      <span>{message}</span>
      <button type="button" onClick={onRetry} className="font-semibold underline underline-offset-2">
        {t('retry')}
      </button>
    </div>
  );
};

export const EmptyState = ({ icon, text }: { icon: React.ReactNode; text: string }) => (
  <div className="flex flex-col items-center justify-center py-8 text-center">
    <span className="text-gray-300">{icon}</span>
    <p className="text-sm text-gray-400 mt-2">{text}</p>
  </div>
);

export const ShowAllLink = ({ to, count }: { to: string; count: number }) => {
  const { t } = useTranslation();
  return (
    <Link to={to} className="block text-center text-sm font-medium text-[#6B4D8C] hover:underline pt-3">
      {t('showAll', { count })}
    </Link>
  );
};
