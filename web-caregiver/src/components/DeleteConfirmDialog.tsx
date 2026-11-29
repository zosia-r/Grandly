import { useState } from 'react';
import { Trans, useTranslation } from 'react-i18next';
import { i18n } from '../i18n';
import { Modal, SecondaryButton, DangerButton, TextInput } from './ui';
import { ApiError, RECENT_LOGIN_REQUIRED } from '../api/client';
import { describeApiError } from '../api/errors';
import { usesPasswordSignIn } from '../firebase';
import { authErrorCode } from '../features/login/auth-errors';

const POPUP_CANCELLED_ERRORS = ['auth/popup-closed-by-user', 'auth/cancelled-popup-request', 'auth/user-cancelled'];
const POPUP_BLOCKED_ERROR = 'auth/popup-blocked';
const WRONG_PASSWORD_ERRORS = ['auth/invalid-credential', 'auth/wrong-password', 'auth/missing-password'];
const TOO_MANY_REQUESTS_ERROR = 'auth/too-many-requests';

const describeDeleteError = (err: unknown, reauthMessage: string, errorFallback: string): string => {
  const code = authErrorCode(err);
  const needsSignIn = err instanceof ApiError && err.detail === RECENT_LOGIN_REQUIRED;
  if (needsSignIn || (code && POPUP_CANCELLED_ERRORS.includes(code))) return reauthMessage;
  if (code === POPUP_BLOCKED_ERROR) return i18n.t('errors:popupBlocked');
  if (code && WRONG_PASSWORD_ERRORS.includes(code)) return i18n.t('errors:wrongPassword');
  if (code === TOO_MANY_REQUESTS_ERROR) return i18n.t('errors:tooManyAttempts');
  return describeApiError(err, errorFallback);
};

export const DeleteConfirmDialog = ({
  title,
  name,
  description,
  deletedItems,
  submitLabel,
  reauthMessage,
  errorFallback,
  onConfirm,
  onClose,
}: {
  title: string;
  name: string;
  description: string;
  deletedItems: string[];
  submitLabel: string;
  reauthMessage: string;
  errorFallback: string;
  // A password account gets its password here, to sign in again before the delete
  onConfirm: (password?: string) => Promise<void>;
  onClose: () => void;
}) => {
  const { t } = useTranslation();
  const [confirmation, setConfirmation] = useState('');
  const [password, setPassword] = useState('');
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [submitError, setSubmitError] = useState<string | null>(null);
  const [needsPassword] = useState(() => usesPasswordSignIn());
  const isConfirmed = confirmation.trim() === name && (!needsPassword || password.length > 0);

  const handleConfirm = async () => {
    if (!isConfirmed || isSubmitting) return;
    setIsSubmitting(true);
    setSubmitError(null);
    try {
      await onConfirm(needsPassword ? password : undefined);
    } catch (err) {
      console.error('Failed to delete:', err);
      setSubmitError(describeDeleteError(err, reauthMessage, errorFallback));
      setIsSubmitting(false);
    }
  };

  return (
    <Modal onClose={onClose} labelledBy="delete-confirm-title" contentClassName="p-8">
      <form
        className="flex flex-col gap-5"
        onSubmit={(event) => {
          event.preventDefault();
          void handleConfirm();
        }}
      >
        <div className="text-center">
          <h2 id="delete-confirm-title" className="text-xl font-bold text-[#3A1A5C]">
            {title}
          </h2>
          <p className="text-sm text-gray-500 mt-1 wrap-break-word">{t('quoted', { text: name })}</p>
        </div>

        <div className="rounded-xl border border-rose-200 px-4 py-3 text-sm text-gray-600">
          <p className="font-semibold text-rose-600">{t('cannotUndo')}</p>
          <p className="mt-1">{description}</p>
          <ul className="mt-1 list-disc pl-5">
            {deletedItems.map((item) => (
              <li key={item}>{item}</li>
            ))}
          </ul>
        </div>

        <label className="flex flex-col gap-1.5">
          <span className="text-sm text-gray-700">
            <Trans
              i18nKey="deleteConfirm.typeToConfirm"
              values={{ name }}
              components={{ name: <span className="font-semibold wrap-break-word" /> }}
            />
          </span>
          <TextInput
            autoFocus
            autoComplete="off"
            value={confirmation}
            onChange={(event) => setConfirmation(event.target.value)}
            placeholder={name}
            className="focus:!border-gray-400 focus:!ring-gray-200"
          />
          {!needsPassword && (
            <span className="text-xs text-gray-500">
              {t('deleteConfirm.reauthHint')}
            </span>
          )}
        </label>

        {needsPassword && (
          <label className="flex flex-col gap-1.5">
            <span className="text-sm text-gray-700">{t('deleteConfirm.password')}</span>
            <TextInput
              type="password"
              autoComplete="current-password"
              value={password}
              onChange={(event) => setPassword(event.target.value)}
              className="focus:!border-gray-400 focus:!ring-gray-200"
            />
            <span className="text-xs text-gray-500">{t('deleteConfirm.passwordHint')}</span>
          </label>
        )}

        <div className="flex flex-col gap-3 pt-5 border-t border-gray-100">
          {submitError && (
            <p role="alert" className="text-right text-[13px] font-medium text-[#6B4D8C]">
              {submitError}
            </p>
          )}
          <div className="flex justify-end gap-3">
            <SecondaryButton variant="gray" onClick={onClose}>{t('cancel')}</SecondaryButton>
            <DangerButton type="submit" disabled={!isConfirmed || isSubmitting}>
              {isSubmitting ? t('deleting') : submitLabel}
            </DangerButton>
          </div>
        </div>
      </form>
    </Modal>
  );
};
