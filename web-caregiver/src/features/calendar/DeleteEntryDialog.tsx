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
  onConfirm,
  onClose,
}: {
  title: string;
  isRecurring: boolean;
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

  const handleConfirm = async () => {
    if (isSubmitting) return;
    setIsSubmitting(true);
    setSubmitError(null);
    try {
      await onConfirm(scope);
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

        {isRecurring ? (
          <div className="flex flex-col gap-2">
            <OptionCardGroup value={scope} onChange={setScope} options={scopeOptions} className="grid-cols-2" />
            <p className="text-xs text-slate-500">{t(`delete.scope.${scope}.hint`)}</p>
          </div>
        ) : (
          <p className="text-sm text-center text-gray-600">{t('common:cannotUndo')}</p>
        )}

        {submitError && (
          <p role="alert" className="rounded-xl bg-[#F2F0F8] px-3.5 py-2.5 text-[13px] text-[#6B4D8C]">
            {submitError}
          </p>
        )}

        <div className="flex justify-end gap-3 pt-5 border-t border-gray-100">
          <SecondaryButton onClick={onClose}>{t('common:cancel')}</SecondaryButton>
          <PrimaryButton onClick={handleConfirm} disabled={isSubmitting}>
            {isSubmitting ? t('common:deleting') : t('common:delete')}
          </PrimaryButton>
        </div>
      </div>
    </Modal>
  );
};
