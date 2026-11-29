import { useEffect, useRef, useState, type ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { Activity, CalendarDays, Clock, FileText, Footprints, Gift, Info, Lock, MoreHorizontal, Pill as PillIcon, Repeat, Stethoscope, Tag } from 'lucide-react';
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
import { DatePicker } from './DatePicker';
import { EndSeriesDialog } from './EndSeriesDialog';
import { formatDisplayDate } from './calendar-utils';
import { addDaysToKey, timeInZone } from '../seniors/senior-time';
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
} from '../../validation/datetime';
import {
  ALL_DAY_TIME,
  EVENT_TYPES,
  RECURRENCE_ENDS,
  RECURRENCE_FREQUENCIES,
  REMINDER_TYPES,
  WEEKDAYS,
  buildRrule,
  emptyEntryValues,
  endRruleBefore,
  entryCategoryCode,
  parseRrule,
  seriesChangesStart,
  seriesUntil,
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

const formatDayKey = (key: string) => {
  const [y, m, d] = key.split('-').map(Number);
  return formatDisplayDate(new Date(y, m - 1, d));
};

const Notice = ({ icon, children }: { icon: ReactNode; children: ReactNode }) => (
  <p role="note" className="flex items-start gap-2.5 rounded-xl bg-[#F2F0F8] px-3.5 py-2.5 text-[13px] leading-relaxed text-[#4B2F6B]">
    <span className="mt-0.5 flex-shrink-0 text-[#6B4D8C]">{icon}</span>
    <span>{children}</span>
  </p>
);

const subLabelClass = 'mb-1.5 block text-[13px] font-medium text-slate-600';
const subErrorClass = `mt-1.5 ${errorTextClass}`;

const shakeKeyframes = `
@keyframes form-shake {
  0%, 100% { transform: translateX(0); }
  20%, 60% { transform: translateX(-6px); }
  40%, 80% { transform: translateX(6px); }
}
`;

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
  // Why the entry cannot be edited (it has already happened or was deleted): the form is read-only
  lockedNotice?: string;
  // The series was opened from an entry that has already taken place: says what the changes cover
  fromPastOccurrence?: boolean;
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
  lockedNotice,
  fromPastOccurrence = false,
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
  // Bumped on every rejected save: shakes the button and moves to the first error
  const [failedAttempts, setFailedAttempts] = useState(0);
  const [isEndSeriesOpen, setIsEndSeriesOpen] = useState(false);
  const formRef = useRef<HTMLFormElement>(null);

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
  const minDate = allowPastDate ? undefined : todayKey(timeZone, now);
  const maxDate = maxDateKey(timeZone, now);
  const today = todayKey(timeZone, now);
  const isLocked = lockedNotice !== undefined;

  // A series that has begun: its changes apply from now on, the entries already past stay.
  // changesStart is the first day that can still change, for the last day of an ended series
  const changesStart =
    mode === 'edit' && initialValues.isRecurring && initialValues.date <= today
      ? seriesChangesStart({ initialTime: initialValues.time, time, isAllDay, timeZone, now })
      : null;
  // Switching repetition off for it ends the series instead of moving it all to its first day
  const endsSeries = changesStart !== null && !isRecurring && initialValues.date < changesStart;
  // A series that has already ended; it is resumed by changing its end
  const initialUntil = seriesUntil(initialValues.rrule);
  const endedOn = mode === 'edit' && initialUntil !== null && initialUntil < today ? initialUntil : null;
  const keepsEnd = endedOn !== null && end === 'UNTIL' && until === initialUntil;

  let notice: { icon: ReactNode; text: string } | null = null;
  if (lockedNotice) {
    notice = { icon: <Lock size={15} />, text: lockedNotice };
  } else if (endedOn && (keepsEnd || !isRecurring)) {
    notice = { icon: <Info size={15} />, text: t('edit.endedHint', { date: formatDayKey(endedOn) }) };
  } else if (changesStart && endsSeries) {
    notice = { icon: <Info size={15} />, text: t('edit.endsSeriesHint', { date: formatDayKey(addDaysToKey(changesStart, -1)) }) };
  } else if (changesStart && fromPastOccurrence) {
    // What today looks like after a change of the time, if the series has an entry today
    const nowTime = timeInZone(new Date(now).toISOString(), timeZone);
    const timeChanged = !isAllDay && time !== '' && time !== initialValues.time;
    const oldPassed = initialValues.time <= nowTime;
    const newPassed = time <= nowTime;
    const todayText = !timeChanged
      ? ''
      : oldPassed && !newPassed
        ? t('edit.extraTodayHint', { time })
        : !oldPassed && newPassed
          ? t('edit.skippedTodayHint', { time: initialValues.time })
          : '';
    notice = { icon: <Info size={15} />, text: [t('edit.fromNowHint'), todayText].filter(Boolean).join(' ') };
  }

  const errors = {
    title: validateEntryTitle(title),
    date: validateEntryDate({ date, timeZone, now, allowPast: allowPastDate }),
    time: validateEntryTime({ date, time, isAllDay, timeZone, now, allowPast: startUnchanged }),
  };
  const recurrenceErrors = isRecurring
    ? validateRecurrence({ frequency, interval: intervalInput, end, until, count, date, timeZone, now, allowPastUntil: keepsEnd })
    : {};
  const hasError = Object.values(errors).some(Boolean) || Object.values(recurrenceErrors).some(Boolean);
  const showError = (field: keyof typeof errors) => (submitted ? errors[field] : undefined);
  const titleError = showError('title');
  const dateError = showError('date');
  const timeError = showError('time');
  const showRecurrenceError = (field: keyof typeof recurrenceErrors) => (submitted ? recurrenceErrors[field] : undefined);

  const toggleDay = (day: Weekday) =>
    setByDay((days) => (days.includes(day) ? days.filter((d) => d !== day) : [...days, day]));

  const save = async () => {
    setIsSubmitting(true);
    setSubmitError(null);
    try {
      let rrule: string | null = null;
      if (isRecurring) {
        rrule = buildRrule({ frequency, interval: intervalNumber ?? 1, byDay, end, until, count: countNumber ?? 1 });
      } else if (endsSeries && initialValues.rrule) {
        // The last day is the one before the changes start; a series that has ended already stays as it was
        rrule = endedOn ? initialValues.rrule : endRruleBefore(initialValues.rrule, changesStart!);
      }
      await onSubmit({
        kind,
        title: sanitizeText(title),
        // The form no longer edits the description: an existing one is kept as it was
        description: sanitizeMultilineText(initialValues.description),
        date,
        time: isAllDay ? ALL_DAY_TIME : time,
        eventType,
        reminderType,
        rrule,
      });
      onClose();
    } catch (err) {
      console.error('Failed to save calendar entry:', err);
      setSubmitError(describeApiError(err, t('form.saveError')));
      setIsSubmitting(false);
    }
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (isSubmitting || isLocked) return;
    setSubmitted(true);
    const submitTime = currentTime();
    setNow(submitTime);
    const timeNowError = validateEntryTime({ date, time, isAllDay, timeZone, now: submitTime, allowPast: startUnchanged });
    if (hasError || timeNowError) {
      setFailedAttempts((n) => n + 1);
      return;
    }
    // Ending a running series is asked about first, with what happens to its entries
    if (endsSeries && !endedOn) {
      setIsEndSeriesOpen(true);
      return;
    }
    await save();
  };

  useEffect(() => {
    if (failedAttempts === 0) return;
    const firstInvalid = formRef.current?.querySelector<HTMLElement>('[aria-invalid="true"]');
    firstInvalid?.scrollIntoView({ behavior: 'smooth', block: 'center' });
    firstInvalid?.focus({ preventScroll: true });
  }, [failedAttempts]);

  const showErrorSummary = submitted && hasError;

  return (
    <Modal onClose={onClose} maxWidth="max-w-2xl" contentClassName="p-8">
      <form ref={formRef} onSubmit={handleSubmit} noValidate className="flex flex-col gap-5">
        <style>{shakeKeyframes}</style>
        <div className="text-center">
          <h2 className="text-2xl font-bold text-[#3A1A5C]">{heading}</h2>
          <p className="text-sm text-gray-400 mt-1">{subheading}</p>
        </div>

        {notice && <Notice icon={notice.icon}>{notice.text}</Notice>}

        {/* A locked entry is only shown: every control inside is disabled */}
        <fieldset disabled={isLocked} className="flex min-w-0 flex-col gap-5">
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
        </fieldset>

        {/* Below the divider, right above the buttons */}
        <div className="mt-4 flex flex-col gap-4 border-t border-gray-100 pt-6">
        {(showErrorSummary || submitError) && (
          <div className="flex flex-col gap-1 text-right">
            {showErrorSummary && (
              <p role="alert" className="text-[13px] font-medium text-[#6B4D8C]">
                {t('form.fixErrors')}
              </p>
            )}
            {submitError && (
              <p role="alert" className="text-[13px] font-medium text-[#6B4D8C]">
                {submitError}
              </p>
            )}
          </div>
        )}

        <div className="flex items-center justify-end gap-3">
          {footerStart && <div className="mr-auto">{footerStart}</div>}
          {isLocked ? (
            <PrimaryButton onClick={onClose}>{t('common:close')}</PrimaryButton>
          ) : (
            <>
              <SecondaryButton onClick={onClose}>{t('common:cancel')}</SecondaryButton>
              <PrimaryButton
                key={failedAttempts}
                type="submit"
                disabled={isSubmitting}
                className={failedAttempts > 0 ? 'animate-[form-shake_400ms_ease-in-out] motion-reduce:animate-none' : ''}
              >
                {isSubmitting ? t('common:saving') : t('common:save')}
              </PrimaryButton>
            </>
          )}
        </div>
        </div>
      </form>

      {isEndSeriesOpen && changesStart && (
        <EndSeriesDialog
          title={sanitizeText(title)}
          lastDay={formatDayKey(addDaysToKey(changesStart, -1))}
          onConfirm={() => {
            setIsEndSeriesOpen(false);
            void save();
          }}
          onClose={() => setIsEndSeriesOpen(false)}
        />
      )}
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
