// Date validation of calendar entries, in the senior's time zone. Date keys are 'YYYY-MM-DD'.
import { dateKeyInZone, zonedDateTimeToIso } from '../../utils/time-zone';
import { i18n } from '../../i18n';

export const MAX_YEARS_AHEAD = 5;
export const MAX_RECURRENCE_COUNT = 500;

export type Frequency = 'DAILY' | 'WEEKLY' | 'MONTHLY' | 'YEARLY';

// Largest "every N" per unit: a year of days, a year of weeks, two years of months, ten years
export const MAX_INTERVAL: Record<Frequency, number> = {
  DAILY: 365,
  WEEKLY: 52,
  MONTHLY: 24,
  YEARLY: 10,
};

const DATE_KEY_PATTERN = /^\d{4}-\d{2}-\d{2}$/;
const TIME_PATTERN = /^([01]\d|2[0-3]):[0-5]\d$/;

const isValidDateKey = (key: string): boolean => {
  if (!DATE_KEY_PATTERN.test(key)) return false;
  const [y, m, d] = key.split('-').map(Number);
  const date = new Date(Date.UTC(y, m - 1, d));
  return date.getUTCFullYear() === y && date.getUTCMonth() === m - 1 && date.getUTCDate() === d;
};

export const todayKey = (timeZone: string, now: number = Date.now()): string =>
  dateKeyInZone(new Date(now).toISOString(), timeZone);

// Last allowed date: the same day MAX_YEARS_AHEAD years from today
export const maxDateKey = (timeZone: string, now: number = Date.now()): string => {
  const [y, m, d] = todayKey(timeZone, now).split('-');
  return `${Number(y) + MAX_YEARS_AHEAD}-${m}-${d}`;
};

// Whole number typed into a field, or null; rejects "1e3", "-1", "1.5", " 2"
export const parseWholeNumber = (value: string): number | null =>
  /^\d{1,4}$/.test(value) ? Number(value) : null;

export const validateEntryDate = ({
  date,
  timeZone,
  now = Date.now(),
  allowPast = false,
  isAllDay = false,
}: {
  date: string;
  timeZone: string;
  now?: number;
  allowPast?: boolean;
  // An all-day entry (a birthday) starts at 00:00, which today has already passed: the backend
  // would plan nothing for today, so it can start tomorrow at the earliest
  isAllDay?: boolean;
}): string | undefined => {
  if (date === '') return i18n.t('validation:date.required');
  if (!isValidDateKey(date)) return i18n.t('validation:date.invalid');
  if (!allowPast && date < todayKey(timeZone, now)) return i18n.t('validation:date.past');
  if (!allowPast && isAllDay && date === todayKey(timeZone, now)) return i18n.t('validation:date.allDayToday');
  if (date > maxDateKey(timeZone, now)) return i18n.t('validation:date.tooFar', { count: MAX_YEARS_AHEAD });
  return undefined;
};

// Only the time; the date is checked by validateEntryDate
export const validateEntryTime = ({
  date,
  time,
  isAllDay,
  timeZone,
  now = Date.now(),
  allowPast = false,
}: {
  date: string;
  time: string;
  isAllDay: boolean;
  timeZone: string;
  now?: number;
  allowPast?: boolean;
}): string | undefined => {
  if (isAllDay) return undefined;
  if (time === '') return i18n.t('validation:time.required');
  if (!TIME_PATTERN.test(time)) return i18n.t('validation:time.invalid');
  if (allowPast || !isValidDateKey(date) || date !== todayKey(timeZone, now)) return undefined;
  if (Date.parse(zonedDateTimeToIso(date, time, timeZone)) <= now) return i18n.t('validation:time.past');
  return undefined;
};

export interface RecurrenceErrors {
  interval?: string;
  until?: string;
  count?: string;
}

export const validateRecurrence = ({
  frequency,
  interval,
  end,
  until,
  count,
  date,
  timeZone,
  now = Date.now(),
}: {
  frequency: Frequency;
  interval: string;
  end: 'NEVER' | 'UNTIL' | 'COUNT';
  until: string;
  count: string;
  date: string;
  timeZone: string;
  now?: number;
}): RecurrenceErrors => {
  const errors: RecurrenceErrors = {};
  const max = MAX_INTERVAL[frequency];
  const intervalNumber = parseWholeNumber(interval);
  if (intervalNumber === null || intervalNumber < 1 || intervalNumber > max) {
    errors.interval = i18n.t('validation:wholeNumberRange', { max });
  }

  if (end === 'UNTIL') {
    if (until === '') errors.until = i18n.t('validation:until.required');
    else if (!isValidDateKey(until)) errors.until = i18n.t('validation:until.invalid');
    else if (date !== '' && until < date) errors.until = i18n.t('validation:until.beforeStart');
    else if (until < todayKey(timeZone, now)) errors.until = i18n.t('validation:until.past');
    else if (until > maxDateKey(timeZone, now)) errors.until = i18n.t('validation:until.tooFar', { count: MAX_YEARS_AHEAD });
  }

  if (end === 'COUNT') {
    const countNumber = parseWholeNumber(count);
    if (countNumber === null || countNumber < 1 || countNumber > MAX_RECURRENCE_COUNT) {
      errors.count = i18n.t('validation:wholeNumberRange', { max: MAX_RECURRENCE_COUNT });
    }
  }
  return errors;
};

// Current instant; a function so that forms can read it in event handlers
export const currentTime = (): number => Date.now();
