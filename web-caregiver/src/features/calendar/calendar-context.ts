import { createContext, useContext } from 'react';
import type { CalendarDayResponse, EventType, NewEntryInput } from './calendar-data';

interface CalendarContextValue {
  eventsByDate: Record<string, EventType[]>;
  getDailyPlan: (dateKey: string) => CalendarDayResponse;
  addEntry: (input: NewEntryInput) => void;
}

export const CalendarContext = createContext<CalendarContextValue | null>(null);

export const useCalendar = () => {
  const ctx = useContext(CalendarContext);
  if (!ctx) throw new Error('useCalendar must be used within CalendarProvider');
  return ctx;
};
