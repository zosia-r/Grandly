import { useCallback, useMemo, useState, type ReactNode } from 'react';
import { useSeniors } from '../seniors/seniors-context';
import { useSeniorOccurrences } from '../seniors/useSeniorOccurrences';
import { addDaysToKey, dateKeyInZone } from '../seniors/senior-time';
import { CalendarContext } from './calendar-context';
import { formatDateKey } from './calendar-utils';
import {
  computeProgress,
  occurrenceToPlanItem,
  type CalendarDayResponse,
  type CalendarEntry,
  type DailyPlanItem,
  type EventType,
  type NewEntryInput,
} from './calendar-data';

const MONTH_PADDING_DAYS = 7;

// Entries added in the form exist only in the page's state until adding is connected to the backend
const entryToPlanItem = (e: CalendarEntry): DailyPlanItem => ({
  id: e.id,
  categoryCode: e.kind === 'EVENT' ? e.eventType : e.reminderType,
  title: e.title,
  description: e.description,
  scheduledTime: e.time,
  status: 'PENDING',
  isCompleted: false,
  requiresConfirmation: e.kind === 'REMINDER',
  eventType: e.kind === 'EVENT' ? e.eventType : undefined,
});

const monthRange = (date: Date) => {
  const first = formatDateKey(new Date(date.getFullYear(), date.getMonth(), 1));
  const last = formatDateKey(new Date(date.getFullYear(), date.getMonth() + 1, 0));
  return { from: addDaysToKey(first, -MONTH_PADDING_DAYS), to: addDaysToKey(last, MONTH_PADDING_DAYS) };
};

export const CalendarProvider = ({ children }: { children: ReactNode }) => {
  const { selectedSenior: senior } = useSeniors();
  const [entries, setEntries] = useState<CalendarEntry[]>([]);
  const [range, setRange] = useState(() => monthRange(new Date()));
  const { occurrences, loading, error, reload } = useSeniorOccurrences(range.from, range.to);

  const timeZone = senior?.timezone ?? Intl.DateTimeFormat().resolvedOptions().timeZone;

  const setVisibleMonth = useCallback((date: Date) => setRange(monthRange(date)), []);

  // Dots in the month view: events only; reminders that the calendar hides are left out
  const eventsByDate = useMemo(() => {
    const result: Record<string, EventType[]> = {};
    occurrences
      .filter((o) => !o.category.requires_confirmation && o.category.show_in_calendar)
      .forEach((o) => {
        const key = dateKeyInZone(o.scheduled_at, timeZone);
        const eventType = occurrenceToPlanItem(o, timeZone).eventType ?? 'OTHER';
        result[key] = [...(result[key] ?? []), eventType];
      });
    entries
      .filter((e) => e.kind === 'EVENT')
      .forEach((e) => {
        result[e.date] = [...(result[e.date] ?? []), e.eventType];
      });
    return result;
  }, [occurrences, timeZone, entries]);

  const getDailyPlan = useCallback(
    (dateKey: string): CalendarDayResponse => {
      const dailyPlan = occurrences
        .filter((o) => dateKeyInZone(o.scheduled_at, timeZone) === dateKey)
        .map((o) => occurrenceToPlanItem(o, timeZone))
        .concat(entries.filter((e) => e.date === dateKey).map(entryToPlanItem))
        .sort((a, b) => a.scheduledTime.localeCompare(b.scheduledTime));
      return { date: dateKey, progress: computeProgress(dailyPlan), dailyPlan };
    },
    [occurrences, timeZone, entries]
  );

  const addEntry = useCallback(
    (input: NewEntryInput) => setEntries((prev) => [...prev, { ...input, id: `user-${Date.now()}-${prev.length}` }]),
    []
  );

  const value = useMemo(
    () => ({ eventsByDate, getDailyPlan, addEntry, setVisibleMonth, loading, error, reload }),
    [eventsByDate, getDailyPlan, addEntry, setVisibleMonth, loading, error, reload]
  );

  return <CalendarContext.Provider value={value}>{children}</CalendarContext.Provider>;
};
