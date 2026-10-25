import { useState, type ReactNode } from 'react';
import { Activity, AlignLeft, CalendarDays, Clock, FileText, Footprints, Gift, MoreHorizontal, Pill as PillIcon, Repeat, Stethoscope, Tag } from 'lucide-react';
import {
  Modal,
  FormField,
  TextInput,
  TextArea,
  TimePicker,
  SegmentedControl,
  OptionCardGroup,
  Dropdown,
  Switch,
  Collapse,
  IconTile,
  PrimaryButton,
  SecondaryButton,
  type IconOption,
  type Option,
} from '../../components/ui';
import { describeApiError } from '../../api/errors';
import { DatePicker } from './DatePicker';
import { useCalendar } from './calendar-context';
import {
  ALL_DAY_TIME,
  EVENT_TYPE_LABEL,
  RECURRENCE_COUNT_UNIT,
  RECURRENCE_END_LABEL,
  RECURRENCE_UNIT,
  REMINDER_TYPE_LABEL,
  WEEKDAY_LABEL,
  buildRrule,
  emptyEntryValues,
  entryCategoryCode,
  parseRrule,
  pluralPl,
  type EntryFormValues,
  type EntryKind,
  type EventType,
  type NewEntryInput,
  type RecurrenceEnd,
  type RecurrenceFrequency,
  type RecurrenceInput,
  type ReminderType,
  type Weekday,
} from './calendar-data';

const kindOptions: Option<EntryKind>[] = [
  { value: 'EVENT', label: 'Wydarzenie' },
  { value: 'REMINDER', label: 'Przypomnienie' },
];

const eventTypeOptions: IconOption<EventType>[] = [
  { value: 'DOCTOR', label: EVENT_TYPE_LABEL.DOCTOR, icon: <Stethoscope size={24} /> },
  { value: 'BIRTHDAY', label: EVENT_TYPE_LABEL.BIRTHDAY, icon: <Gift size={24} /> },
  { value: 'OTHER', label: EVENT_TYPE_LABEL.OTHER, icon: <MoreHorizontal size={24} /> },
];

const reminderTypeOptions: IconOption<ReminderType>[] = [
  { value: 'MEASUREMENT', label: REMINDER_TYPE_LABEL.MEASUREMENT, icon: <Activity size={24} /> },
  { value: 'MEDICATION', label: REMINDER_TYPE_LABEL.MEDICATION, icon: <PillIcon size={24} /> },
  { value: 'OTHER', label: REMINDER_TYPE_LABEL.OTHER, icon: <Footprints size={24} /> },
];

const recurrenceEndOptions: Option<RecurrenceEnd>[] = (Object.keys(RECURRENCE_END_LABEL) as RecurrenceEnd[]).map(
  (value) => ({ value, label: RECURRENCE_END_LABEL[value] })
);

const WEEKDAYS = Object.keys(WEEKDAY_LABEL) as Weekday[];

const subLabelClass = 'mb-1.5 block text-[13px] font-medium text-slate-600';
const subErrorClass = 'mt-1.5 text-xs font-medium text-[#6B4D8C]';

// Positive whole number typed into a number input, or null
const parsePositive = (value: string) => {
  const n = Number(value);
  return Number.isInteger(n) && n >= 1 ? n : null;
};

// The recurrence fields start from the entry's rule, or from the defaults when it is one-time or not known
const recurrenceDefaults = (rrule: string | null): RecurrenceInput => ({
  frequency: 'DAILY',
  interval: 1,
  byDay: [],
  end: 'NEVER',
  until: '',
  count: 10,
  ...(rrule ? parseRrule(rrule) : null),
});

interface CalendarEntryModalProps {
  heading: string;
  subheading: string;
  initialValues: EntryFormValues;
  // Rejecting keeps the form open with an error message
  onSubmit: (input: NewEntryInput) => Promise<void> | void;
  onClose: () => void;
  // Shown on the left of the footer, e.g. a delete button
  footerStart?: ReactNode;
}

// Form shared by adding and editing an event or reminder
export const CalendarEntryModal = ({
  heading,
  subheading,
  initialValues,
  onSubmit,
  onClose,
  footerStart,
}: CalendarEntryModalProps) => {
  const { categories } = useCalendar();
  const [initialRecurrence] = useState(() => recurrenceDefaults(initialValues.rrule));
  const [kind, setKind] = useState<EntryKind>(initialValues.kind);
  const [title, setTitle] = useState(initialValues.title);
  const [description, setDescription] = useState(initialValues.description);
  const [date, setDate] = useState(initialValues.date);
  const [time, setTime] = useState(initialValues.time);
  const [eventType, setEventType] = useState<EventType>(initialValues.eventType);
  const [reminderType, setReminderType] = useState<ReminderType>(initialValues.reminderType);
  const [isRecurring, setIsRecurring] = useState(initialValues.isRecurring);
  const [frequency, setFrequency] = useState<RecurrenceFrequency>(initialRecurrence.frequency);
  const [intervalInput, setIntervalInput] = useState(String(initialRecurrence.interval));
  const [byDay, setByDay] = useState<Weekday[]>(initialRecurrence.byDay);
  const [end, setEnd] = useState<RecurrenceEnd>(initialRecurrence.end);
  const [until, setUntil] = useState(initialRecurrence.until);
  const [count, setCount] = useState(String(initialRecurrence.count));

  const [submitted, setSubmitted] = useState(false);
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [submitError, setSubmitError] = useState<string | null>(null);

  // All-day categories (e.g. birthdays) have no time; until categories load, the time is asked for
  const isAllDay = categories.find((c) => c.code === entryCategoryCode({ kind, eventType, reminderType }))?.all_day ?? false;

  const intervalNumber = parsePositive(intervalInput);
  const countNumber = parsePositive(count);
  const unitOptions: Option<RecurrenceFrequency>[] = (Object.keys(RECURRENCE_UNIT) as RecurrenceFrequency[]).map(
    (value) => ({ value, label: pluralPl(intervalNumber ?? 1, RECURRENCE_UNIT[value]) })
  );

  const titleError = submitted && title.trim() === '' ? 'Podaj tytuł' : undefined;
  const dateError = submitted && date === '' ? 'Wybierz datę' : undefined;
  const timeError = submitted && !isAllDay && time === '' ? 'Wybierz godzinę' : undefined;
  const recurrenceErrors = {
    interval: intervalNumber === null ? 'Podaj liczbę większą od 0' : undefined,
    until:
      end !== 'UNTIL' ? undefined
      : until === '' ? 'Wybierz datę zakończenia'
      : date !== '' && until < date ? 'Data zakończenia nie może być przed datą rozpoczęcia'
      : undefined,
    count: end === 'COUNT' && countNumber === null ? 'Podaj liczbę większą od 0' : undefined,
  };
  const hasRecurrenceError = isRecurring && Object.values(recurrenceErrors).some(Boolean);
  const showRecurrenceError = (field: keyof typeof recurrenceErrors) => (submitted ? recurrenceErrors[field] : undefined);

  const toggleDay = (day: Weekday) =>
    setByDay((days) => (days.includes(day) ? days.filter((d) => d !== day) : [...days, day]));

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (isSubmitting) return;
    setSubmitted(true);
    if (title.trim() === '' || date === '' || (!isAllDay && time === '') || hasRecurrenceError) return;

    setIsSubmitting(true);
    setSubmitError(null);
    try {
      await onSubmit({
        kind,
        title: title.trim(),
        description: description.trim(),
        date,
        time: isAllDay ? ALL_DAY_TIME : time,
        eventType,
        reminderType,
        rrule: isRecurring
          ? buildRrule({ frequency, interval: intervalNumber ?? 1, byDay, end, until, count: countNumber ?? 1 })
          : null,
      });
      onClose();
    } catch (err) {
      console.error('Failed to save calendar entry:', err);
      setSubmitError(describeApiError(err, 'Nie udało się zapisać. Spróbuj ponownie.'));
      setIsSubmitting(false);
    }
  };

  return (
    <Modal onClose={onClose} maxWidth="max-w-2xl" contentClassName="p-8">
      <form onSubmit={handleSubmit} className="flex flex-col gap-5">
        <div className="text-center">
          <h2 className="text-2xl font-bold text-[#3A1A5C]">{heading}</h2>
          <p className="text-sm text-gray-400 mt-1">{subheading}</p>
        </div>

        <div className="mx-auto w-full max-w-sm">
          <SegmentedControl value={kind} onChange={setKind} options={kindOptions} />
        </div>

        <FormField label="Tytuł" icon={<FileText size={18} />} error={titleError}>
          <TextInput invalid={!!titleError} value={title} onChange={(e) => setTitle(e.target.value)} placeholder="Wpisz tytuł" />
        </FormField>

        <FormField label="Opis" icon={<AlignLeft size={18} />}>
          <TextArea
            rows={3}
            value={description}
            onChange={(e) => setDescription(e.target.value)}
            placeholder="Dodaj opis"
          />
        </FormField>

        <div className="grid grid-cols-1 sm:grid-cols-2 gap-5">
          <FormField label="Data" icon={<CalendarDays size={18} />} error={dateError}>
            <DatePicker invalid={!!dateError} value={date} onChange={setDate} />
          </FormField>
          <FormField label="Godzina" icon={<Clock size={18} />} error={timeError}>
            <TimePicker invalid={!!timeError} value={isAllDay ? '' : time} onChange={setTime} disabled={isAllDay} />
            {/* Set by the category: the backend has no all-day flag per entry */}
            {isAllDay && <span className="text-xs text-slate-500">Cały dzień</span>}
          </FormField>
        </div>

        <FormField label={kind === 'EVENT' ? 'Typ wydarzenia' : 'Typ przypomnienia'} icon={<Tag size={18} />}>
          {kind === 'EVENT' ? (
            <OptionCardGroup value={eventType} onChange={setEventType} options={eventTypeOptions} className="grid-cols-3" />
          ) : (
            <OptionCardGroup value={reminderType} onChange={setReminderType} options={reminderTypeOptions} className="grid-cols-3" />
          )}
        </FormField>

        <div className="flex items-start gap-3 border-t border-gray-100 pt-5">
          <IconTile tone="purple">
            <Repeat size={18} />
          </IconTile>
          <div className="flex-1 min-w-0">
            <div className="flex min-h-10 items-center justify-between gap-6">
              <p id="recurrence-label" className="text-sm font-semibold text-gray-700">
                Powtarza się?
              </p>
              <Switch checked={isRecurring} onChange={setIsRecurring} labelledBy="recurrence-label" />
            </div>

            <Collapse open={isRecurring}>
              <div className="mt-4 flex flex-col gap-4">
                <div>
                  <span className={subLabelClass}>Powtarzaj co</span>
                  <div className="flex items-center gap-2">
                    <div className="w-20">
                      <TextInput
                        type="number"
                        min={1}
                        aria-label="Odstęp"
                        invalid={!!showRecurrenceError('interval')}
                        value={intervalInput}
                        onChange={(e) => setIntervalInput(e.target.value)}
                        className="tabular-nums"
                      />
                    </div>
                    <Dropdown value={frequency} onChange={setFrequency} options={unitOptions} minWidth="min-w-[150px]" />
                  </div>
                  {showRecurrenceError('interval') && <p className={subErrorClass}>{showRecurrenceError('interval')}</p>}
                </div>

                {frequency === 'WEEKLY' && (
                  <div>
                    <span className={subLabelClass}>W dni</span>
                    <div role="group" aria-label="Dni tygodnia" className="grid grid-cols-7 gap-1.5">
                      {WEEKDAYS.map((day) => {
                        const active = byDay.includes(day);
                        return (
                          <button
                            key={day}
                            type="button"
                            aria-pressed={active}
                            onClick={() => toggleDay(day)}
                            className={`h-11 rounded-xl border text-sm font-semibold cursor-pointer transition-colors focus-visible:outline-none focus-visible:ring-4 focus-visible:ring-[#8873AD]/20 ${
                              active
                                ? 'border-[#6B4D8C] bg-[#F2F0F8] text-[#3A1A5C]'
                                : 'border-gray-200 bg-white text-gray-600 hover:border-gray-300'
                            }`}
                          >
                            {WEEKDAY_LABEL[day]}
                          </button>
                        );
                      })}
                    </div>
                    {byDay.length === 0 && (
                      <p className="mt-1.5 text-xs text-slate-500">Bez zaznaczonych dni – w ten sam dzień tygodnia co data.</p>
                    )}
                  </div>
                )}

                <div>
                  <span className={subLabelClass}>Kończy się</span>
                  <div className="flex flex-wrap items-center gap-2">
                    <Dropdown value={end} onChange={setEnd} options={recurrenceEndOptions} minWidth="min-w-[170px]" />
                    {end === 'UNTIL' && (
                      <div className="w-[260px] max-w-full">
                        <DatePicker invalid={!!showRecurrenceError('until')} value={until} onChange={setUntil} placement="top" />
                      </div>
                    )}
                    {end === 'COUNT' && (
                      <>
                        <div className="w-20">
                          <TextInput
                            type="number"
                            min={1}
                            aria-label="Liczba powtórzeń"
                            invalid={!!showRecurrenceError('count')}
                            value={count}
                            onChange={(e) => setCount(e.target.value)}
                            className="tabular-nums"
                          />
                        </div>
                        <span className="text-sm text-gray-600">{pluralPl(countNumber ?? 0, RECURRENCE_COUNT_UNIT)}</span>
                      </>
                    )}
                  </div>
                  {end === 'UNTIL' && showRecurrenceError('until') && <p className={subErrorClass}>{showRecurrenceError('until')}</p>}
                  {end === 'COUNT' && showRecurrenceError('count') && <p className={subErrorClass}>{showRecurrenceError('count')}</p>}
                </div>
              </div>
            </Collapse>
          </div>
        </div>

        {submitError && (
          <p role="alert" className="rounded-xl bg-[#F2F0F8] px-3.5 py-2.5 text-[13px] text-[#6B4D8C]">
            {submitError}
          </p>
        )}

        <div className="flex items-center justify-end gap-3 mt-4 pt-6 border-t border-gray-100">
          {footerStart && <div className="mr-auto">{footerStart}</div>}
          <SecondaryButton onClick={onClose}>Anuluj</SecondaryButton>
          <PrimaryButton type="submit" disabled={isSubmitting}>
            {isSubmitting ? 'Zapisywanie…' : 'Zapisz'}
          </PrimaryButton>
        </div>
      </form>
    </Modal>
  );
};

export const CalendarAddModal = ({ initialDate, onClose }: { initialDate: string; onClose: () => void }) => {
  const { addEntry } = useCalendar();
  return (
    <CalendarEntryModal
      heading="Dodaj do kalendarza"
      subheading="Utwórz wydarzenie lub przypomnienie"
      initialValues={emptyEntryValues(initialDate)}
      onSubmit={addEntry}
      onClose={onClose}
    />
  );
};
