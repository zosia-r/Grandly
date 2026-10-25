import { useCallback, useEffect, useMemo, useRef, useState, type ReactNode } from 'react';
import { listCategories, type Category } from '../../api/categories';
import { ApiError } from '../../api/client';
import { createReminder, deleteReminder, updateReminder, type Reminder, type ReminderUpdate } from '../../api/reminders';
import { useSeniors } from '../seniors/seniors-context';
import { useSeniorOccurrences } from '../seniors/useSeniorOccurrences';
import { useSeniorScopedState } from '../seniors/useSeniorScopedState';
import { addDaysToKey, dateKeyInZone } from '../seniors/senior-time';
import { CalendarContext } from './calendar-context';
import { formatDateKey } from './calendar-utils';
import {
  ALL_DAY_TIME,
  CATEGORY_EVENT_TYPE,
  computeProgress,
  endRruleBefore,
  entryCategoryCode,
  occurrenceToPlanItem,
  type CalendarDayResponse,
  type DailyPlanItem,
  type DeleteScope,
  type EventType,
  type NewEntryInput,
} from './calendar-data';
import { applyRemovals, type OccurrenceRemoval } from './local-changes';

const MONTH_PADDING_DAYS = 7;
const NO_DATES_DETAIL = 'Recurrence rule does not produce any dates';

const monthRange = (date: Date) => {
  const first = formatDateKey(new Date(date.getFullYear(), date.getMonth(), 1));
  const last = formatDateKey(new Date(date.getFullYear(), date.getMonth() + 1, 0));
  return { from: addDaysToKey(first, -MONTH_PADDING_DAYS), to: addDaysToKey(last, MONTH_PADDING_DAYS) };
};

export const CalendarProvider = ({ children }: { children: ReactNode }) => {
  const { selectedSenior: senior } = useSeniors();
  const [range, setRange] = useState(() => monthRange(new Date()));
  const { occurrences: fetched, loading, error, reload } = useSeniorOccurrences(range.from, range.to);
  // Per senior, so the removals are purged together with a deleted senior
  const [removals, setRemovals] = useSeniorScopedState<OccurrenceRemoval[]>(() => []);
  // Categories are fixed, so they are loaded once;
  const categoriesRef = useRef<Promise<Category[]> | null>(null);
  const [categories, setCategories] = useState<Category[]>([]);

  const loadCategories = useCallback(() => {
    categoriesRef.current ??= listCategories().then(
      (loaded) => {
        setCategories(loaded);
        return loaded;
      },
      (err) => {
        categoriesRef.current = null;
        throw err;
      }
    );
    return categoriesRef.current;
  }, []);

  useEffect(() => {
    loadCategories().catch((err) => console.error('Failed to load categories:', err));
  }, [loadCategories]);

  const timeZone = senior?.timezone ?? Intl.DateTimeFormat().resolvedOptions().timeZone;
  const seniorId = senior?.id ?? null;

  const occurrences = useMemo(
    () => applyRemovals(fetched, removals).filter((o) => o.status !== 'CANCELLED'),
    [fetched, removals]
  );

  const setVisibleMonth = useCallback((date: Date) => setRange(monthRange(date)), []);

  // Dots in the month view: events only, reminders and activities are left out
  const eventsByDate = useMemo(() => {
    const result: Record<string, EventType[]> = {};
    occurrences.forEach((o) => {
      const eventType = CATEGORY_EVENT_TYPE[o.category.code];
      if (!eventType || !o.category.show_in_calendar) return;
      const key = dateKeyInZone(o.scheduled_at, timeZone);
      result[key] = [...(result[key] ?? []), eventType];
    });
    return result;
  }, [occurrences, timeZone]);

  const getDailyPlan = useCallback(
    (dateKey: string): CalendarDayResponse => {
      const dailyPlan = occurrences
        .filter((o) => dateKeyInZone(o.scheduled_at, timeZone) === dateKey)
        .map((o) => occurrenceToPlanItem(o, timeZone))
        .sort((a, b) => a.scheduledTime.localeCompare(b.scheduledTime));
      return { date: dateKey, progress: computeProgress(dailyPlan), dailyPlan };
    },
    [occurrences, timeZone]
  );

  const addEntry = useCallback(
    async (input: NewEntryInput) => {
      if (!seniorId) throw new Error('No senior selected');

      const code = entryCategoryCode(input);
      const category = (await loadCategories()).find((c) => c.code === code);
      if (!category) throw new Error(`Category ${code} not found`);

      await createReminder({
        senior_id: seniorId,
        category_id: category.id,
        title: input.title,
        description: input.description || null,
        starts_at_local: `${input.date}T${category.all_day ? ALL_DAY_TIME : input.time}:00`,
        rrule: input.rrule,
      });
      reload();
    },
    [seniorId, loadCategories, reload]
  );

  // Sends only the changed fields, so an unchanged schedule does not re-plan the occurrences
  const updateEntry = useCallback(
    async (reminder: Reminder, input: NewEntryInput) => {
      const code = entryCategoryCode(input);
      const category = (await loadCategories()).find((c) => c.code === code);
      if (!category) throw new Error(`Category ${code} not found`);

      const next = {
        category_id: category.id,
        title: input.title,
        description: input.description || null,
        starts_at_local: `${input.date}T${category.all_day ? ALL_DAY_TIME : input.time}:00`,
        rrule: input.rrule,
      };
      const changes: ReminderUpdate = Object.fromEntries(
        Object.entries(next).filter(([field, value]) => reminder[field as keyof typeof next] !== value)
      );
      if (Object.keys(changes).length === 0) return;

      await updateReminder(reminder.id, changes);
      reload();
    },
    [loadCategories, reload]
  );

  // Mock: changes the page's state only, see local-changes.ts
  const deleteEntry = useCallback(
    async (reminder: Reminder, item: DailyPlanItem, scope: DeleteScope) => {
      if (scope === 'OCCURRENCE') {
        // Mock: no endpoint for cancelling one occurrence yet, see local-changes.ts
        setRemovals((current) => [...current, { reminderId: item.reminderId, originalScheduledAt: item.originalScheduledAt }]);
        return;
      }

      // Ending a series at its first occurrence leaves nothing, and the backend rejects a rule without dates
      const isFromStart = item.date <= reminder.starts_at_local.slice(0, 10);
      if (scope === 'ALL' || reminder.rrule === null || isFromStart) {
        await deleteReminder(reminder.id);
      } else {
        try {
          await updateReminder(reminder.id, { rrule: endRruleBefore(reminder.rrule, item.date) });
        } catch (err) {
          // The start date need not be an occurrence (e.g. weekly on Fridays, started on a Wednesday),
          // so this can still be the first one
          if (!(err instanceof ApiError && err.detail === NO_DATES_DETAIL)) throw err;
          await deleteReminder(reminder.id);
        }
      }
      reload();
    },
    [reload, setRemovals]
  );

  const value = useMemo(
    () => ({
      categories,
      eventsByDate,
      getDailyPlan,
      addEntry,
      updateEntry,
      deleteEntry,
      setVisibleMonth,
      loading,
      error,
      reload,
    }),
    [categories, eventsByDate, getDailyPlan, addEntry, updateEntry, deleteEntry, setVisibleMonth, loading, error, reload]
  );

  return <CalendarContext.Provider value={value}>{children}</CalendarContext.Provider>;
};
