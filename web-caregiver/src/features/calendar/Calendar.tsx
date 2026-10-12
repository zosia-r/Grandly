import React, { useState } from 'react';
import ReactCalendar from 'react-calendar';
import 'react-calendar/dist/Calendar.css';
import { Activity, Pill as PillIcon, Footprints, Stethoscope, Check } from 'lucide-react';
import { Card, SectionHeader, Pill, IconTile, Dot, PageContainer } from '../../components/ui';

import {
  type EventType,
  type PlanItemType,
  EVENT_TONE,
  EVENT_LABEL,
  MOCK_EVENTS_BY_DATE,
  getMockDailyPlan,
  formatDateKey,
} from './calendar-data';

const PLAN_ICONS: Record<PlanItemType, React.ReactNode> = {
  MEASUREMENT: <Activity size={18} />,
  MEDICATION: <PillIcon size={18} />,
  MEDICAL_VISIT: <Stethoscope size={18} />,
  ACTIVITY: <Footprints size={18} />,
};

type CalendarValue = Date | null | [Date | null, Date | null];

export const Calendar: React.FC = () => {
  const [selectedDate, setSelectedDate] = useState<Date>(() => new Date());

  const selectedDateKey = formatDateKey(selectedDate);
  const selectedDateLabel = selectedDate.toLocaleDateString('pl-PL', {
    day: 'numeric',
    month: 'long',
    year: 'numeric',
  });

  const dayPlanData = getMockDailyPlan(selectedDateKey);

  const handleDateChange = (val: CalendarValue) => {
    if (val instanceof Date) {
      setSelectedDate(val);
    }
  };

  return (
    <PageContainer>
      {/* HEADER */}
      <div>
        <h1 className="text-2xl font-bold text-gray-800">Kalendarz i Leki</h1>
        <p className="text-gray-500 mt-1">Harmonogram wizyt i dawkowanie leków</p>
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
        {/* CALENDAR VIEW */}
        <div className="lg:col-span-2 flex flex-col gap-6">
          <Card>
            {/* CUSTOM CALENDAR WRAPPER */}
            <div className="custom-calendar-wrapper">
              <style>{`
                .custom-calendar-wrapper .react-calendar {
                  width: 100%;
                  border: none;
                  font-family: inherit;
                }
                .custom-calendar-wrapper .react-calendar__navigation {
                  margin-bottom: 1.5rem;
                }
                .custom-calendar-wrapper .react-calendar__navigation button {
                  min-width: 40px;
                  height: 40px;
                  border-radius: 0.75rem;
                  font-weight: 700;
                  color: #1f2937;
                  transition: all 0.15s ease-in-out;
                }
                .custom-calendar-wrapper .react-calendar__navigation button:enabled:hover,
                .custom-calendar-wrapper .react-calendar__navigation button:enabled:focus {
                  background-color: #F2F0F8;
                  color: #6B4D8C;
                }
                .custom-calendar-wrapper .react-calendar__month-view__weekdays {
                  text-transform: uppercase;
                  font-size: 0.75rem;
                  font-weight: 600;
                  color: #9ca3af;
                  margin-bottom: 0.5rem;
                }
                .custom-calendar-wrapper .react-calendar__month-view__weekdays abbr {
                  text-decoration: none;
                }
                .custom-calendar-wrapper .react-calendar__tile {
                  height: 3.75rem;
                  border-radius: 0.75rem;
                  display: flex;
                  flex-direction: column;
                  align-items: center;
                  justify-content: center;
                  gap: 0.25rem;
                  font-weight: 600;
                  font-size: 0.875rem;
                  color: #374151;
                  transition: all 0.15s ease-in-out;
                }
                .custom-calendar-wrapper .react-calendar__tile:enabled:hover {
                  background-color: #F2F0F8;
                  color: #6B4D8C;
                }
                .custom-calendar-wrapper .react-calendar__tile--now {
                  background: transparent;
                  border: 2px solid #8873AD !important;
                  color: #6B4D8C;
                }
                .custom-calendar-wrapper .react-calendar__tile--active,
                .custom-calendar-wrapper .react-calendar__tile--active:enabled:hover,
                .custom-calendar-wrapper .react-calendar__tile--active:enabled:focus {
                  background: #6B4D8C !important;
                  color: #ffffff !important;
                  box-shadow: 0 4px 6px -1px rgba(58, 26, 92, 0.25);
                }
              `}</style>

              <ReactCalendar
                locale="pl-PL"
                value={selectedDate}
                onChange={handleDateChange}
                tileContent={({ date, view }) => {
                  if (view !== 'month') return null;
                  const key = formatDateKey(date);
                  const events = MOCK_EVENTS_BY_DATE[key] ?? [];
                  if (!events.length) return null;

                  return (
                    <span className="flex gap-1 h-1.5 items-center justify-center">
                      {events.slice(0, 2).map((e, i) => (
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
              title={`PLAN DNIA — ${selectedDateLabel}`}
              badge={
                <Pill tone="purple">
                  {dayPlanData.progress.completed} / {dayPlanData.progress.total} ukończone
                </Pill>
              }
            />

            {dayPlanData.dailyPlan.length === 0 ? (
              <div className="flex items-center justify-center min-h-32 rounded-xl border border-dashed border-gray-200 bg-gray-50 text-sm text-gray-400 p-4 text-center">
                Brak zaplanowanych czynności na ten dzień.
              </div>
            ) : (
              <div className="flex flex-col gap-3 mb-4">
                {dayPlanData.dailyPlan.map((item) => (
                  <div key={item.id} className="flex items-center gap-3">
                    <IconTile tone={item.isCompleted ? 'darkPurple' : 'gray'}>
                      {PLAN_ICONS[item.type]}
                    </IconTile>
                    <div className="flex-1 min-w-0">
                      <p className={`font-semibold text-sm truncate ${item.isCompleted ? 'text-gray-900' : 'text-gray-700'}`}>
                        {item.title}
                      </p>
                      <p className="text-xs text-gray-400 truncate">{item.description}</p>
                    </div>
                    <div className="flex flex-col items-end gap-1 flex-shrink-0">
                      <span className="text-xs font-medium text-gray-400">{item.scheduledTime}</span>
                      {item.isCompleted && <Check size={16} className="text-[#3A1A5C]" />}
                    </div>
                  </div>
                ))}
              </div>
            )}
          </Card>
        </div>
      </div>
    </PageContainer>
  );
};