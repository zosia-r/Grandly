// Helpers of the time field (TimeInput): an hour list and a minute list

const pad = (n: number) => String(n).padStart(2, '0');

// Step of the minute list; any minute can still be typed in
export const MINUTE_STEP = 5;

export const HOUR_OPTIONS: string[] = Array.from({ length: 24 }, (_, h) => pad(h));

export const MINUTE_OPTIONS: string[] = Array.from({ length: 60 / MINUTE_STEP }, (_, i) => pad(i * MINUTE_STEP));

// One part of the time typed in: '9' -> '09'; null when it is not a number from 0 to `max`
export const normalizeTimePart = (raw: string, max: number): string | null => {
  const s = raw.trim();
  if (!/^\d{1,2}$/.test(s) || Number(s) > max) return null;
  return pad(Number(s));
};

// Accepts '9', '930', '0930', '9:30', '9.30' and returns 'HH:MM', or null when it is not a valid time
export const normalizeTime = (raw: string): string | null => {
  const s = raw.trim().replace(/[.,\s]/g, ':');
  let hours: number;
  let minutes: number;
  const withColon = s.match(/^(\d{1,2}):(\d{1,2})$/);
  if (withColon) {
    hours = Number(withColon[1]);
    minutes = Number(withColon[2]);
  } else if (/^\d{1,4}$/.test(s)) {
    hours = Number(s.length <= 2 ? s : s.slice(0, -2));
    minutes = s.length <= 2 ? 0 : Number(s.slice(-2));
  } else {
    return null;
  }
  if (hours > 23 || minutes > 59) return null;
  return `${pad(hours)}:${pad(minutes)}`;
};
