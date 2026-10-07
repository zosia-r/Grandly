import React from 'react';
import { Card, Dot, type Tone, getTone } from '../../components/ui';


export const toneHex: Record<Tone, string> = {
  red: '#F43F5E',
  amber: '#F59E0B',
  green: '#10B981',
  blue: '#0EA5E9',
  purple: '#9333EA',
  gray: '#9CA3AF',
};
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
  icon: React.ReactNode;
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
      <div className="flex items-start justify-between">
        <div className="w-9 h-9 rounded-full bg-gray-50 flex items-center justify-center text-gray-500">{icon}</div>
        {statusLabel && <span className={`text-xs font-bold ${st.softText}`}>{statusLabel}</span>}
      </div>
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
// GAUGE (wskaźnik półkolisty) — Wskaźnik Stabilności / odchylenia
// ============================================================

export interface GaugeZone {
  max: number;
  tone: Tone;
  label: string;
}

export const GaugeChart = ({
  value,
  zones,
  thresholdValue,
  thresholdLabel,
  centerLabel,
}: {
  value: number;
  zones: GaugeZone[];
  thresholdValue?: number;
  thresholdLabel?: string;
  centerLabel: string;
}) => {
  const cx = 120;
  const cy = 120;
  const r = 92;
  const strokeWidth = 18;

  const angleForValue = (v: number) => 180 - (Math.max(0, Math.min(100, v)) / 100) * 180;
  const point = (angleDeg: number, radius: number) => {
    const rad = (angleDeg * Math.PI) / 180;
    return { x: cx + radius * Math.cos(rad), y: cy - radius * Math.sin(rad) };
  };
  const arcPath = (vMin: number, vMax: number) => {
    const start = point(angleForValue(vMin), r);
    const end = point(angleForValue(vMax), r);
    return `M ${start.x} ${start.y} A ${r} ${r} 0 0 1 ${end.x} ${end.y}`;
  };

  let prevMax = 0;
  const arcs = zones.map((zone) => {
    const d = arcPath(prevMax, zone.max);
    prevMax = zone.max;
    return { d, color: toneHex[zone.tone] };
  });

  const activeZone = zones.find((z) => value <= z.max) ?? zones[zones.length - 1];
  const markerPos = point(angleForValue(value), r);

  return (
    <div className="w-full flex flex-col items-center">
      {thresholdLabel && (
        <p className="text-[10px] font-bold text-rose-500 tracking-wide text-center mb-1">{thresholdLabel}</p>
      )}

      <div className="relative w-full max-w-[220px]">
        <svg viewBox="0 0 240 130" className="w-full">
          {arcs.map((arc, i) => (
            <path key={i} d={arc.d} fill="none" stroke={arc.color} strokeWidth={strokeWidth} />
          ))}

          {thresholdValue !== undefined &&
            (() => {
              const a = angleForValue(thresholdValue);
              const inner = point(a, r - strokeWidth / 2 - 3);
              const outer = point(a, r + strokeWidth / 2 + 3);
              return <line x1={inner.x} y1={inner.y} x2={outer.x} y2={outer.y} stroke="#E11D48" strokeWidth={2} />;
            })()}

          <circle cx={markerPos.x} cy={markerPos.y} r={8} fill="white" stroke={toneHex[activeZone.tone]} strokeWidth={4} />
        </svg>

        <div className="absolute inset-x-0 bottom-1 flex flex-col items-center">
          <span className="text-3xl font-bold text-gray-800">{value}%</span>
          <span className="text-xs text-gray-400 text-center max-w-[160px]">{centerLabel}</span>
        </div>
      </div>

      <div className="flex items-center gap-4 mt-2">
        {zones.map((zone, i) => {
          const min = i === 0 ? 0 : zones[i - 1].max;
          return (
            <span key={zone.max} className="flex items-center gap-1.5 text-[11px] text-gray-500">
              <Dot tone={zone.tone} className="w-2 h-2" />
              {min}–{zone.max}% {zone.label}
            </span>
          );
        })}
      </div>
    </div>
  );
};
