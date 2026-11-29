import { useEffect, useState } from 'react';
import { Trash2 } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { i18n } from '../../i18n';
import { LoadingState, Modal, PrimaryButton, SecondaryButton } from '../../components/ui';
import { describeApiError } from '../../api/errors';
import { getReminder, type Reminder } from '../../api/reminders';
import { useCalendar } from './calendar-context';
import { CalendarEntryModal } from './CalendarEntryModal';
import { DeleteEntryDialog } from './DeleteEntryDialog';
import { isOneTimeOver, reminderToEntryValues, seriesChangesStart, seriesUntil, type DailyPlanItem } from './calendar-data';
import { formatDisplayDate } from './calendar-utils';
import { addDaysToKey } from '../seniors/senior-time';
import { useSeniors } from '../seniors/seniors-context';
import { currentTime } from '../../validation/datetime';

// Edits the whole reminder behind one entry of the daily plan, or deletes it
export const CalendarEditModal = ({ item, onClose }: { item: DailyPlanItem; onClose: () => void }) => {
  const { t } = useTranslation(['calendar', 'common']);
  const { updateEntry, deleteEntry, categories } = useCalendar();
  const { selectedSenior } = useSeniors();
  const timeZone = selectedSenior?.timezone ?? Intl.DateTimeFormat().resolvedOptions().timeZone;
  const [attempt, setAttempt] = useState(0);
  const [result, setResult] = useState<{ attempt: number; reminder: Reminder | null; error: string | null } | null>(null);
  const [isDeleteOpen, setIsDeleteOpen] = useState(false);
  // When the modal was opened; a one-time entry that passes while it is open is caught by the backend
  const [now] = useState(currentTime);

  useEffect(() => {
    let cancelled = false;
    getReminder(item.reminderId)
      .then((reminder) => !cancelled && setResult({ attempt, reminder, error: null }))
      .catch((err) => {
        if (cancelled) return;
        console.error('Failed to load reminder:', err);
        setResult({ attempt, reminder: null, error: describeApiError(err, i18n.t('errors:load.entry')) });
      });
    return () => {
      cancelled = true;
    };
  }, [item.reminderId, attempt]);

  const current = result?.attempt === attempt ? result : null;
  const reminder = current?.reminder;

  if (!reminder) {
    return (
      <Modal onClose={onClose} contentClassName="p-8">
        {current?.error ? (
          <div className="flex flex-col gap-5">
            <p role="alert" className="rounded-xl bg-[#F2F0F8] px-3.5 py-2.5 text-[13px] text-[#6B4D8C]">
              {current.error}
            </p>
            <div className="flex justify-end gap-3">
              <SecondaryButton onClick={onClose}>{t('common:close')}</SecondaryButton>
              <PrimaryButton onClick={() => setAttempt((a) => a + 1)}>{t('common:retry')}</PrimaryButton>
            </div>
          </div>
        ) : (
          <LoadingState text={t('edit.loading')} />
        )}
      </Modal>
    );
  }

  const initialValues = reminderToEntryValues(reminder, item.categoryCode);
  const isRecurring = reminder.rrule !== null;
  const isAllDay = categories.find((c) => c.code === item.categoryCode)?.all_day ?? item.allDay ?? false;
  // A one-time entry that has already happened is history, as is anything deleted: shown, not edited
  const isDeleted = !reminder.is_active;
  const isPast = !isRecurring && isOneTimeOver({ ...initialValues, isAllDay, timeZone, now });
  const lockedNotice = isDeleted ? t('edit.deletedHint') : isPast ? t('edit.pastHint') : undefined;
  // The clicked entry of a series has already taken place: the form says it stays as it was
  const isPastOccurrence =
    isRecurring && isOneTimeOver({ date: item.date, time: item.scheduledTime, isAllDay, timeZone, now });
  // From a past entry of a series, deleting ends the series from the first day that can still
  // change (today or tomorrow): the entries that have taken place stay in the history
  const seriesEndsFrom = isPastOccurrence
    ? seriesChangesStart({ initialTime: initialValues.time, time: initialValues.time, isAllDay, timeZone, now })
    : null;
  const until = seriesUntil(reminder.rrule);
  const hasEnded = until !== null && seriesEndsFrom !== null && until < seriesEndsFrom;
  // A past entry is removed by itself (cancelled), from the history too. A deleted reminder's
  // entries cannot be changed any more
  const canDelete = !isDeleted;
  const lastDay = seriesEndsFrom ? addDaysToKey(seriesEndsFrom, -1) : null;

  return (
    <>
      <CalendarEntryModal
        heading={lockedNotice ? t('edit.viewTitle') : t('edit.title')}
        subheading={
          lockedNotice
            ? item.title
            : isRecurring
              ? t('edit.seriesHint')
              : initialValues.kind === 'EVENT' ? t('edit.eventHint') : t('edit.reminderHint')
        }
        lockedNotice={lockedNotice}
        fromPastOccurrence={isPastOccurrence}
        initialValues={initialValues}
        mode="edit"
        onSubmit={(input) => updateEntry(reminder, input)}
        onClose={onClose}
        footerStart={
          canDelete ? (
            <button
              type="button"
              onClick={() => setIsDeleteOpen(true)}
              className="flex items-center gap-2 rounded-xl px-3 py-2.5 text-sm font-semibold text-slate-500 cursor-pointer transition-colors hover:bg-[#F2F0F8] hover:text-[#6B4D8C] focus-visible:outline-none focus-visible:ring-4 focus-visible:ring-[#8873AD]/20"
            >
              <Trash2 size={16} />
              {t('common:delete')}
            </button>
          ) : undefined
        }
      />

      {isDeleteOpen && (
        <DeleteEntryDialog
          title={item.title}
          isRecurring={isRecurring}
          past={
            isPast || isPastOccurrence
              ? { seriesLastDay: lastDay && !hasEnded ? formatDisplayDate(new Date(`${lastDay}T00:00:00`)) : undefined }
              : undefined
          }
          isDone={item.isCompleted}
          onConfirm={async (scope) => {
            if (isPast || isPastOccurrence) {
              // Only the entry itself, or the rest of the series from the first day that can still change
              if (scope === 'SERIES' && seriesEndsFrom) await deleteEntry(reminder, item, 'SERIES', seriesEndsFrom);
              else await deleteEntry(reminder, item, 'OCCURRENCE');
            } else {
              await deleteEntry(reminder, item, isRecurring ? scope : 'ALL');
            }
            onClose();
          }}
          onClose={() => setIsDeleteOpen(false)}
        />
      )}
    </>
  );
};
