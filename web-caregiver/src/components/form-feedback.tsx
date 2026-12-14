// One look for invalid forms everywhere (login, registration, profiles, calendar entries):
// fields marked in red, a notice above the submit button and the button shaking on a rejected submit.
import type { ReactNode } from 'react';
import { CircleAlert } from 'lucide-react';
import { useTranslation } from 'react-i18next';

const Notice = ({ children }: { children: ReactNode }) => (
  <p
    role="alert"
    className="flex items-start gap-2 rounded-xl border border-rose-200 bg-rose-50 px-3.5 py-2.5 text-[13px] font-medium text-rose-700"
  >
    <CircleAlert size={16} className="mt-px flex-shrink-0" aria-hidden />
    <span>{children}</span>
  </p>
);

// Above the submit button while any field is invalid
export const FixErrorsNotice = ({ show }: { show: boolean }) => {
  const { t } = useTranslation('validation');
  return show ? <Notice>{t('fixErrors')}</Notice> : null;
};

// The server's answer to the last submit, e.g. "Could not save the changes"
export const SubmitErrorNotice = ({ message }: { message: string | null | undefined }) =>
  message ? <Notice>{message}</Notice> : null;
