import { useRef, useState } from 'react';
import ReactCalendar from 'react-calendar';
import 'react-calendar/dist/Calendar.css';
import './Calendar.css';
import { CalendarDays } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { inputClass, invalidClass } from '../../components/ui';
import { formatDateKey, formatDisplayDate } from './calendar-utils';
import { useDismiss } from '../../hooks/useDismiss';
import { useIntlLocale } from '../../i18n/useIntlLocale';

const parseDateKey = (key: string) => {
  const [y, m, d] = key.split('-').map(Number);
  return new Date(y, m - 1, d);
};

// value in 'YYYY-MM-DD' format, '' when empty
export const DatePicker = ({
  value,
  onChange,
  invalid,
  placement = 'bottom',
  minDate,
  maxDate,
}: {
  value: string;
  onChange: (value: string) => void;
  invalid?: boolean;
  // 'top' opens the calendar above the field, e.g. near the bottom of a modal
  placement?: 'top' | 'bottom';
  minDate?: string;
  maxDate?: string;
}) => {
  const { t } = useTranslation('calendar');
  const locale = useIntlLocale();
  const [open, setOpen] = useState(false);
  const ref = useRef<HTMLDivElement>(null);

  useDismiss(ref, open, setOpen);

  return (
    <div ref={ref} className="relative">
      <button
        type="button"
        onClick={() => setOpen((o) => !o)}
        aria-haspopup="dialog"
        aria-expanded={open}
        aria-invalid={invalid || undefined}
        className={`${inputClass} flex items-center justify-between gap-3 text-left ${
          invalid ? invalidClass : open ? '!border-[#8873AD]' : ''
        }`}
      >
        <span className={value ? '' : 'text-gray-400'}>{value ? formatDisplayDate(parseDateKey(value)) : t('form.datePlaceholder')}</span>
        <CalendarDays size={16} className="text-gray-400" />
      </button>

      {open && (
        <div className={`custom-calendar-wrapper date-picker-popover absolute left-0 z-20 ${placement === 'top' ? 'bottom-full mb-2' : 'mt-2'} w-[260px] max-w-[85vw] bg-white border border-[#E3DEF0] rounded-xl shadow-lg p-2`}>
          <ReactCalendar
            locale={locale}
            // A value before minDate (the start of a series made earlier) would open the calendar on
            // that old month: it opens on the first day that can be chosen instead
            defaultActiveStartDate={value && minDate && value < minDate ? parseDateKey(minDate) : undefined}
            value={value ? parseDateKey(value) : null}
            minDate={minDate ? parseDateKey(minDate) : undefined}
            maxDate={maxDate ? parseDateKey(maxDate) : undefined}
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
