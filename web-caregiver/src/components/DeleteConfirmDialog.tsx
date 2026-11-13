import { useState } from 'react';
import { Modal, SecondaryButton, DangerButton, TextInput } from '../../components/ui';
import { ApiError, RECENT_LOGIN_REQUIRED } from '../../api/client';
import { describeApiError } from '../../api/errors';
import { getSeniorFullName, type Senior } from './seniors-data';

const DELETED_DATA = [
  'przypomnienia i leki',
  'wydarzenia w kalendarzu',
  'powiadomienia',
  'dane telemetryczne',
  'nagrania audio',
];

// Closing the Google sign-in popup that confirms the caregiver's identity
const POPUP_CANCELLED_ERRORS = ['auth/popup-closed-by-user', 'auth/cancelled-popup-request', 'auth/user-cancelled'];
const POPUP_BLOCKED_ERROR = 'auth/popup-blocked';

const describeDeleteError = (err: unknown): string => {
  const code = (err as { code?: string }).code;
  const needsSignIn = err instanceof ApiError && err.detail === RECENT_LOGIN_REQUIRED;
  if (needsSignIn || (code && POPUP_CANCELLED_ERRORS.includes(code))) return 'Zaloguj się ponownie, aby potwierdzić usunięcie profilu.';
  if (code === POPUP_BLOCKED_ERROR) return 'Przeglądarka zablokowała okno logowania. Zezwól na wyskakujące okna i spróbuj ponownie.';
  return describeApiError(err, 'Nie udało się usunąć profilu. Spróbuj ponownie.');
};

// Deleting is enabled only once the senior's full name is typed in
export const DeleteSeniorDialog = ({
  senior,
  onConfirm,
  onClose,
}: {
  senior: Senior;
  // Rejecting keeps the dialog open with an error message
  onConfirm: () => Promise<void>;
  onClose: () => void;
}) => {
  const [confirmation, setConfirmation] = useState('');
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [submitError, setSubmitError] = useState<string | null>(null);
  const fullName = getSeniorFullName(senior);
  const isConfirmed = confirmation.trim() === fullName;

  const handleConfirm = async () => {
    if (!isConfirmed || isSubmitting) return;
    setIsSubmitting(true);
    setSubmitError(null);
    try {
      await onConfirm();
    } catch (err) {
      console.error('Failed to delete senior:', err);
      setSubmitError(describeDeleteError(err));
      setIsSubmitting(false);
    }
  };

  return (
    <Modal onClose={onClose} labelledBy="delete-senior-title" contentClassName="p-8">
      <form
        className="flex flex-col gap-5"
        onSubmit={(event) => {
          event.preventDefault();
          void handleConfirm();
        }}
      >
        <div className="text-center">
          <h2 id="delete-senior-title" className="text-xl font-bold text-[#3A1A5C]">
            Usunąć profil podopiecznego?
          </h2>
          <p className="text-sm text-gray-500 mt-1 wrap-break-word">„{fullName}”</p>
        </div>

        <div className="rounded-xl border border-rose-200 px-4 py-3 text-sm text-gray-600">
          <p className="font-semibold text-rose-600">Tej operacji nie można cofnąć.</p>
          <p className="mt-1">Profil zostanie trwale usunięty razem ze wszystkimi powiązanymi danymi:</p>
          <ul className="mt-1 list-disc pl-5">
            {DELETED_DATA.map((item) => (
              <li key={item}>{item}</li>
            ))}
          </ul>
        </div>

        <label className="flex flex-col gap-1.5">
          <span className="text-sm text-gray-700">
            Wpisz <span className="font-semibold wrap-break-word">{fullName}</span>, aby potwierdzić.
          </span>
          <TextInput
            autoFocus
            autoComplete="off"
            value={confirmation}
            onChange={(event) => setConfirmation(event.target.value)}
            placeholder={fullName}
            className="focus:!border-gray-400 focus:!ring-gray-200"
          />
          <span className="text-xs text-gray-500">
            Ze względów bezpieczeństwa może być wymagane ponowne zalogowanie przez Google.
          </span>
        </label>

        {submitError && (
          <p role="alert" className="rounded-xl bg-[#F2F0F8] px-3.5 py-2.5 text-[13px] text-[#6B4D8C]">
            {submitError}
          </p>
        )}

        <div className="flex justify-end gap-3 pt-5 border-t border-gray-100">
          <SecondaryButton variant="gray" onClick={onClose}>Anuluj</SecondaryButton>
          <DangerButton type="submit" disabled={!isConfirmed || isSubmitting}>
            {isSubmitting ? 'Usuwanie…' : 'Usuń profil'}
          </DangerButton>
        </div>
      </form>
    </Modal>
  );
};
