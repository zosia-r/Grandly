// Helpers of the time field (TimeInput)

const pad = (n: number) => String(n).padStart(2, '0');

// All times of the day every `stepMinutes`, as 'HH:MM'
export const timeOptions = (stepMinutes: number): string[] =>
  Array.from({ length: Math.floor((24 * 60) / stepMinutes) }, (_, i) => {
    const minutes = i * stepMinutes;
    return `${pad(Math.floor(minutes / 60))}:${pad(minutes % 60)}`;
  });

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
