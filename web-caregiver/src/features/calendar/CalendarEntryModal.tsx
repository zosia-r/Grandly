import { useState, type ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { Activity, CalendarDays, Clock, FileText, Footprints, Gift, MoreHorizontal, Pill as PillIcon, Repeat, Stethoscope, Tag } from 'lucide-react';
import {
  Modal,
  FormField,
  TextInput,
  TimeInput,
  errorTextClass,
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
import { FixErrorsNotice, SubmitErrorNotice } from '../../components/form-feedback';
import { shakeClass, useFocusOnInvalid, useInvalidSubmit } from '../../hooks/useFormFeedback';
import { addDaysToKey, timeInZone } from '../../utils/time-zone';
import { minutesToTime, timeToMinutes } from '../../validation/time';
import { DatePicker } from './DatePicker';
import { useCalendar } from './calendar-context';
import { useSeniors } from '../seniors/seniors-context';
import {
  ENTRY_TITLE_MAX_LENGTH,
  sanitizeMultilineText,
  sanitizeText,
  validateEntryTitle,
} from '../../validation/text';
import {
  MAX_INTERVAL,
  currentTime,
  MAX_RECURRENCE_COUNT,
  maxDateKey,
  parseWholeNumber,
  todayKey,
  validateEntryDate,
  validateEntryTime,
  validateRecurrence,
} from './calendar-validation';
import {
  ALL_DAY_TIME,
  EVENT_TYPES,
  RECURRENCE_ENDS,
  RECURRENCE_FREQUENCIES,
  REMINDER_TYPES,
  WEEKDAYS,
  buildRrule,
  emptyEntryValues,
  entryCategoryCode,
  parseRrule,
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

const ENTRY_KINDS: EntryKind[] = ['EVENT', 'REMINDER'];

const EVENT_TYPE_ICON: Record<EventType, ReactNode> = {
  DOCTOR: <Stethoscope size={24} />,
  BIRTHDAY: <Gift size={24} />,
  OTHER: <MoreHorizontal size={24} />,
};

const REMINDER_TYPE_ICON: Record<ReminderType, ReactNode> = {
  MEASUREMENT: <Activity size={24} />,
  MEDICATION: <PillIcon size={24} />,
  OTHER: <Footprints size={24} />,
};

const subLabelClass = 'mb-1.5 block text-[13px] font-medium text-slate-600';
const subErrorClass = `mt-1.5 ${errorTextClass}`;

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
  // 'edit' allows keeping a start date that has already passed, e.g. a series started last month
  mode: 'create' | 'edit';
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
  mode,
  onSubmit,
  onClose,
  footerStart,
}: CalendarEntryModalProps) => {
  const { t } = useTranslation(['calendar', 'common']);
  const { categories } = useCalendar();
  const { selectedSenior } = useSeniors();
  const timeZone = selectedSenior?.timezone ?? Intl.DateTimeFormat().resolvedOptions().timeZone;
  const [initialRecurrence] = useState(() => recurrenceDefaults(initialValues.rrule));
  const [kind, setKind] = useState<EntryKind>(initialValues.kind);
  const [title, setTitle] = useState(initialValues.title);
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
  // Every rejected save shakes the button and moves to the first error
  const { invalidAttempts, reportInvalid } = useInvalidSubmit();
  const { formRef } = useFocusOnInvalid(invalidAttempts);

  const isAllDay = categories.find((c) => c.code === entryCategoryCode({ kind, eventType, reminderType }))?.all_day ?? false;

  const intervalNumber = parseWholeNumber(intervalInput);
  const countNumber = parseWholeNumber(count);
  const unitOptions: Option<RecurrenceFrequency>[] = RECURRENCE_FREQUENCIES.map((value) => ({
    value,
    label: t(`recurrence.unit.${value}`, { count: intervalNumber || 1 }),
  }));
  const kindOptions: Option<EntryKind>[] = ENTRY_KINDS.map((value) => ({ value, label: t(`kind.${value}`) }));
  const eventTypeOptions: IconOption<EventType>[] = EVENT_TYPES.map((value) => ({
    value,
    label: t(`eventType.${value}`),
    icon: EVENT_TYPE_ICON[value],
  }));
  const reminderTypeOptions: IconOption<ReminderType>[] = REMINDER_TYPES.map((value) => ({
    value,
    label: t(`reminderType.${value}`),
    icon: REMINDER_TYPE_ICON[value],
  }));
  const recurrenceEndOptions: Option<RecurrenceEnd>[] = RECURRENCE_ENDS.map((value) => ({
    value,
    label: t(`recurrence.end.${value}`),
  }));

  const [now, setNow] = useState(currentTime);
  const startUnchanged = mode === 'edit' && date === initialValues.date && (isAllDay || time === initialValues.time);
  const allowPastDate = mode === 'edit' && date === initialValues.date;
  // Past days are greyed out also when editing a series that started earlier: its start date can
  // stay (allowPastDate), but a new one must not be in the past. A birthday (all-day) cannot be
  // planned for today, see validateEntryDate
  const minDate = isAllDay ? addDaysToKey(todayKey(timeZone, now), 1) : todayKey(timeZone, now);
  const maxDate = maxDateKey(timeZone, now);
  // Today the times that have passed cannot be picked: from the next minute on
  const nowInZone = timeInZone(new Date(now).toISOString(), timeZone);
  const minTime =
    !startUnchanged && date === todayKey(timeZone, now) && nowInZone < '23:59'
      ? minutesToTime(timeToMinutes(nowInZone) + 1)
      : undefined;

  const errors = {
    title: validateEntryTitle(title),
    date: validateEntryDate({ date, timeZone, now, allowPast: allowPastDate, isAllDay }),
    time: validateEntryTime({ date, time, isAllDay, timeZone, now, allowPast: startUnchanged }),
  };
  const recurrenceErrors = isRecurring
    ? validateRecurrence({ frequency, interval: intervalInput, end, until, count, date, timeZone, now })
    : {};
  const hasError = Object.values(errors).some(Boolean) || Object.values(recurrenceErrors).some(Boolean);
  const showError = (field: keyof typeof errors) => (submitted ? errors[field] : undefined);
  const titleError = showError('title');
  // A birthday for today is said at once, not only after saving: the date was fine a moment ago
  const birthdayToday = !allowPastDate && isAllDay && date === todayKey(timeZone, now);
  const dateError = birthdayToday ? errors.date : showError('date');
  const timeError = showError('time');
  const showRecurrenceError = (field: keyof typeof recurrenceErrors) => (submitted ? recurrenceErrors[field] : undefined);

  const toggleDay = (day: Weekday) =>
    setByDay((days) => (days.includes(day) ? days.filter((d) => d !== day) : [...days, day]));

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (isSubmitting) return;
    setSubmitted(true);
    // A new attempt: the server's answer to the previous one no longer applies
    setSubmitError(null);
    const submitTime = currentTime();
    setNow(submitTime);
    const timeNowError = validateEntryTime({ date, time, isAllDay, timeZone, now: submitTime, allowPast: startUnchanged });
    if (hasError || timeNowError) {
      reportInvalid();
      return;
    }

    setIsSubmitting(true);
    try {
      await onSubmit({
        kind,
        title: sanitizeText(title),
        // The form no longer edits the description: an existing one is kept as it was
        description: sanitizeMultilineText(initialValues.description),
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
      setSubmitError(describeApiError(err, t('form.saveError')));
      setIsSubmitting(false);
    }
  };

  const showErrorSummary = submitted && hasError;

  return (
    <Modal onClose={onClose} maxWidth="max-w-2xl" contentClassName="p-8">
      <form ref={formRef} onSubmit={handleSubmit} noValidate className="flex flex-col gap-5">
        <div className="text-center">
          <h2 className="text-2xl font-bold text-[#3A1A5C]">{heading}</h2>
          <p className="text-sm text-gray-400 mt-1">{subheading}</p>
        </div>

        <div className="mx-auto w-full max-w-sm">
          <SegmentedControl value={kind} onChange={setKind} options={kindOptions} />
        </div>

        <FormField label={t('form.title')} icon={<FileText size={18} />} error={titleError}>
          <TextInput invalid={!!titleError} maxLength={ENTRY_TITLE_MAX_LENGTH} value={title} onChange={(e) => setTitle(e.target.value)} placeholder={t('form.titlePlaceholder')} />
        </FormField>


        <div className="grid grid-cols-1 sm:grid-cols-2 gap-5">
          <FormField label={t('form.date')} icon={<CalendarDays size={18} />} error={dateError}>
            <DatePicker invalid={!!dateError} value={date} onChange={setDate} minDate={minDate} maxDate={maxDate} />
          </FormField>
          <FormField label={t('form.time')} icon={<Clock size={18} />} error={timeError}>
            <TimeInput
              invalid={!!timeError}
              value={isAllDay ? '' : time}
              onChange={setTime}
              disabled={isAllDay}
              stepMinutes={5}
              minTime={minTime}
              onOpen={() => setNow(currentTime())}
              aria-label={t('form.time')}
            />
            {/* Set by the category: the backend has no all-day flag per entry */}
            {isAllDay && <span className="text-xs text-slate-500">{t('allDay')}</span>}
          </FormField>
        </div>

        <FormField label={kind === 'EVENT' ? t('form.eventType') : t('form.reminderType')} icon={<Tag size={18} />}>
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
                {t('recurrence.toggle')}
              </p>
              <Switch checked={isRecurring} onChange={setIsRecurring} labelledBy="recurrence-label" />
            </div>

            <Collapse open={isRecurring}>
              <div className="mt-4 flex flex-col gap-4">
                <div>
                  <span className={subLabelClass}>{t('recurrence.every')}</span>
                  <div className="flex items-center gap-2">
                    <div className="w-20">
                      <TextInput
                        type="number"
                        min={1}
                        max={MAX_INTERVAL[frequency]}
                        step={1}
                        aria-label={t('recurrence.interval')}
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
                    <span className={subLabelClass}>{t('recurrence.onDays')}</span>
                    <div role="group" aria-label={t('recurrence.weekdays')} className="grid grid-cols-7 gap-1.5">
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
                            {t(`weekday.${day}`)}
                          </button>
                        );
                      })}
                    </div>
                    {byDay.length === 0 && (
                      <p className="mt-1.5 text-xs text-slate-500">{t('recurrence.noDaysHint')}</p>
                    )}
                  </div>
                )}

                <div>
                  <span className={subLabelClass}>{t('recurrence.ends')}</span>
                  <div className="flex flex-wrap items-center gap-2">
                    <Dropdown value={end} onChange={setEnd} options={recurrenceEndOptions} minWidth="min-w-[170px]" />
                    {end === 'UNTIL' && (
                      <div className="w-[260px] max-w-full">
                        <DatePicker
                          invalid={!!showRecurrenceError('until')}
                          value={until}
                          onChange={setUntil}
                          placement="top"
                          minDate={[date, todayKey(timeZone, now)].filter(Boolean).sort().at(-1)}
                          maxDate={maxDate}
                        />
                      </div>
                    )}
                    {end === 'COUNT' && (
                      <>
                        <div className="w-20">
                          <TextInput
                            type="number"
                            min={1}
                            max={MAX_RECURRENCE_COUNT}
                            step={1}
                            aria-label={t('recurrence.count')}
                            invalid={!!showRecurrenceError('count')}
                            value={count}
                            onChange={(e) => setCount(e.target.value)}
                            className="tabular-nums"
                          />
                        </div>
                        <span className="text-sm text-gray-600">{t('recurrence.countUnit', { count: countNumber ?? 0 })}</span>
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

        <FixErrorsNotice show={showErrorSummary} />
        <SubmitErrorNotice message={submitError} />

        <div className="flex items-center justify-end gap-3 mt-4 pt-6 border-t border-gray-100">
          {footerStart && <div className="mr-auto">{footerStart}</div>}
          <SecondaryButton onClick={onClose}>{t('common:cancel')}</SecondaryButton>
          <PrimaryButton
            key={invalidAttempts}
            type="submit"
            disabled={isSubmitting}
            className={invalidAttempts > 0 ? shakeClass : ''}
          >
            {isSubmitting ? t('common:saving') : t('common:save')}
          </PrimaryButton>
        </div>
      </form>
    </Modal>
  );
};

export const CalendarAddModal = ({ initialDate, onClose }: { initialDate: string; onClose: () => void }) => {
  const { t } = useTranslation('calendar');
  const { addEntry } = useCalendar();
  const { selectedSenior } = useSeniors();
  const today = todayKey(selectedSenior?.timezone ?? Intl.DateTimeFormat().resolvedOptions().timeZone);
  // A day in the past is selected in the calendar: a new entry starts today instead
  return (
    <CalendarEntryModal
      heading={t('add.title')}
      subheading={t('add.subtitle')}
      initialValues={emptyEntryValues(initialDate < today ? today : initialDate)}
      mode="create"
      onSubmit={addEntry}
      onClose={onClose}
    />
  );
};
