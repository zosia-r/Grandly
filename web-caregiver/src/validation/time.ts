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

// Minutes since midnight of 'HH:MM'
export const timeToMinutes = (time: string): number => {
  const [hours, minutes] = time.split(':').map(Number);
  return hours * 60 + minutes;
};

export const minutesToTime = (minutes: number): string => `${pad(Math.floor(minutes / 60))}:${pad(minutes % 60)}`;

// Whether a time can be chosen: not before minTime ('HH:MM', inclusive), when there is one
export const isTimeAllowed = (time: string, minTime?: string): boolean => !minTime || time >= minTime;

// The hours and the minutes (every `stepMinutes`) of the two columns of the time picker, as 'HH' and 'MM'
export const HOURS = Array.from({ length: 24 }, (_, h) => pad(h));
export const minuteOptions = (stepMinutes: number): string[] =>
  Array.from({ length: Math.ceil(60 / stepMinutes) }, (_, i) => pad(i * stepMinutes));

// The first time of the picker's grid not before minTime, or null when the day has none left
export const firstAllowedTime = (stepMinutes: number, minTime?: string): string | null =>
  timeOptions(stepMinutes).find((option) => isTimeAllowed(option, minTime)) ?? null;
