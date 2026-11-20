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
import { reminderToEntryValues, type DailyPlanItem } from './calendar-data';

// Edits the whole reminder behind one entry of the daily plan, or deletes it
export const CalendarEditModal = ({ item, onClose }: { item: DailyPlanItem; onClose: () => void }) => {
  const { t } = useTranslation(['calendar', 'common']);
  const { updateEntry, deleteEntry } = useCalendar();
  const [attempt, setAttempt] = useState(0);
  const [result, setResult] = useState<{ attempt: number; reminder: Reminder | null; error: string | null } | null>(null);
  const [isDeleteOpen, setIsDeleteOpen] = useState(false);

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

  return (
    <>
      <CalendarEntryModal
        heading={t('edit.title')}
        subheading={
          isRecurring
            ? t('edit.seriesHint')
            : initialValues.kind === 'EVENT' ? t('edit.eventHint') : t('edit.reminderHint')
        }
        initialValues={initialValues}
        mode="edit"
        onSubmit={(input) => updateEntry(reminder, input)}
        onClose={onClose}
        footerStart={
          <button
            type="button"
            onClick={() => setIsDeleteOpen(true)}
            className="flex items-center gap-2 rounded-xl px-3 py-2.5 text-sm font-semibold text-slate-500 cursor-pointer transition-colors hover:bg-[#F2F0F8] hover:text-[#6B4D8C] focus-visible:outline-none focus-visible:ring-4 focus-visible:ring-[#8873AD]/20"
          >
            <Trash2 size={16} />
            {t('common:delete')}
          </button>
        }
      />

      {isDeleteOpen && (
        <DeleteEntryDialog
          title={item.title}
          isRecurring={isRecurring}
          onConfirm={async (scope) => {
            await deleteEntry(reminder, item, isRecurring ? scope : 'ALL');
            onClose();
          }}
          onClose={() => setIsDeleteOpen(false)}
        />
      )}
    </>
  );
};
