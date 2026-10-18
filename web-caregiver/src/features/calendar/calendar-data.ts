import type { Tone } from '../../components/ui';

// TYPES
export type EventType = 'DOCTOR' | 'BIRTHDAY' | 'OTHER';
export type PlanItemType = 'MEASUREMENT' | 'MEDICATION' | 'MEDICAL_VISIT' | 'ACTIVITY' | 'EVENT';
export type PlanItemStatus = 'TAKEN' | 'SCHEDULED' | 'DONE';

export interface DailyPlanItem {
  id: string;
  type: PlanItemType;
  title: string;
  description: string;
  scheduledTime: string;
  status: PlanItemStatus;
  isCompleted: boolean;
  requiresConfirmation: boolean;
  eventType?: EventType;
}

export interface CalendarDayResponse {
  date: string;
  progress: { completed: number; total: number };
  dailyPlan: DailyPlanItem[];
}

export type EntryKind = 'EVENT' | 'REMINDER';

export interface NewEntryInput {
  kind: EntryKind;
  title: string;
  description: string;
  date: string;
  time: string;
  eventType: EventType;
  reminderType: Exclude<PlanItemType, 'EVENT'>;
}

export interface CalendarEntry extends NewEntryInput {
  id: string;
}

// HELPERS
export const computeProgress = (items: DailyPlanItem[]) => {
  const reminders = items.filter((item) => item.requiresConfirmation);
  return { completed: reminders.filter((item) => item.isCompleted).length, total: reminders.length };
};

export const formatDateKey = (date: Date): string => {
  const y = date.getFullYear();
  const m = String(date.getMonth() + 1).padStart(2, '0');
  const d = String(date.getDate()).padStart(2, '0');
  return `${y}-${m}-${d}`;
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

export const REMINDER_TYPE_LABEL: Record<Exclude<PlanItemType, 'EVENT'>, string> = {
  MEASUREMENT: 'Pomiar',
  MEDICATION: 'Lek',
  MEDICAL_VISIT: 'Wizyta medyczna',
  ACTIVITY: 'Aktywność',
};

// MOCK DATA
const today = new Date();
const todayKey = formatDateKey(today);

const makeOffsetDateKey = (daysOffset: number): string => {
  const d = new Date(today);
  d.setDate(d.getDate() + daysOffset);
  return formatDateKey(d);
};

export const MOCK_EVENTS_BY_DATE: Record<string, EventType[]> = {
  [todayKey]: ['DOCTOR', 'OTHER', 'BIRTHDAY'],
  [makeOffsetDateKey(2)]: ['DOCTOR'],
  [makeOffsetDateKey(4)]: ['BIRTHDAY'],
  [makeOffsetDateKey(6)]: ['OTHER'],
  [makeOffsetDateKey(-2)]: ['DOCTOR'],
  [makeOffsetDateKey(9)]: ['DOCTOR', 'OTHER'],
};

const EVENT_MOCK_DETAILS: Record<EventType, { title: string; description: string; time: string }> = {
  DOCTOR: { title: 'Wizyta u kardiologa', description: 'Dr Marek Wiśniewski — Gabinet 204', time: '14:00' },
  BIRTHDAY: { title: 'Urodziny wnuczki', description: 'Rodzinny obiad o 15:00', time: '10:00' },
  OTHER: { title: 'Wizyta fizjoterapeuty', description: 'Ćwiczenia w domu pacjenta', time: '16:30' },
};

const makeEventItems = (dateKey: string): DailyPlanItem[] =>
  (MOCK_EVENTS_BY_DATE[dateKey] ?? []).map((eventType, i) => ({
    id: `event-${dateKey}-${i}`,
    type: eventType === 'DOCTOR' ? 'MEDICAL_VISIT' : 'EVENT',
    title: EVENT_MOCK_DETAILS[eventType].title,
    description: EVENT_MOCK_DETAILS[eventType].description,
    scheduledTime: EVENT_MOCK_DETAILS[eventType].time,
    status: 'SCHEDULED',
    isCompleted: false,
    requiresConfirmation: false,
    eventType,
  }));

const REMINDERS_END_KEY = makeOffsetDateKey(7);

const makeDefaultReminders = (dateKey: string): DailyPlanItem[] => {
  if (dateKey >= REMINDERS_END_KEY) return [];
  const isPast = dateKey < todayKey;
  const status = isPast ? 'TAKEN' : 'SCHEDULED';
  return [
    { id: `rem-${dateKey}-1`, type: 'MEDICATION', title: 'Dawka poranna', description: 'Lisinopril 10 mg • Metoprolol 25 mg', scheduledTime: '08:30', status, isCompleted: isPast, requiresConfirmation: true },
    { id: `rem-${dateKey}-2`, type: 'MEASUREMENT', title: 'Pomiar ciśnienia', description: 'Wieczorny zapis ciśnienia i pulsu', scheduledTime: '20:00', status, isCompleted: isPast, requiresConfirmation: true },
  ];
};

const sortByTime = (items: DailyPlanItem[]) => [...items].sort((a, b) => a.scheduledTime.localeCompare(b.scheduledTime));

export const getMockDailyPlan = (dateKey: string): CalendarDayResponse => {
  const reminders: DailyPlanItem[] =
    dateKey === todayKey
      ? [
          { id: 'm1', type: 'MEASUREMENT', title: 'Pomiar ciśnienia', description: 'Wynik: 118/76 mmHg', scheduledTime: '08:00', status: 'TAKEN', isCompleted: true, requiresConfirmation: true },
          { id: 'm2', type: 'MEDICATION', title: 'Dawka poranna', description: 'Lisinopril 10 mg • Metoprolol 25 mg', scheduledTime: '08:32', status: 'TAKEN', isCompleted: true, requiresConfirmation: true },
          { id: 'm3', type: 'ACTIVITY', title: 'Spacer poranny', description: 'Ukończono: 2 000 kroków', scheduledTime: '09:05', status: 'DONE', isCompleted: true, requiresConfirmation: true },
          { id: 'm4', type: 'MEDICATION', title: 'Dawka południa', description: 'Amlodipina 5 mg', scheduledTime: '12:00', status: 'TAKEN', isCompleted: true, requiresConfirmation: true },
          { id: 'm6', type: 'ACTIVITY', title: 'Spacer popołudniowy', description: 'Plan: 30 minut w ogrodzie', scheduledTime: '16:00', status: 'SCHEDULED', isCompleted: false, requiresConfirmation: true },
          { id: 'm7', type: 'MEDICATION', title: 'Dawka wieczorna', description: 'Ramipril 5 mg • Bisoprolol 2.5 mg', scheduledTime: '18:00', status: 'SCHEDULED', isCompleted: false, requiresConfirmation: true },
          { id: 'm8', type: 'MEASUREMENT', title: 'Pomiar ciśnienia', description: 'Wieczorny zapis ciśnienia i pulsu', scheduledTime: '20:00', status: 'SCHEDULED', isCompleted: false, requiresConfirmation: true },
        ]
      : makeDefaultReminders(dateKey);

  const dailyPlan = sortByTime([...reminders, ...makeEventItems(dateKey)]);
  return { date: dateKey, progress: computeProgress(dailyPlan), dailyPlan };
};
