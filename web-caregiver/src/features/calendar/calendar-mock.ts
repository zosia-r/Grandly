// MOCK DATA for testing the calendar without the backend.
// Not used by the app by default; import these to render the calendar with fixed data.
import { formatDateKey } from './calendar-utils';
import { computeProgress, type CalendarDayResponse, type DailyPlanItem, type EventType } from './calendar-data';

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

// Fields that identify an occurrence are filled in by getMockDailyPlan
type MockItem = Omit<DailyPlanItem, 'reminderId' | 'originalScheduledAt' | 'date'>;

const makeEventItems = (dateKey: string): MockItem[] =>
  (MOCK_EVENTS_BY_DATE[dateKey] ?? []).map((eventType, i) => ({
    id: `event-${dateKey}-${i}`,
    categoryCode: eventType,
    title: EVENT_MOCK_DETAILS[eventType].title,
    description: EVENT_MOCK_DETAILS[eventType].description,
    scheduledTime: EVENT_MOCK_DETAILS[eventType].time,
    status: 'PENDING',
    isCompleted: false,
    requiresConfirmation: false,
    eventType,
  }));

const REMINDERS_END_KEY = makeOffsetDateKey(7);

const makeDefaultReminders = (dateKey: string): MockItem[] => {
  if (dateKey >= REMINDERS_END_KEY) return [];
  const isPast = dateKey < todayKey;
  const status = isPast ? 'DONE' : 'PENDING';
  return [
    { id: `rem-${dateKey}-1`, categoryCode: 'MEDICATION', title: 'Dawka poranna', description: 'Lisinopril 10 mg • Metoprolol 25 mg', scheduledTime: '08:30', status, isCompleted: isPast, requiresConfirmation: true },
    { id: `rem-${dateKey}-2`, categoryCode: 'MEASUREMENT', title: 'Pomiar ciśnienia', description: 'Wieczorny zapis ciśnienia i pulsu', scheduledTime: '20:00', status, isCompleted: isPast, requiresConfirmation: true },
  ];
};

const sortByTime = (items: DailyPlanItem[]) => [...items].sort((a, b) => a.scheduledTime.localeCompare(b.scheduledTime));

export const getMockDailyPlan = (dateKey: string): CalendarDayResponse => {
  const reminders: MockItem[] =
    dateKey === todayKey
      ? [
          { id: 'm1', categoryCode: 'MEASUREMENT', title: 'Pomiar ciśnienia', description: 'Wynik: 118/76 mmHg', scheduledTime: '08:00', status: 'DONE', isCompleted: true, requiresConfirmation: true },
          { id: 'm2', categoryCode: 'MEDICATION', title: 'Dawka poranna', description: 'Lisinopril 10 mg • Metoprolol 25 mg', scheduledTime: '08:32', status: 'DONE', isCompleted: true, requiresConfirmation: true },
          { id: 'm3', categoryCode: 'OTHER', title: 'Spacer poranny', description: 'Ukończono: 2 000 kroków', scheduledTime: '09:05', status: 'DONE', isCompleted: true, requiresConfirmation: true },
          { id: 'm4', categoryCode: 'MEDICATION', title: 'Dawka południa', description: 'Amlodipina 5 mg', scheduledTime: '12:00', status: 'DONE', isCompleted: true, requiresConfirmation: true },
          { id: 'm6', categoryCode: 'OTHER', title: 'Spacer popołudniowy', description: 'Plan: 30 minut w ogrodzie', scheduledTime: '16:00', status: 'PENDING', isCompleted: false, requiresConfirmation: true },
          { id: 'm7', categoryCode: 'MEDICATION', title: 'Dawka wieczorna', description: 'Ramipril 5 mg • Bisoprolol 2.5 mg', scheduledTime: '18:00', status: 'PENDING', isCompleted: false, requiresConfirmation: true },
          { id: 'm8', categoryCode: 'MEASUREMENT', title: 'Pomiar ciśnienia', description: 'Wieczorny zapis ciśnienia i pulsu', scheduledTime: '20:00', status: 'PENDING', isCompleted: false, requiresConfirmation: true },
        ]
      : makeDefaultReminders(dateKey);

  const dailyPlan = sortByTime(
    [...reminders, ...makeEventItems(dateKey)].map((item) => ({
      ...item,
      reminderId: item.id,
      originalScheduledAt: `${dateKey}T${item.scheduledTime}:00Z`,
      date: dateKey,
    }))
  );
  return { date: dateKey, progress: computeProgress(dailyPlan), dailyPlan };
};
