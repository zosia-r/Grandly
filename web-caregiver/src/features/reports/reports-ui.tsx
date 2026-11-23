import React from 'react';
import { Card, IconTile } from '../../components/ui';
import { type Tone, getTone } from '../../components/tone';
import { trendArrow } from './ml-reports-data';

// ============================================================
// KARTA METRYKI
// ============================================================

export const MetricCard = ({
  icon,
  value,
  unit,
  label,
  statusLabel,
  statusTone = 'green',
  trendText,
  trendTone = 'gray',
}: {
  icon?: React.ReactNode;
  value: React.ReactNode;
  unit?: string;
  label: string;
  statusLabel?: string;
  statusTone?: Tone;
  trendText?: string;
  trendTone?: Tone;
}) => {
  const st = getTone(statusTone);
  const tt = getTone(trendTone);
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
        <p className="text-sm text-gray-500 mt-0.5">{label}</p>
      </div>
      {trendText && <p className={`text-xs font-medium ${tt.softText}`}>{trendText}</p>}
    </Card>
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

// Only the arrow takes the tone, the value stays in the row's text color
export const TrendValue = ({ change, tone, children }: { change: number; tone: Tone; children: React.ReactNode }) => (
  <>
    {children}
    <span className={`inline-block w-4 ml-1 text-center ${getTone(tone).softText}`}>{trendArrow(change)}</span>
  </>
);
