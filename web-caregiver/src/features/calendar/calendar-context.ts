import { createContext, useContext } from 'react';
import type { Category } from '../../api/categories';
import type { Reminder } from '../../api/reminders';
import type { CalendarDayResponse, DailyPlanItem, DeleteScope, EventType, NewEntryInput } from './calendar-data';

interface CalendarContextValue {
  categories: Category[];
  eventsByDate: Record<string, EventType[]>;
  getDailyPlan: (dateKey: string) => CalendarDayResponse;
  addEntry: (input: NewEntryInput) => Promise<void>;
  updateEntry: (reminder: Reminder, input: NewEntryInput) => Promise<void>;
  // fromDate: first day the series no longer has (default: the item's day)
  deleteEntry: (reminder: Reminder, item: DailyPlanItem, scope: DeleteScope, fromDate?: string) => Promise<void>;
  setVisibleMonth: (date: Date) => void;
  loading: boolean;
  error: string | null;
  reload: () => void;
}

export const CalendarContext = createContext<CalendarContextValue | null>(null);

export const useCalendar = () => {
  const ctx = useContext(CalendarContext);
  if (!ctx) throw new Error('useCalendar must be used within CalendarProvider');
  return ctx;
};
