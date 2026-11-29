import type { FormEvent, InputHTMLAttributes, ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { errorTextClass, Modal, PrimaryButton } from './ui';

const inputClass = (hasError: boolean) =>
  `h-11 w-full rounded-xl border bg-[#FAF9FC] px-3.5 text-[15px] text-[#2A1045] placeholder:text-slate-400 outline-none transition-[border-color,background-color,box-shadow] duration-150 focus:bg-white focus:ring-4 ${
    hasError
      ? 'border-[#6B4D8C] bg-[#F7F5FB] ring-2 ring-[#6B4D8C]/20 focus:border-[#6B4D8C] focus:ring-[#6B4D8C]/20'
      : 'border-[#E3DEF0] hover:border-[#D2C8E6] focus:border-[#8873AD] focus:ring-[#8873AD]/15'
  }`;

// Shared look of the small dialogs: title, footer with a divider and the text-style secondary button
export const modalTitleClass = 'text-center text-[22px] font-bold tracking-tight text-[#2A1045]';

export const ModalTextButton = ({ children, onClick }: { children: ReactNode; onClick: () => void }) => (
  <button
    type="button"
    onClick={onClick}
    className="h-11 rounded-xl px-5 text-sm font-medium text-slate-600 cursor-pointer transition-colors hover:bg-[#F0EBF7] hover:text-[#3A1A5C] focus-visible:outline-none focus-visible:ring-4 focus-visible:ring-[#8873AD]/20"
  >
    {children}
  </button>
);

// `message`: e.g. a save error, shown below the divider right above the buttons
export const ModalFooter = ({
  children,
  message,
  className = 'mt-8',
}: {
  children: ReactNode;
  message?: string | null;
  className?: string;
}) => (
  <div className={`${className} border-t border-[#EFEBF6] px-7 py-4 sm:px-8`}>
    {message && (
      <p role="alert" className="mb-3 text-right text-[13px] font-medium text-[#6B4D8C]">
        {message}
      </p>
    )}
    <div className="flex flex-col-reverse gap-2 sm:flex-row sm:items-center sm:justify-end">{children}</div>
  </div>
);

export const FormModalField = ({
  id,
  label,
  error,
  ...props
}: InputHTMLAttributes<HTMLInputElement> & { id: string; label: string; error?: string }) => (
  <div>
    <label htmlFor={id} className="mb-1.5 block text-[13px] font-medium text-slate-600">
      {label}
    </label>
    <input
      {...props}
      id={id}
      aria-invalid={Boolean(error)}
      aria-describedby={error ? `${id}-error` : undefined}
      className={inputClass(Boolean(error))}
    />
    {error && (
      <p id={`${id}-error`} className={`mt-1.5 ${errorTextClass}`}>
        {error}
      </p>
    )}
  </div>
);

export const FormModal = ({
  title,
  titleId,
  submitLabel,
  submittingLabel,
  isSubmitting,
  submitError,
  onSubmit,
  onClose,
  children,
  cancelLabel,
}: {
  title: string;
  cancelLabel?: string;
  titleId: string;
  submitLabel: string;
  submittingLabel: string;
  isSubmitting: boolean;
  submitError: string | null;
  onSubmit: (event: FormEvent) => void;
  onClose: () => void;
  children: ReactNode;
}) => {
  const { t } = useTranslation();
  return (
    <Modal onClose={onClose} labelledBy={titleId} maxWidth="max-w-[440px]" contentClassName="">
      <form onSubmit={onSubmit} noValidate>
        <div className="px-7 pt-7 sm:px-8 sm:pt-8">
          <h2 id={titleId} className={modalTitleClass}>
            {title}
          </h2>

          {children}
        </div>

        <ModalFooter message={submitError}>
          <ModalTextButton onClick={onClose}>{cancelLabel ?? t('cancel')}</ModalTextButton>
          <PrimaryButton type="submit" disabled={isSubmitting} className="h-11 px-6">
            {isSubmitting ? submittingLabel : submitLabel}
          </PrimaryButton>
        </ModalFooter>
      </form>
    </Modal>
  );
};
