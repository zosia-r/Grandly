import { useState } from 'react';
import { CalendarOff, CalendarX } from 'lucide-react';
import { Modal, OptionCardGroup, PrimaryButton, SecondaryButton, type IconOption } from '../../components/ui';
import { describeApiError } from '../../api/errors';
import type { DeleteScope } from './calendar-data';

type SeriesScope = Exclude<DeleteScope, 'ALL'>;

const scopeOptions: IconOption<SeriesScope>[] = [
  { value: 'OCCURRENCE', label: 'Tylko to wystąpienie', icon: <CalendarX size={24} /> },
  { value: 'SERIES', label: 'Zakończ serię', icon: <CalendarOff size={24} /> },
];

const SCOPE_HINT: Record<SeriesScope, string> = {
  OCCURRENCE: 'Pozostałe wystąpienia zostaną bez zmian. Jeszcze niezapisywane – po odświeżeniu strony wystąpienie wróci.',
  SERIES: 'To i wszystkie kolejne wystąpienia zostaną usunięte. Wcześniejsze pozostaną w historii.',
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
  const [scope, setScope] = useState<SeriesScope>('OCCURRENCE');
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
      setSubmitError(describeApiError(err, 'Nie udało się usunąć. Spróbuj ponownie.'));
      setIsSubmitting(false);
    }
  };

  return (
    <Modal onClose={onClose} labelledBy="delete-entry-title" contentClassName="p-8">
      <div className="flex flex-col gap-5">
        <div className="text-center">
          <h2 id="delete-entry-title" className="text-xl font-bold text-[#3A1A5C]">
            Usunąć z kalendarza?
          </h2>
          <p className="text-sm text-gray-500 mt-1 wrap-break-word">„{title}”</p>
        </div>

        {isRecurring ? (
          <div className="flex flex-col gap-2">
            <OptionCardGroup value={scope} onChange={setScope} options={scopeOptions} className="grid-cols-2" />
            <p className="text-xs text-slate-500">{SCOPE_HINT[scope]}</p>
          </div>
        ) : (
          <p className="text-sm text-center text-gray-600">Tej operacji nie można cofnąć.</p>
        )}

        {submitError && (
          <p role="alert" className="rounded-xl bg-[#F2F0F8] px-3.5 py-2.5 text-[13px] text-[#6B4D8C]">
            {submitError}
          </p>
        )}

        <div className="flex justify-end gap-3 pt-5 border-t border-gray-100">
          <SecondaryButton onClick={onClose}>Anuluj</SecondaryButton>
          <PrimaryButton onClick={handleConfirm} disabled={isSubmitting}>
            {isSubmitting ? 'Usuwanie…' : 'Usuń'}
          </PrimaryButton>
        </div>
      </div>
    </Modal>
  );
};
