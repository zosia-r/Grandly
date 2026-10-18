import { useEffect, useRef, useState } from 'react';
import ReactCalendar from 'react-calendar';
import 'react-calendar/dist/Calendar.css';
import './Calendar.css';
import { CalendarDays } from 'lucide-react';
import { inputClass, invalidClass } from '../../components/ui';
import { formatDateKey } from './calendar-data';
import { formatDisplayDate } from './calendar-utils';

const parseDateKey = (key: string) => {
  const [y, m, d] = key.split('-').map(Number);
  return new Date(y, m - 1, d);
};

// value in 'YYYY-MM-DD' format, '' when empty
export const DatePicker = ({
  value,
  onChange,
  invalid,
}: {
  value: string;
  onChange: (value: string) => void;
  invalid?: boolean;
}) => {
  const [open, setOpen] = useState(false);
  const ref = useRef<HTMLDivElement>(null);

  useEffect(() => {
    const onDocClick = (e: MouseEvent) => {
      if (ref.current && !ref.current.contains(e.target as Node)) setOpen(false);
    };
    const onKey = (e: KeyboardEvent) => {
      if (e.key !== 'Escape') return;
      setOpen(false);
    };
    document.addEventListener('mousedown', onDocClick);
    document.addEventListener('keydown', onKey);
    return () => {
      document.removeEventListener('mousedown', onDocClick);
      document.removeEventListener('keydown', onKey);
    };
  }, []);

  return (
    <div ref={ref} className="relative">
      <button
        type="button"
        onClick={() => setOpen((o) => !o)}
        aria-haspopup="dialog"
        aria-expanded={open}
        className={`${inputClass} flex items-center justify-between gap-3 text-left ${open ? '!border-[#8873AD]' : ''} ${
          invalid && !open ? invalidClass : ''
        }`}
      >
        <span className={value ? '' : 'text-gray-400'}>{value ? formatDisplayDate(parseDateKey(value)) : 'Wybierz datę'}</span>
        <CalendarDays size={16} className="text-gray-400" />
      </button>

      {open && (
        <div className="custom-calendar-wrapper date-picker-popover absolute left-0 z-20 mt-2 w-[260px] max-w-[85vw] bg-white border border-[#E3DEF0] rounded-xl shadow-lg p-2">
          <ReactCalendar
            locale="pl-PL"
            value={value ? parseDateKey(value) : null}
            onChange={(val) => {
              if (val instanceof Date) {
                onChange(formatDateKey(val));
                setOpen(false);
              }
            }}
          />
        </div>
      )}
    </div>
  );
};
