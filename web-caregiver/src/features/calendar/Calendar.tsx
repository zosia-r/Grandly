import React, { useState } from 'react';
import { ChevronLeft, ChevronRight, CalendarDays, Activity, Pill, Footprints, Stethoscope, Check, Clock } from 'lucide-react';
import { Card, SectionHeader, Pill as PillBadge, SoftPill, IconTile, Dot, type Tone } from '../../components/ui';

// ============================================================
// MOCK — GET /api/v1/seniors/{senior_id}/calendar?date=2026-09-02
// ============================================================

type EventType = 'VISIT' | 'MEDICATION' | 'EXAM';

const eventTone: Record<EventType, Tone> = {
  VISIT: 'red',
  MEDICATION: 'blue',
  EXAM: 'purple',
};

const eventLabel: Record<EventType, string> = {
  VISIT: 'Wizyta lekarska',
  MEDICATION: 'Leki',
  EXAM: 'Badania',
};

// mock widoku miesiąca
const weeks: number[][] = [
  [0, 1, 2, 3, 4, 5, 6],
  [7, 8, 9, 10, 11, 12, 13],
  [14, 15, 16, 17, 18, 19, 20],
  [21, 22, 23, 24, 25, 26, 27],
  [28, 29, 30, 0, 0, 0, 0],
];

const eventsByDay: Record<number, EventType[]> = {
  2: ['VISIT', 'MEDICATION'],
  5: ['VISIT'],
  8: ['VISIT'],
  10: ['MEDICATION'],
  12: ['VISIT'],
  15: ['MEDICATION', 'MEDICATION'],
  18: ['VISIT'],
  20: ['EXAM'],
  22: ['VISIT'],
  25: ['EXAM'],
  26: ['VISIT'],
  29: ['MEDICATION'],
};

// ------------------------------------------------------------
// MOCK Plan dnia — GET .../calendar?date=
// ------------------------------------------------------------
type PlanItemType = 'MEASUREMENT' | 'MEDICATION' | 'MEDICAL_VISIT' | 'ACTIVITY';
type PlanItemStatus = 'TAKEN' | 'SCHEDULED' | 'DONE';

interface DailyPlanItem {
  id: string;
  type: PlanItemType;
  title: string;
  description: string;
  scheduledTime: string;
  status: PlanItemStatus;
  isCompleted: boolean;
}

interface CalendarDayResponse {
  date: string;
  progress: { completed: number; total: number };
  dailyPlan: DailyPlanItem[];
}

// Mock — GET /api/v1/seniors/{senior_id}/calendar?date=2026-09-02
const mockCalendarDay: CalendarDayResponse = {
  date: '2026-09-02',
  progress: { completed: 4, total: 8 },
  dailyPlan: [
    { id: 'm1', type: 'MEASUREMENT', title: 'Pomiar ciśnienia', description: 'Wynik: 118/76 mmHg', scheduledTime: '08:00', status: 'TAKEN', isCompleted: true },
    { id: 'm2', type: 'MEDICATION', title: 'Dawka poranna', description: 'Lisinopril 10 mg • Metoprolol 25 mg', scheduledTime: '08:32', status: 'TAKEN', isCompleted: true },
    { id: 'm3', type: 'ACTIVITY', title: 'Spacer poranny', description: 'Ukończono: 2 000 kroków', scheduledTime: '09:05', status: 'DONE', isCompleted: true },
    { id: 'm4', type: 'MEDICATION', title: 'Dawka południa', description: 'Amlodipina 5 mg', scheduledTime: '12:00', status: 'TAKEN', isCompleted: true },
    { id: 'm5', type: 'MEDICAL_VISIT', title: 'Wizyta u kardiologa', description: 'Dr. Marek Wiśniewski — Klinika Serca', scheduledTime: '14:00', status: 'SCHEDULED', isCompleted: false },
    { id: 'm6', type: 'ACTIVITY', title: 'Spacer popołudniowy', description: 'Cel: 30 minut, ~1.5 km', scheduledTime: '16:00', status: 'SCHEDULED', isCompleted: false },
    { id: 'm7', type: 'MEDICATION', title: 'Dawka wieczorna', description: 'Ramipril 5 mg • Bisoprolol 2.5 mg', scheduledTime: '18:00', status: 'SCHEDULED', isCompleted: false },
    { id: 'm8', type: 'MEASUREMENT', title: 'Pomiar ciśnienia', description: 'Wieczorne monitorowanie', scheduledTime: '20:00', status: 'SCHEDULED', isCompleted: false },
  ],
};

const planIcon: Record<PlanItemType, React.ReactNode> = {
  MEASUREMENT: <Activity size={18} />,
  MEDICATION: <Pill size={18} />,
  MEDICAL_VISIT: <Stethoscope size={18} />,
  ACTIVITY: <Footprints size={18} />,
};

const dayOfWeekLabels = ['PN', 'WT', 'ŚR', 'CZ', 'PT', 'SO', 'ND'];

export const Calendar = () => {
  const [selectedDay, setSelectedDay] = useState(2);

  const { progress, dailyPlan } = mockCalendarDay;
  const selectedDate = new Date(2026, 8, selectedDay);
  const selectedDateLabel = selectedDate.toLocaleDateString('pl-PL', {
    day: 'numeric',
    month: 'long',
    year: 'numeric',
  });

  const selectedDayEvents = eventsByDay[selectedDay] ?? [];
  const selectedPlan = selectedDay === 2 ? dailyPlan : [];
  const selectedProgress = selectedDay === 2 ? progress : { completed: 0, total: 0 };

  return (
    <div className="max-w-7xl mx-auto flex flex-col gap-6">
      {/* HEADING */}
      <div>
        <h1 className="text-2xl font-bold text-gray-800">Kalendarz i Leki</h1>
        <p className="text-gray-500 mt-1">Harmonogram wizyt i dawkowanie leków — Jana Kowalskiego</p>
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
        {/* LEFT COLUMN - CALENDAR */}
        <div className="lg:col-span-2 flex flex-col gap-6">
          <Card>
            <div className="flex items-center justify-between mb-6">
              <button className="w-9 h-9 rounded-full bg-gray-50 hover:bg-gray-100 flex items-center justify-center text-gray-500 transition-colors">
                <ChevronLeft size={18} />
              </button>
              <h2 className="text-lg font-bold text-gray-800">Wrzesień 2026</h2>
              <button className="w-9 h-9 rounded-full bg-gray-50 hover:bg-gray-100 flex items-center justify-center text-gray-500 transition-colors">
                <ChevronRight size={18} />
              </button>
            </div>

            <div className="grid grid-cols-7 mb-2">
              {dayOfWeekLabels.map((d) => (
                <div key={d} className="text-center text-xs font-semibold text-gray-400 py-2">
                  {d}
                </div>
              ))}
            </div>

            <div className="grid grid-cols-7 gap-y-1">
              {weeks.flat().map((day, idx) => {
                if (day === 0) return <div key={idx} />;
                const isSelected = day === selectedDay;
                const events = eventsByDay[day] ?? [];
                return (
                  <button
                    key={idx}
                    onClick={() => setSelectedDay(day)}
                    className={`flex flex-col items-center justify-center gap-1 mx-auto w-14 h-14 rounded-xl text-sm font-semibold transition-colors ${
                      isSelected ? 'bg-purple-600 text-white' : 'text-gray-700 hover:bg-gray-50'
                    }`}
                  >
                    {day}
                    <span className="flex gap-0.5 h-1.5">
                      {events.slice(0, 3).map((e, i) => (
                        <Dot key={i} tone={eventTone[e]} className={`w-1.5 h-1.5 ${isSelected ? 'opacity-90' : ''}`} />
                      ))}
                    </span>
                  </button>
                );
              })}
            </div>

            <div className="flex flex-wrap items-center gap-x-6 gap-y-2 mt-6 pt-6 border-t border-gray-100">
              <span className="text-xs font-semibold text-gray-400">LEGENDA:</span>
              {(Object.keys(eventLabel) as EventType[]).map((type) => (
                <span key={type} className="flex items-center gap-2 text-sm text-gray-600">
                  <Dot tone={eventTone[type]} className="w-2 h-2" />
                  {eventLabel[type]}
                </span>
              ))}
            </div>
          </Card>

        </div>

        {/* RIGHT COLUMN - DAY PLAN */}
        <div className="lg:col-span-1 flex flex-col gap-6">
          <Card>
            <SectionHeader
              title={`PLAN DNIA — ${selectedDateLabel}`}
              badge={
                <SoftPill tone="green">
                  {selectedProgress.completed} / {selectedProgress.total} ukończone
                </SoftPill>
              }
            />

            {selectedPlan.length === 0 ? (
              <div className="flex items-center justify-center min-h-32 rounded-xl border border-dashed border-gray-200 bg-gray-50 text-sm text-gray-500">
                Brak zaplanowanych czynności.
              </div>
            ) : (
              <div className="flex flex-col gap-3 mb-4">
                {selectedPlan.map((item) => (
                  <div key={item.id} className="flex items-center gap-3">
                    <IconTile tone={item.isCompleted ? 'green' : 'purple'}>{planIcon[item.type]}</IconTile>
                    <div className="flex-1 min-w-0">
                      <p className="font-semibold text-sm text-gray-800 truncate">{item.title}</p>
                      <p className="text-xs text-gray-400 truncate">{item.description}</p>
                    </div>
                    <div className="flex flex-col items-end gap-1 flex-shrink-0">
                      <span className="text-xs text-gray-400">{item.scheduledTime}</span>
                      {item.isCompleted && <Check size={14} className="text-emerald-500" />}
                    </div>
                  </div>
                ))}
              </div>
            )}
          </Card>
        </div>
      </div>
    </div>
  );
};
