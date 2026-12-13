import React, { useId, useRef, useState } from 'react';
import { Info } from 'lucide-react';
import { Card, IconTile } from '../../components/ui';
import { type Tone, getTone } from '../../components/tone';
import type { NormStatus } from './useNormStatus';
import { useDismiss } from '../../hooks/useDismiss';

// ============================================================
// KARTA METRYKI
// ============================================================

export const MetricCard = ({
  icon,
  value,
  unit,
  label,
  description,
  statusLabel,
  statusTone = 'green',
  footer,
}: {
  icon?: React.ReactNode;
  value: React.ReactNode;
  unit?: string;
  label: string;
  description?: string;
  statusLabel?: string;
  statusTone?: Tone;
  footer?: React.ReactNode;
}) => {
  const st = getTone(statusTone);
  return (
    <Card className="flex flex-col gap-3">
      {(icon || statusLabel) && (
        <div className="flex items-start justify-between">
          {icon && <IconTile>{icon}</IconTile>}
          {statusLabel && <span className={`text-xs font-bold ${st.softText}`}>{statusLabel}</span>}
        </div>
      )}
      <div>
        <p className="text-2xl font-bold text-gray-800">
          {value}
          {unit && <span className="text-base font-semibold text-gray-400 ml-1">{unit}</span>}
        </p>
        <p className="flex items-center gap-1 text-sm text-gray-500 mt-0.5">
          {label}
          {description && <InfoHint text={description} />}
        </p>
      </div>
      {footer && <p className="text-xs">{footer}</p>}
    </Card>
  );
};

// The "i" next to an indicator. Hover shows the text on a computer; on a phone, where there is no
// hover and a tap does not focus a button, a tap opens it and a tap elsewhere closes it
export const InfoHint = ({ text }: { text: string }) => {
  const [open, setOpen] = useState(false);
  const ref = useRef<HTMLSpanElement>(null);
  const tooltipId = useId();
  useDismiss(ref, open, setOpen);

  return (
    <span ref={ref} className="relative inline-flex group">
      <button
        type="button"
        aria-label={text}
        aria-expanded={open}
        aria-describedby={open ? tooltipId : undefined}
        onClick={() => setOpen((o) => !o)}
        // A larger tap target than the 14 px icon, without moving the layout
        className="-m-1.5 inline-flex p-1.5 text-gray-400 hover:text-gray-600 focus-visible:text-gray-600 focus:outline-none rounded-full cursor-pointer"
      >
        <Info size={14} />
      </button>
      <span
        id={tooltipId}
        role="tooltip"
        className={`pointer-events-none absolute bottom-full right-0 sm:right-auto sm:left-1/2 sm:-translate-x-1/2 mb-2 w-56 rounded-lg bg-gray-800 px-3 py-2 text-xs font-normal leading-snug text-white shadow-lg transition-opacity group-hover:opacity-100 group-hover:visible group-focus-within:opacity-100 group-focus-within:visible z-20 ${
          open ? 'opacity-100 visible' : 'opacity-0 invisible'
        }`}
      >
        {text}
      </span>
    </span>
  );
};

// ============================================================
// BANER / CALLOUT — komunikat ML
// ============================================================

export const InlineAlert = ({
  tone = 'red',
  icon,
  title,
  children,
}: {
  tone?: Tone;
  icon?: React.ReactNode;
  title?: string;
  children: React.ReactNode;
}) => {
  const t = getTone(tone);
  return (
    <div className={`flex items-start gap-3 p-4 rounded-xl ${t.softBg}`}>
      {icon && <span className={`mt-0.5 flex-shrink-0 ${t.softText}`}>{icon}</span>}
      <p className="text-sm text-gray-700 leading-relaxed">
        {title && <span className={`font-semibold ${t.softText}`}>{title} </span>}
        {children}
      </p>
    </div>
  );
};

// ============================================================
// SUMMARY ROW — label on the left, value on the right
// ============================================================

export const SummaryRow = ({ label, tone, children }: { label: string; tone?: Tone; children: React.ReactNode }) => (
  <div className="flex items-center justify-between text-sm">
    <span className="text-gray-500">{label}</span>
    <span className={`font-semibold ${tone ? getTone(tone).softText : 'text-gray-700'}`}>{children}</span>
  </div>
);

export const NormText = ({ status }: { status: NormStatus }) => (
  <span className={`text-xs font-medium ${getTone(status.tone).softText}`}>{status.label}</span>
);
