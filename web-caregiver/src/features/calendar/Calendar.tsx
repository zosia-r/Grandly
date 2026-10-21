import { useState } from 'react';
import ReactCalendar from 'react-calendar';
import 'react-calendar/dist/Calendar.css';
import './Calendar.css'
import { CheckCircle2, Circle, CalendarX, Plus } from 'lucide-react';
import { Card, SectionHeader, Pill, IconTile, Dot, PageContainer, PrimaryButton, EmptyState, getTone } from '../../components/ui';
import { CategoryIcon } from '../../components/CategoryIcon';

import {
  type EventType,
  EVENT_TONE,
  EVENT_LABEL,
  formatDateKey,
} from './calendar-data';
import { useCalendar } from './calendar-context';
import { CalendarAddModal } from './CalendarAddModal';
import { useSeniors } from '../seniors/seniors-context';
import { getSeniorFullName } from '../seniors/seniors-data';

type CalendarValue = Date | null | [Date | null, Date | null];

export const Calendar: React.FC = () => {
  const { eventsByDate, getDailyPlan, setVisibleMonth, loading, error, reload } = useCalendar();
  // Loading errors and the empty list are shown by the senior switcher in the layout
  const { selectedSenior, isLoading: seniorLoading } = useSeniors();
  const [selectedDate, setSelectedDate] = useState<Date>(() => new Date());
  const [isAddOpen, setIsAddOpen] = useState(false);

  const selectedDateKey = formatDateKey(selectedDate);
  const selectedDateLabel = selectedDate.toLocaleDateString('pl-PL', {
    day: 'numeric',
    month: 'long'
  });

  const dayPlanData = getDailyPlan(selectedDateKey);

  const handleDateChange = (val: CalendarValue) => {
    if (val instanceof Date) {
      setSelectedDate(val);
    }
  };

  return (
    <PageContainer>
      {/* HEADER */}
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="text-2xl font-bold text-gray-800">Kalendarz</h1>
          {selectedSenior && (
            <p className="text-[#6B4D8C] font-medium mt-1">{getSeniorFullName(selectedSenior)}</p>
          )}
          <p className="text-gray-500 mt-1">Kalendarz i szczegółowy plan dnia</p>
        </div>
        <PrimaryButton icon={<Plus size={16} />} onClick={() => setIsAddOpen(true)}>
          Dodaj do kalendarza
        </PrimaryButton>
      </div>

      {error && <ErrorBanner message={error} onRetry={reload} />}

      <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
        {/* CALENDAR VIEW */}
        <div className="lg:col-span-2 flex flex-col gap-6">
          <Card>
            {/* CUSTOM CALENDAR WRAPPER */}
            <div className="custom-calendar-wrapper">
              <ReactCalendar
                locale="pl-PL"
                value={selectedDate}
                onChange={handleDateChange}
                onActiveStartDateChange={({ activeStartDate }) => {
                  if (activeStartDate) setVisibleMonth(activeStartDate);
                }}
                tileContent={({ date, view }) => {
                  if (view !== 'month') return null;
                  const key = formatDateKey(date);
                  const events = eventsByDate[key] ?? [];
                  if (!events.length) return null;

                  return (
                    <span className="flex gap-1 h-1.5 items-center justify-center">
                      {events.slice(0, 3).map((e, i) => (
                        <Dot key={i} tone={EVENT_TONE[e]} className="w-1.5 h-1.5" />
                      ))}
                    </span>
                  );
                }}
              />
            </div>

            {/* LEGEND */}
            <div className="flex flex-wrap items-center gap-x-6 gap-y-2 mt-6 pt-6 border-t border-gray-100">
              <span className="text-xs font-semibold text-gray-400 tracking-wider">LEGENDA:</span>
              {(Object.keys(EVENT_LABEL) as EventType[]).map((type) => (
                <span key={type} className="flex items-center gap-2 text-sm text-gray-600">
                  <Dot tone={EVENT_TONE[type]} className="w-2.5 h-2.5" />
                  {EVENT_LABEL[type]}
                </span>
              ))}
            </div>
          </Card>
        </div>

        {/* DAILY PLAN */}
        <div className="lg:col-span-1 flex flex-col gap-6">
          <Card>
            <SectionHeader
              title={`PLAN DNIA`}
              subtitle={`${selectedDateLabel}`}
              badge={
                <Pill tone="purple">
                  {dayPlanData.progress.completed} / {dayPlanData.progress.total} ukończone
                </Pill>
              }
            />

            {(loading || seniorLoading) && dayPlanData.dailyPlan.length === 0 ? (
              <p className="text-sm text-gray-400 py-6 text-center">Ładowanie planu…</p>
            ) : dayPlanData.dailyPlan.length === 0 ? (
              <EmptyState icon={<CalendarX size={32} />} text="Brak zaplanowanych czynności na ten dzień" />
            ) : (
              <div className="flex flex-col gap-1.5 mb-2">
                {dayPlanData.dailyPlan.map((item) => {
                  const isReminder = item.requiresConfirmation;
                  const eventTone = EVENT_TONE[item.eventType ?? 'OTHER'];
                  return (
                    <div
                      key={item.id}
                      className={`relative flex items-center gap-3 px-3 py-2 rounded-xl border overflow-hidden ${
                        isReminder ? 'border-transparent' : 'border-gray-200 shadow-sm'
                      }`}
                    >
                      {!isReminder && <span className={`absolute left-0 inset-y-0 w-1 ${getTone(eventTone).solidBg}`} />}
                      <IconTile tone={isReminder ? (item.isCompleted ? 'darkPurple' : 'gray') : eventTone}>
                        <CategoryIcon code={item.categoryCode} />
                      </IconTile>
                      <div className="flex-1 min-w-0">
                        <p className={`font-semibold text-sm truncate ${!isReminder ? getTone(eventTone).softText : item.isCompleted ? 'text-gray-900' : 'text-gray-700'}`}>
                          {item.title}
                        </p>
                        <p className="text-xs text-gray-400 truncate">{item.description}</p>
                      </div>
                      <div className="flex flex-col items-end gap-1 flex-shrink-0">
                        <span className="text-xs font-medium text-gray-400">{item.scheduledTime}</span>
                        <div className="h-[18px]">
                          {isReminder &&
                            (item.isCompleted ? (
                              <CheckCircle2 size={18} className="text-[#3A1A5C]" />
                            ) : (
                              <Circle size={18} className="text-gray-300" />
                            ))}
                        </div>
                      </div>
                    </div>
                  );
                })}
              </div>
            )}
          </Card>
        </div>
      </div>

      {isAddOpen && <CalendarAddModal initialDate={selectedDateKey} onClose={() => setIsAddOpen(false)} />}
    </PageContainer>
  );
};

const ErrorBanner = ({ message, onRetry }: { message: string; onRetry: () => void }) => (
  <div className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-sm text-rose-700">
    <span>{message}</span>
    <button type="button" onClick={onRetry} className="font-semibold underline underline-offset-2">
      Spróbuj ponownie
    </button>
  </div>
);