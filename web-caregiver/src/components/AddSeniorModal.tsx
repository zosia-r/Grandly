import { useEffect, useState, type FormEvent } from 'react';
import { createPortal } from 'react-dom';
import { ChevronDown, Clock, UserPlus, X } from 'lucide-react';
import { SENIOR_NAME_MAX_LENGTH, type SeniorFormData } from '../features/seniors/seniors-data';

type FieldErrors = Partial<Record<'first_name' | 'last_name', string>>;

// 00:00 – 23:30 every 30 min
const WAKE_UP_TIME_OPTIONS = Array.from({ length: 48 }, (_, i) => {
  const hours = String(Math.floor(i / 2)).padStart(2, '0');
  return `${hours}:${i % 2 ? '30' : '00'}`;
});

const validate = (data: SeniorFormData): FieldErrors => {
  const errors: FieldErrors = {};
  if (!data.first_name) errors.first_name = 'Podaj imię.';
  if (!data.last_name) errors.last_name = 'Podaj nazwisko.';
  return errors;
};

const modalKeyframes = `
@keyframes senior-modal-backdrop { from { opacity: 0; } to { opacity: 1; } }
@keyframes senior-modal-panel {
  from { opacity: 0; transform: translateY(12px) scale(0.98); }
  to { opacity: 1; transform: translateY(0) scale(1); }
}
`;

const inputClass = (hasError: boolean) =>
  `h-11 w-full rounded-xl border bg-[#FAF9FC] px-3.5 text-[15px] text-[#2A1045] placeholder:text-slate-400 outline-none transition-[border-color,background-color,box-shadow] duration-150 focus:bg-white focus:ring-4 ${
    hasError
      ? 'border-rose-300 focus:border-rose-400 focus:ring-rose-100'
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

  useEffect(() => {
    const handleEscape = (event: KeyboardEvent) => {
      if (event.key === 'Escape') onClose();
    };
    document.addEventListener('keydown', handleEscape);
    return () => document.removeEventListener('keydown', handleEscape);
  }, [onClose]);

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

  // Portal: the sidebar uses `transform`, which would trap a fixed overlay inside it.
  // No close on backdrop click – a stray click would throw away the filled-in form
  return createPortal(
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-[#1A0B2E]/45 p-4 backdrop-blur-[3px] animate-[senior-modal-backdrop_180ms_ease-out] motion-reduce:animate-none">
      <style>{modalKeyframes}</style>
      <div
        role="dialog"
        aria-modal="true"
        aria-labelledby="add-senior-title"
        className="relative w-full max-w-[440px] max-h-full overflow-y-auto rounded-3xl border border-[#E3DEF0] bg-white shadow-[0_32px_80px_rgba(26,11,46,0.28)] animate-[senior-modal-panel_220ms_cubic-bezier(0.16,1,0.3,1)] motion-reduce:animate-none"
      >
        <button
          type="button"
          onClick={onClose}
          aria-label="Zamknij"
          className="absolute right-4 top-4 flex h-8 w-8 items-center justify-center rounded-full text-slate-400 cursor-pointer transition-colors hover:bg-[#F3EFFA] hover:text-[#3A1A5C] focus-visible:outline-none focus-visible:ring-4 focus-visible:ring-[#8873AD]/20"
        >
          <X size={18} />
        </button>

        <form onSubmit={handleSubmit} noValidate>
          <div className="px-7 pt-7 sm:px-8 sm:pt-8">
            <h2 id="add-senior-title" className="text-[22px] font-bold tracking-tight text-[#2A1045]">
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
                  <p id="senior-first-name-error" className="mt-1.5 text-xs text-rose-600">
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
                  <p id="senior-last-name-error" className="mt-1.5 text-xs text-rose-600">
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
                  <label htmlFor="senior-wake-up-time" className="sr-only">
                    Godzina pobudki
                  </label>
                  <div className="relative mt-4 w-36">
                    <Clock
                      size={16}
                      className="pointer-events-none absolute left-3.5 top-1/2 -translate-y-1/2 text-[#8873AD]"
                    />
                    <select
                      id="senior-wake-up-time"
                      value={wakeUpTime}
                      onChange={(event) => setWakeUpTime(event.target.value)}
                      className={`${inputClass(false)} appearance-none pl-10 pr-9 cursor-pointer tabular-nums`}
                    >
                      {WAKE_UP_TIME_OPTIONS.map((time) => (
                        <option key={time} value={time}>
                          {time}
                        </option>
                      ))}
                    </select>
                    <ChevronDown
                      size={16}
                      className="pointer-events-none absolute right-3 top-1/2 -translate-y-1/2 text-slate-400"
                    />
                  </div>
                </div>
              </div>
            </div>

            {submitError && (
              <p role="alert" className="mt-5 rounded-xl bg-rose-50 px-3.5 py-2.5 text-[13px] text-rose-700">
                {submitError}
              </p>
            )}
          </div>

          <div className="mt-8 flex flex-col-reverse gap-2 border-t border-[#EFEBF6] bg-[#FAF9FC] px-7 py-4 sm:flex-row sm:items-center sm:justify-end sm:px-8">
            <button
              type="button"
              onClick={onClose}
              className="h-11 rounded-xl px-5 text-sm font-medium text-slate-600 cursor-pointer transition-colors hover:bg-[#F0EBF7] hover:text-[#3A1A5C] focus-visible:outline-none focus-visible:ring-4 focus-visible:ring-[#8873AD]/20"
            >
              Anuluj
            </button>
            <button
              type="submit"
              disabled={isSubmitting}
              className="h-11 rounded-xl bg-[#3A1A5C] px-6 text-sm font-semibold text-white cursor-pointer shadow-[0_8px_20px_rgba(58,26,92,0.25)] transition-all duration-200 hover:-translate-y-px hover:bg-[#2A1045] hover:shadow-[0_12px_28px_rgba(58,26,92,0.32)] focus-visible:outline-none focus-visible:ring-4 focus-visible:ring-[#8873AD]/30 active:translate-y-0 disabled:cursor-wait disabled:opacity-70 disabled:hover:translate-y-0"
            >
              {isSubmitting ? 'Dodawanie…' : 'Dodaj podopiecznego'}
            </button>
          </div>
        </form>
      </div>
    </div>,
    document.body,
  );
};
