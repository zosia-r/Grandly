import type { Tone } from '../../components/tone';
import type { CategoryCode } from '../../api/categories';
import type { Occurrence, OccurrenceStatus, Reminder } from '../../api/reminders';
import { addDaysToKey, dateKeyInZone, timeInZone } from '../seniors/senior-time';

// TYPES
export type EventType = Extract<CategoryCode, 'DOCTOR' | 'BIRTHDAY' | 'OTHER'>;
export type ReminderType = Extract<CategoryCode, 'MEASUREMENT' | 'MEDICATION' | 'OTHER'>;

export interface DailyPlanItem {
  id: string;
  reminderId: string;
  originalScheduledAt: string;
  date: string;
  categoryCode: CategoryCode;
  title: string;
  description: string;
  scheduledTime: string;
  status: OccurrenceStatus;
  isCompleted: boolean;
  requiresConfirmation: boolean;
  allDay?: boolean;
  eventType?: EventType;
}

export interface CalendarDayResponse {
  date: string;
  progress: { completed: number; total: number };
  dailyPlan: DailyPlanItem[];
}

export type EntryKind = 'EVENT' | 'REMINDER';

// ALL = a one-time entry; the dialog offers the other two for recurring ones
export type DeleteScope = 'OCCURRENCE' | 'SERIES' | 'ALL';

// Subset of RRULE supported by the backend (backend/app/services/recurrence.py)
export type RecurrenceFrequency = 'DAILY' | 'WEEKLY' | 'MONTHLY' | 'YEARLY';
export type Weekday = 'MO' | 'TU' | 'WE' | 'TH' | 'FR' | 'SA' | 'SU';
export type RecurrenceEnd = 'NEVER' | 'UNTIL' | 'COUNT';

export interface RecurrenceInput {
  frequency: RecurrenceFrequency;
  interval: number;
  byDay: Weekday[]; // only used with WEEKLY; empty = the weekday of the start date
  end: RecurrenceEnd;
  until: string; // YYYY-MM-DD, last day included
  count: number;
}

export interface NewEntryInput {
  kind: EntryKind;
  title: string;
  description: string;
  date: string;
  time: string;
  eventType: EventType;
  reminderType: ReminderType;
  // RRULE as sent to the backend, e.g. "FREQ=WEEKLY"; null = one-time entry
  rrule: string | null;
}

export interface EntryFormValues extends Omit<NewEntryInput, 'rrule'> {
  isRecurring: boolean;
  rrule: string | null;
}

// HELPERS
// Values of an empty form for a new entry on the given day
export const emptyEntryValues = (date: string): EntryFormValues => ({
  kind: 'EVENT',
  title: '',
  description: '',
  date,
  time: '',
  eventType: 'DOCTOR',
  reminderType: 'MEASUREMENT',
  isRecurring: false,
  rrule: null,
});

// Form values of a reminder from the API; its start is the start of the whole series
export const reminderToEntryValues = (reminder: Reminder, code: CategoryCode): EntryFormValues => ({
  ...categoryToEntryType(code),
  title: reminder.title,
  description: reminder.description ?? '',
  date: reminder.starts_at_local.slice(0, 10),
  time: reminder.starts_at_local.slice(11, 16),
  isRecurring: reminder.rrule !== null,
  rrule: reminder.rrule,
});

// Time sent for all-day categories, which have no time of their own
export const ALL_DAY_TIME = '00:00';

// Backend category of a new entry; "Inne" is EVENT for events and OTHER for reminders
export const entryCategoryCode = (input: Pick<NewEntryInput, 'kind' | 'eventType' | 'reminderType'>): CategoryCode => {
  if (input.kind === 'EVENT') return input.eventType === 'OTHER' ? 'EVENT' : input.eventType;
  return input.reminderType;
};

// Form values of an existing entry; inverse of entryCategoryCode
export const categoryToEntryType = (
  code: CategoryCode
): Pick<NewEntryInput, 'kind' | 'eventType' | 'reminderType'> => {
  switch (code) {
    case 'DOCTOR':
    case 'BIRTHDAY':
      return { kind: 'EVENT', eventType: code, reminderType: 'MEASUREMENT' };
    case 'EVENT':
      return { kind: 'EVENT', eventType: 'OTHER', reminderType: 'MEASUREMENT' };
    default:
      return { kind: 'REMINDER', eventType: 'DOCTOR', reminderType: code };
  }
};

// UNTIL is the senior's local time without "Z", as the backend requires
export const buildRrule = (r: RecurrenceInput): string => {
  const parts = [`FREQ=${r.frequency}`];
  if (r.interval > 1) parts.push(`INTERVAL=${r.interval}`);
  if (r.frequency === 'WEEKLY' && r.byDay.length > 0) {
    const days = (Object.keys(WEEKDAY_LABEL) as Weekday[]).filter((d) => r.byDay.includes(d));
    parts.push(`BYDAY=${days.join(',')}`);
  }
  if (r.end === 'UNTIL') parts.push(`UNTIL=${r.until.replaceAll('-', '')}T235959`);
  if (r.end === 'COUNT') parts.push(`COUNT=${r.count}`);
  return parts.join(';');
};

// Inverse of buildRrule; null for a rule the form cannot show (e.g. BYHOUR)
export const parseRrule = (rrule: string): RecurrenceInput | null => {
  const fields = Object.fromEntries(rrule.split(';').map((part) => part.split('=') as [string, string]));
  const known = new Set(['FREQ', 'INTERVAL', 'BYDAY', 'UNTIL', 'COUNT']);
  if (Object.keys(fields).some((key) => !known.has(key))) return null;
  if (!(fields.FREQ in RECURRENCE_UNIT)) return null;

  const until = fields.UNTIL?.match(/^(\d{4})(\d{2})(\d{2})(T\d{6})?$/);
  if (fields.UNTIL !== undefined && !until) return null;
  const isWholeNumber = (value: string | undefined) => value === undefined || /^[1-9]\d{0,3}$/.test(value);
  if (!isWholeNumber(fields.INTERVAL) || !isWholeNumber(fields.COUNT)) return null;
  const byDay = fields.BYDAY ? fields.BYDAY.split(',') : [];
  if (byDay.some((day) => !(day in WEEKDAY_LABEL))) return null;

  return {
    frequency: fields.FREQ as RecurrenceFrequency,
    interval: Number(fields.INTERVAL ?? 1),
    byDay: byDay as Weekday[],
    end: until ? 'UNTIL' : fields.COUNT ? 'COUNT' : 'NEVER',
    until: until ? `${until[1]}-${until[2]}-${until[3]}` : '',
    count: Number(fields.COUNT ?? 10),
  };
};

// The rule ended on the day before dateKey; UNTIL replaces COUNT, the backend does not allow both
export const endRruleBefore = (rrule: string, dateKey: string): string => {
  const until = addDaysToKey(dateKey, -1);
  const parsed = parseRrule(rrule);
  if (parsed) return buildRrule({ ...parsed, end: 'UNTIL', until });
  const kept = rrule.split(';').filter((part) => !/^(UNTIL|COUNT)=/.test(part));
  return [...kept, `UNTIL=${until.replaceAll('-', '')}T235959`].join(';');
};

// Polish plural form: 1 tydzień, 2 tygodnie, 5 tygodni
export const pluralPl = (n: number, [one, few, many]: readonly [string, string, string]) => {
  if (n === 1) return one;
  const lastDigit = n % 10;
  const lastTwo = n % 100;
  return lastDigit >= 2 && lastDigit <= 4 && (lastTwo < 12 || lastTwo > 14) ? few : many;
};
export const computeProgress = (items: DailyPlanItem[]) => {
  const reminders = items.filter((item) => item.requiresConfirmation);
  return { completed: reminders.filter((item) => item.isCompleted).length, total: reminders.length };
};

// Maps one occurrence from the API to a row of the daily plan
export const occurrenceToPlanItem = (occurrence: Occurrence, timeZone: string): DailyPlanItem => {
  const { category } = occurrence;
  return {
    id: `${occurrence.reminder_id}-${occurrence.original_scheduled_at}`,
    reminderId: occurrence.reminder_id,
    originalScheduledAt: occurrence.original_scheduled_at,
    date: dateKeyInZone(occurrence.scheduled_at, timeZone),
    categoryCode: category.code,
    title: occurrence.title,
    description: occurrence.description ?? '',
    scheduledTime: timeInZone(occurrence.scheduled_at, timeZone),
    status: occurrence.status,
    isCompleted: occurrence.status === 'DONE',
    requiresConfirmation: category.requires_confirmation,
    allDay: category.all_day,
    eventType: CATEGORY_EVENT_TYPE[category.code],
  };
};

// Only events have an event type; reminders (medication, measurement, activity) have none.
// EVENT is the "other event" category, OTHER is an activity reminder
export const CATEGORY_EVENT_TYPE: Record<CategoryCode, EventType | undefined> = {
  MEDICATION: undefined,
  MEASUREMENT: undefined,
  DOCTOR: 'DOCTOR',
  BIRTHDAY: 'BIRTHDAY',
  EVENT: 'OTHER',
  OTHER: undefined,
};

// CONSTANTS & CONFIG
export const EVENT_TONE: Record<EventType, Tone> = {
  DOCTOR: 'mauve',
  BIRTHDAY: 'periwinkle',
  OTHER: 'lightPurple',
};

export const EVENT_LABEL: Record<EventType, string> = {
  DOCTOR: 'Wizyty lekarskie',
  BIRTHDAY: 'Urodziny',
  OTHER: 'Inne wydarzenia',
};

export const EVENT_TYPE_LABEL: Record<EventType, string> = {
  DOCTOR: 'Wizyta u lekarza',
  BIRTHDAY: 'Urodziny',
  OTHER: 'Inne',
};

export const RECURRENCE_UNIT: Record<RecurrenceFrequency, readonly [string, string, string]> = {
  DAILY: ['dzień', 'dni', 'dni'],
  WEEKLY: ['tydzień', 'tygodnie', 'tygodni'],
  MONTHLY: ['miesiąc', 'miesiące', 'miesięcy'],
  YEARLY: ['rok', 'lata', 'lat'],
};

// Locative after "Po": po 1 razie, po 2 razach, po 5 razach
export const RECURRENCE_COUNT_UNIT = ['razie', 'razach', 'razach'] as const;

// Key order is the week order, also used for BYDAY
export const WEEKDAY_LABEL: Record<Weekday, string> = {
  MO: 'Pn',
  TU: 'Wt',
  WE: 'Śr',
  TH: 'Cz',
  FR: 'Pt',
  SA: 'So',
  SU: 'Nd',
};

export const RECURRENCE_END_LABEL: Record<RecurrenceEnd, string> = {
  NEVER: 'Nigdy',
  UNTIL: 'W dniu',
  COUNT: 'Po',
};

export const REMINDER_TYPE_LABEL: Record<ReminderType, string> = {
  MEASUREMENT: 'Pomiar',
  MEDICATION: 'Lek',
  OTHER: 'Aktywność',
};
