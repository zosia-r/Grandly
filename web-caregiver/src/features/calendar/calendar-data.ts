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
export const formatDateKey = (date: Date): string => {
  const y = date.getFullYear();
  const m = String(date.getMonth() + 1).padStart(2, '0');
  const d = String(date.getDate()).padStart(2, '0');
  return `${y}-${m}-${d}`;
};

// CONSTANTS & CONFIG
export const EVENT_TONE: Record<EventType, Tone> = {
  DOCTOR: 'pink',
  BIRTHDAY: 'blue',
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

export const getMockDailyPlan = (dateKey: string): CalendarDayResponse => {
  if (dateKey === todayKey) {
    return {
      date: dateKey,
      progress: { completed: 4, total: 8 },
      dailyPlan: [
        { id: 'm1', type: 'MEASUREMENT', title: 'Pomiar ciśnienia', description: 'Wynik: 118/76 mmHg', scheduledTime: '08:00', status: 'TAKEN', isCompleted: true },
        { id: 'm2', type: 'MEDICATION', title: 'Dawka poranna', description: 'Lisinopril 10 mg • Metoprolol 25 mg', scheduledTime: '08:32', status: 'TAKEN', isCompleted: true },
        { id: 'm3', type: 'ACTIVITY', title: 'Spacer poranny', description: 'Ukończono: 2 000 kroków', scheduledTime: '09:05', status: 'DONE', isCompleted: true },
        { id: 'm4', type: 'MEDICATION', title: 'Dawka południa', description: 'Amlodipina 5 mg', scheduledTime: '12:00', status: 'TAKEN', isCompleted: true },
        { id: 'm5', type: 'MEDICAL_VISIT', title: 'Wizyta u kardiologa', description: 'Dr Marek Wiśniewski — Gabinet 204', scheduledTime: '14:00', status: 'SCHEDULED', isCompleted: false },
        { id: 'm6', type: 'ACTIVITY', title: 'Spacer popołudniowy', description: 'Plan: 30 minut w ogrodzie', scheduledTime: '16:00', status: 'SCHEDULED', isCompleted: false },
        { id: 'm7', type: 'MEDICATION', title: 'Dawka wieczorna', description: 'Ramipril 5 mg • Bisoprolol 2.5 mg', scheduledTime: '18:00', status: 'SCHEDULED', isCompleted: false },
        { id: 'm8', type: 'MEASUREMENT', title: 'Pomiar ciśnienia', description: 'Wieczorny zapis ciśnienia i pulsu', scheduledTime: '20:00', status: 'SCHEDULED', isCompleted: false },
      ],
    };
  }

  return {
    date: dateKey,
    progress: { completed: 0, total: 0 },
    dailyPlan: [],
  };
};