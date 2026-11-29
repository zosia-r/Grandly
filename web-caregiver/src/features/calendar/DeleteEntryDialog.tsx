import { useState } from 'react';
import { CalendarOff, CalendarX } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { Modal, OptionCardGroup, PrimaryButton, SecondaryButton, type IconOption } from '../../components/ui';
import { describeApiError } from '../../api/errors';
import type { DeleteScope } from './calendar-data';

type SeriesScope = Exclude<DeleteScope, 'ALL'>;

const SCOPE_ICON: Record<SeriesScope, React.ReactNode> = {
  OCCURRENCE: <CalendarX size={24} />,
  SERIES: <CalendarOff size={24} />,
};

export const DeleteEntryDialog = ({
  title,
  isRecurring,
  past,
  isDone = false,
  onConfirm,
  onClose,
}: {
  title: string;
  isRecurring: boolean;
  // The entry has already taken place: deleting it removes only this entry, from the history too.
  // seriesLastDay (formatted): a series can also be ended, its last day being this one
  past?: { seriesLastDay?: string };
  // The entry was done: deleting it loses that
  isDone?: boolean;
  // Rejecting keeps the dialog open with an error message
  onConfirm: (scope: DeleteScope) => Promise<void>;
  onClose: () => void;
}) => {
  const { t } = useTranslation(['calendar', 'common']);
  const [scope, setScope] = useState<SeriesScope>('OCCURRENCE');
  const scopeOptions: IconOption<SeriesScope>[] = (Object.keys(SCOPE_ICON) as SeriesScope[]).map((value) => ({
    value,
    label: t(`delete.scope.${value}.label`),
    icon: SCOPE_ICON[value],
  }));
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [submitError, setSubmitError] = useState<string | null>(null);

  // A past entry of a series that has ended can only be removed itself
  const showScopes = isRecurring && (!past || past.seriesLastDay !== undefined);
  const endsSeries = showScopes && scope === 'SERIES';
  // Only removing the entry itself loses its "done"; ending or deleting the whole reminder keeps the history
  const removesOnlyThis = past ? !endsSeries : isRecurring && scope === 'OCCURRENCE';
  const hint = !past
    ? isRecurring
      ? t(`delete.scope.${scope}.hint`)
      : t('common:cannotUndo')
    : endsSeries
      ? t('delete.past.series', { date: past.seriesLastDay })
      : t('delete.past.occurrence');

  const handleConfirm = async () => {
    if (isSubmitting) return;
    setIsSubmitting(true);
    setSubmitError(null);
    try {
      await onConfirm(showScopes ? scope : 'OCCURRENCE');
    } catch (err) {
      console.error('Failed to delete calendar entry:', err);
      setSubmitError(describeApiError(err, t('delete.error')));
      setIsSubmitting(false);
    }
  };

  return (
    <Modal onClose={onClose} labelledBy="delete-entry-title" contentClassName="p-8">
      <div className="flex flex-col gap-5">
        <div className="text-center">
          <h2 id="delete-entry-title" className="text-xl font-bold text-[#3A1A5C]">
            {t('delete.title')}
          </h2>
          <p className="text-sm text-gray-500 mt-1 wrap-break-word">{t('common:quoted', { text: title })}</p>
        </div>

        <div className="flex flex-col gap-2">
          {showScopes && <OptionCardGroup value={scope} onChange={setScope} options={scopeOptions} className="grid-cols-2" />}
          <p className={showScopes ? 'text-xs text-slate-500' : 'text-sm text-center text-gray-600'}>{hint}</p>
          {isDone && removesOnlyThis && (
            <p className={showScopes ? 'text-xs text-slate-500' : 'text-sm text-center text-gray-600'}>{t('delete.past.done')}</p>
          )}
        </div>

        <div className="flex flex-col gap-3 pt-5 border-t border-gray-100">
          {submitError && (
            <p role="alert" className="text-right text-[13px] font-medium text-[#6B4D8C]">
              {submitError}
            </p>
          )}
          <div className="flex justify-end gap-3">
            <SecondaryButton onClick={onClose}>{t('common:cancel')}</SecondaryButton>
            <PrimaryButton onClick={handleConfirm} disabled={isSubmitting}>
              {isSubmitting ? t('common:deleting') : past && endsSeries ? t('delete.past.endSeries') : t('common:delete')}
            </PrimaryButton>
          </div>
        </div>
      </div>
    </Modal>
  );
};
