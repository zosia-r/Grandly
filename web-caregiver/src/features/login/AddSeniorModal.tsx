import { useState, type FormEvent } from 'react';
import { UserPlus } from 'lucide-react';
import { Dropdown, Modal, PrimaryButton } from '../../components/ui';
import { SENIOR_NAME_MAX_LENGTH, type SeniorFormData } from '../seniors/seniors-data';

type FieldErrors = Partial<Record<'first_name' | 'last_name', string>>;

// 00:00 – 23:30 every 30 min
const WAKE_UP_TIME_OPTIONS = Array.from({ length: 48 }, (_, i) => {
  const hours = String(Math.floor(i / 2)).padStart(2, '0');
  const time = `${hours}:${i % 2 ? '30' : '00'}`;
  return { value: time, label: time };
});

const validate = (data: SeniorFormData): FieldErrors => {
  const errors: FieldErrors = {};
  if (!data.first_name) errors.first_name = 'Podaj imię.';
  if (!data.last_name) errors.last_name = 'Podaj nazwisko.';
  return errors;
};

const inputClass = (hasError: boolean) =>
  `h-11 w-full rounded-xl border bg-[#FAF9FC] px-3.5 text-[15px] text-[#2A1045] placeholder:text-slate-400 outline-none transition-[border-color,background-color,box-shadow] duration-150 focus:bg-white focus:ring-4 ${
    hasError
      ? 'border-[#6B4D8C] bg-[#F2F0F8]/60 ring-2 ring-[#8873AD]/30 focus:border-[#6B4D8C] focus:ring-[#8873AD]/30'
      : 'border-[#E3DEF0] hover:border-[#D2C8E6] focus:border-[#8873AD] focus:ring-[#8873AD]/15'
  }`;

export const AddSeniorModal = ({
  onClose,
  onSubmit,
}: {
  onClose: () => void;
  onSubmit: (data: SeniorFormData) => Promise<void>;
}) => {
  const [firstName, setFirstName] = useState('');
  const [lastName, setLastName] = useState('');
  const [hasWakeUpAlert, setHasWakeUpAlert] = useState(false);
  const [wakeUpTime, setWakeUpTime] = useState('09:00');
  const [errors, setErrors] = useState<FieldErrors>({});
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [submitError, setSubmitError] = useState<string | null>(null);

  const previewName = [firstName.trim(), lastName.trim()].filter(Boolean).join(' ');
  const previewInitials = `${firstName.trim()[0] ?? ''}${lastName.trim()[0] ?? ''}`.toUpperCase();

  const handleSubmit = async (event: FormEvent) => {
    event.preventDefault();
    if (isSubmitting) return;
    const data: SeniorFormData = {
      first_name: firstName.trim(),
      last_name: lastName.trim(),
      wake_up_alert_time: hasWakeUpAlert && wakeUpTime ? wakeUpTime : null,
    };
    const fieldErrors = validate(data);
    setErrors(fieldErrors);
    if (Object.keys(fieldErrors).length > 0) return;

    setIsSubmitting(true);
    setSubmitError(null);
    try {
      // On success the parent closes the modal, so the state is not reset here
      await onSubmit(data);
    } catch {
      setSubmitError('Nie udało się dodać podopiecznego. Spróbuj ponownie.');
      setIsSubmitting(false);
    }
  };

  const clearError = (field: keyof FieldErrors) =>
    setErrors((current) => (current[field] ? { ...current, [field]: undefined } : current));

  // No close on backdrop click – a stray click would throw away the filled-in form
  return (
    <Modal onClose={onClose} closeOnBackdrop={false} labelledBy="add-senior-title" maxWidth="max-w-[440px]" contentClassName="">
      <form onSubmit={handleSubmit} noValidate>
        <div className="px-7 pt-7 sm:px-8 sm:pt-8">
          <h2 id="add-senior-title" className="text-center text-[22px] font-bold tracking-tight text-[#2A1045]">
            Nowy podopieczny
          </h2>

          {/* Live preview of how the senior will appear in the sidebar */}
          <div className="mt-6 flex items-center gap-4">
            {previewInitials ? (
              <div className="flex h-14 w-14 flex-shrink-0 items-center justify-center rounded-full bg-gradient-to-br from-[#3A1A5C] to-[#8873AD] text-lg font-bold text-white">
                {previewInitials}
              </div>
            ) : (
              <div className="flex h-14 w-14 flex-shrink-0 items-center justify-center rounded-full border-[1.5px] border-dashed border-[#C9BCE3] text-[#8873AD]">
                <UserPlus size={24} strokeWidth={1.75} />
              </div>
            )}
            <p
              className={`min-w-0 text-base font-semibold leading-snug wrap-break-word ${
                previewName ? 'text-[#2A1045]' : 'text-slate-300'
              }`}
            >
              {previewName || 'Imię i nazwisko'}
            </p>
          </div>

          <div className="mt-7 grid grid-cols-1 gap-4 sm:grid-cols-2">
            <div>
              <label htmlFor="senior-first-name" className="mb-1.5 block text-[13px] font-medium text-slate-600">
                Imię
              </label>
              <input
                id="senior-first-name"
                type="text"
                autoFocus
                autoComplete="off"
                maxLength={SENIOR_NAME_MAX_LENGTH}
                value={firstName}
                onChange={(event) => {
                  setFirstName(event.target.value);
                  clearError('first_name');
                }}
                aria-invalid={Boolean(errors.first_name)}
                aria-describedby={errors.first_name ? 'senior-first-name-error' : undefined}
                className={inputClass(Boolean(errors.first_name))}
              />
              {errors.first_name && (
                <p id="senior-first-name-error" className="mt-1.5 text-xs font-medium text-[#6B4D8C]">
                  {errors.first_name}
                </p>
              )}
            </div>
            <div>
              <label htmlFor="senior-last-name" className="mb-1.5 block text-[13px] font-medium text-slate-600">
                Nazwisko
              </label>
              <input
                id="senior-last-name"
                type="text"
                autoComplete="off"
                maxLength={SENIOR_NAME_MAX_LENGTH}
                value={lastName}
                onChange={(event) => {
                  setLastName(event.target.value);
                  clearError('last_name');
                }}
                aria-invalid={Boolean(errors.last_name)}
                aria-describedby={errors.last_name ? 'senior-last-name-error' : undefined}
                className={inputClass(Boolean(errors.last_name))}
              />
              {errors.last_name && (
                <p id="senior-last-name-error" className="mt-1.5 text-xs font-medium text-[#6B4D8C]">
                  {errors.last_name}
                </p>
              )}
            </div>
          </div>

          <div className="mt-6 border-t border-[#EFEBF6] pt-5">
            <div className="flex items-start justify-between gap-6">
              <div>
                <p id="wake-up-alert-label" className="text-sm font-semibold text-[#2A1045]">
                  Alert o braku pobudki
                </p>
                <p className="mt-1 text-[13px] leading-relaxed text-slate-500">
                  Dostaniesz powiadomienie, jeśli senior nie potwierdzi pobudki do tej godziny.
                </p>
              </div>
              <button
                type="button"
                role="switch"
                aria-checked={hasWakeUpAlert}
                aria-labelledby="wake-up-alert-label"
                onClick={() => setHasWakeUpAlert((on) => !on)}
                className={`relative mt-0.5 h-6 w-11 flex-shrink-0 rounded-full cursor-pointer transition-colors duration-200 focus-visible:outline-none focus-visible:ring-4 focus-visible:ring-[#8873AD]/25 ${
                  hasWakeUpAlert ? 'bg-[#6B4D8C]' : 'bg-[#DDD6EA]'
                }`}
              >
                <span
                  className={`absolute left-0.5 top-0.5 h-5 w-5 rounded-full bg-white shadow-[0_1px_3px_rgba(26,11,46,0.25)] transition-transform duration-200 ${
                    hasWakeUpAlert ? 'translate-x-5' : 'translate-x-0'
                  }`}
                />
              </button>
            </div>

            {/* Height animates via grid rows, inert keeps the hidden input out of tab order */}
            <div
              inert={!hasWakeUpAlert}
              className={`grid transition-[grid-template-rows,opacity] duration-200 ease-out ${
                hasWakeUpAlert ? 'grid-rows-[1fr] opacity-100' : 'grid-rows-[0fr] opacity-0'
              }`}
            >
              <div className="overflow-hidden">
                <div className="mt-4 w-36">
                  <Dropdown
                    value={wakeUpTime}
                    onChange={setWakeUpTime}
                    options={WAKE_UP_TIME_OPTIONS}
                    minWidth="min-w-[144px]"
                    className="tabular-nums"
                  />
                </div>
              </div>
            </div>
          </div>

          {submitError && (
            <p role="alert" className="mt-5 rounded-xl bg-[#F2F0F8] px-3.5 py-2.5 text-[13px] text-[#6B4D8C]">
              {submitError}
            </p>
          )}
        </div>

        <div className="mt-8 flex flex-col-reverse gap-2 border-t border-[#EFEBF6] px-7 py-4 sm:flex-row sm:items-center sm:justify-end sm:px-8">
          <button
            type="button"
            onClick={onClose}
            className="h-11 rounded-xl px-5 text-sm font-medium text-slate-600 cursor-pointer transition-colors hover:bg-[#F0EBF7] hover:text-[#3A1A5C] focus-visible:outline-none focus-visible:ring-4 focus-visible:ring-[#8873AD]/20"
          >
            Anuluj
          </button>
          <PrimaryButton type="submit" disabled={isSubmitting} className="h-11 px-6">
            {isSubmitting ? 'Dodawanie…' : 'Dodaj podopiecznego'}
          </PrimaryButton>
        </div>
      </form>
    </Modal>
  );
};
