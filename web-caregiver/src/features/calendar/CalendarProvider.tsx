import { useCallback, useMemo, useState, type ReactNode } from 'react';
import { CalendarContext } from './calendar-context';
import {
  MOCK_EVENTS_BY_DATE,
  getMockDailyPlan,
  computeProgress,
  type CalendarEntry,
  type DailyPlanItem,
  type EventType,
  type NewEntryInput,
} from './calendar-data';

const entryToPlanItem = (e: CalendarEntry): DailyPlanItem => ({
  id: e.id,
  type: e.kind === 'REMINDER' ? e.reminderType : 'EVENT',
  title: e.title,
  description: e.description,
  scheduledTime: e.time,
  status: 'SCHEDULED',
  isCompleted: false,
  requiresConfirmation: e.kind === 'REMINDER',
  eventType: e.kind === 'EVENT' ? e.eventType : undefined,
});

export const CalendarProvider = ({ children }: { children: ReactNode }) => {
  const [entries, setEntries] = useState<CalendarEntry[]>([]);

  const addEntry = useCallback(
    (input: NewEntryInput) => setEntries((prev) => [...prev, { ...input, id: `user-${Date.now()}-${prev.length}` }]),
    []
  );

  const eventsByDate = useMemo(() => {
    const result: Record<string, EventType[]> = { ...MOCK_EVENTS_BY_DATE };
    entries
      .filter((e) => e.kind === 'EVENT')
      .forEach((e) => {
        result[e.date] = [...(result[e.date] ?? []), e.eventType];
      });
    return result;
  }, [entries]);

  const getDailyPlan = useCallback(
    (dateKey: string) => {
      const base = getMockDailyPlan(dateKey);
      const extra = entries.filter((e) => e.date === dateKey).map(entryToPlanItem);
      if (!extra.length) return base;
      const dailyPlan = [...base.dailyPlan, ...extra].sort((a, b) => a.scheduledTime.localeCompare(b.scheduledTime));
      return { ...base, progress: computeProgress(dailyPlan), dailyPlan };
    },
    [entries]
  );

  const value = useMemo(() => ({ eventsByDate, getDailyPlan, addEntry }), [eventsByDate, getDailyPlan, addEntry]);

  return <CalendarContext.Provider value={value}>{children}</CalendarContext.Provider>;
};
