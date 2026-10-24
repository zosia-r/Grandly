import { createContext, useContext } from 'react';
import type { Category } from '../../api/categories';
import type { CalendarDayResponse, EventType, NewEntryInput } from './calendar-data';

interface CalendarContextValue {
  categories: Category[];
  eventsByDate: Record<string, EventType[]>;
  getDailyPlan: (dateKey: string) => CalendarDayResponse;
  addEntry: (input: NewEntryInput) => Promise<void>;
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
