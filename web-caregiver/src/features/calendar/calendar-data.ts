import type { Tone } from '../../components/ui';
import type { CategoryCode } from '../../api/categories';
import type { Occurrence, OccurrenceStatus } from '../../api/reminders';
import { timeInZone } from '../seniors/senior-time';

// TYPES
export type EventType = Extract<CategoryCode, 'DOCTOR' | 'BIRTHDAY' | 'OTHER'>;
export type ReminderType = Extract<CategoryCode, 'MEASUREMENT' | 'MEDICATION' | 'OTHER'>;

export interface DailyPlanItem {
  id: string;
  categoryCode: CategoryCode;
  title: string;
  description: string;
  scheduledTime: string;
  status: OccurrenceStatus;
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
  reminderType: ReminderType;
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

// Maps one occurrence from the API to a row of the daily plan
export const occurrenceToPlanItem = (occurrence: Occurrence, timeZone: string): DailyPlanItem => {
  const { category } = occurrence;
  const requiresConfirmation = category.requires_confirmation;
  return {
    id: `${occurrence.reminder_id}-${occurrence.original_scheduled_at}`,
    categoryCode: category.code,
    title: occurrence.title,
    description: occurrence.description ?? '',
    scheduledTime: timeInZone(occurrence.scheduled_at, timeZone),
    status: occurrence.status,
    isCompleted: occurrence.status === 'DONE',
    requiresConfirmation,
    eventType: CATEGORY_EVENT_TYPE[category.code],
  };
};

// Only events have an event type; reminders (medication, measurement) have none
const CATEGORY_EVENT_TYPE: Record<CategoryCode, EventType | undefined> = {
  MEDICATION: undefined,
  MEASUREMENT: undefined,
  DOCTOR: 'DOCTOR',
  BIRTHDAY: 'BIRTHDAY',
  EVENT: 'OTHER',
  OTHER: 'OTHER',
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

export const REMINDER_TYPE_LABEL: Record<ReminderType, string> = {
  MEASUREMENT: 'Pomiar',
  MEDICATION: 'Lek',
  OTHER: 'Aktywność',
};
