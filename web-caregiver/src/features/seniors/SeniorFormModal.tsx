import { useRef, useState, type ChangeEvent, type FormEvent } from 'react';
import { Camera, UserPlus } from 'lucide-react';
import { Collapse, Dropdown, Modal, PrimaryButton, Switch } from '../../components/ui';
import {
  readPhotoAsDataUrl,
  SENIOR_NAME_MAX_LENGTH,
  validateSeniorForm,
  type Senior,
  type SeniorFieldErrors,
  type SeniorFormData,
} from './seniors-data';
import { SeniorAvatar } from './SeniorAvatar';

// 00:00 – 23:30 every 30 min
const WAKE_UP_TIME_OPTIONS = Array.from({ length: 48 }, (_, i) => {
  const hours = String(Math.floor(i / 2)).padStart(2, '0');
  const time = `${hours}:${i % 2 ? '30' : '00'}`;
  return { value: time, label: time };
});

const COPY = {
  create: {
    title: 'Nowy podopieczny',
    submit: 'Dodaj podopiecznego',
    submitting: 'Dodawanie…',
    error: 'Nie udało się dodać podopiecznego. Spróbuj ponownie.',
  },
  edit: {
    title: 'Edytuj profil',
    submit: 'Zapisz zmiany',
    submitting: 'Zapisywanie…',
    error: 'Nie udało się zapisać zmian. Spróbuj ponownie.',
  },
} as const;

const inputClass = (hasError: boolean) =>
  `h-11 w-full rounded-xl border bg-[#FAF9FC] px-3.5 text-[15px] text-[#2A1045] placeholder:text-slate-400 outline-none transition-[border-color,background-color,box-shadow] duration-150 focus:bg-white focus:ring-4 ${
    hasError
      ? 'border-[#6B4D8C] bg-[#F2F0F8]/60 ring-2 ring-[#8873AD]/30 focus:border-[#6B4D8C] focus:ring-[#8873AD]/30'
      : 'border-[#E3DEF0] hover:border-[#D2C8E6] focus:border-[#8873AD] focus:ring-[#8873AD]/15'
  }`;

// Adds a senior, or edits one when `senior` is given
export const SeniorFormModal = ({
  senior,
  onClose,
  onSubmit,
}: {
  senior?: Senior;
  onClose: () => void;
  onSubmit: (data: SeniorFormData, photoUrl: string | null) => Promise<void>;
}) => {
  const copy = COPY[senior ? 'edit' : 'create'];
  const [firstName, setFirstName] = useState(senior?.first_name ?? '');
  const [lastName, setLastName] = useState(senior?.last_name ?? '');
  const [hasWakeUpAlert, setHasWakeUpAlert] = useState(Boolean(senior?.wake_up_alert_time));
  const [wakeUpTime, setWakeUpTime] = useState(senior?.wake_up_alert_time ?? '09:00');
  const [photoUrl, setPhotoUrl] = useState(senior?.photo_url ?? null);
  const [photoError, setPhotoError] = useState<string | null>(null);
  const [errors, setErrors] = useState<SeniorFieldErrors>({});
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [submitError, setSubmitError] = useState<string | null>(null);
  const photoInputRef = useRef<HTMLInputElement>(null);

  const previewName = [firstName.trim(), lastName.trim()].filter(Boolean).join(' ');

  const handlePhotoChange = async (event: ChangeEvent<HTMLInputElement>) => {
    const file = event.target.files?.[0];
    event.target.value = '';
    if (!file) return;
    try {
      setPhotoUrl(await readPhotoAsDataUrl(file));
      setPhotoError(null);
    } catch (err) {
      setPhotoError((err as Error).message);
    }
  };

  const handleSubmit = async (event: FormEvent) => {
    event.preventDefault();
    if (isSubmitting) return;
    const data: SeniorFormData = {
      first_name: firstName.trim(),
      last_name: lastName.trim(),
      wake_up_alert_time: hasWakeUpAlert && wakeUpTime ? wakeUpTime : null,
    };
    const fieldErrors = validateSeniorForm(data);
    setErrors(fieldErrors);
    if (Object.keys(fieldErrors).length > 0) return;

    setIsSubmitting(true);
    setSubmitError(null);
    try {
      // On success the parent closes the modal, so the state is not reset here
      await onSubmit(data, photoUrl);
    } catch {
      setSubmitError(copy.error);
      setIsSubmitting(false);
    }
  };

  const clearError = (field: keyof SeniorFieldErrors) =>
    setErrors((current) => (current[field] ? { ...current, [field]: undefined } : current));

  return (
    <Modal onClose={onClose} closeOnBackdrop={false} labelledBy="senior-form-title" maxWidth="max-w-[440px]" contentClassName="">
      <form onSubmit={handleSubmit} noValidate>
        <div className="px-7 pt-7 sm:px-8 sm:pt-8">
          <h2 id="senior-form-title" className="text-center text-[22px] font-bold tracking-tight text-[#2A1045]">
            {copy.title}
          </h2>

          <div className="mt-6 flex items-center gap-4">
            {previewName || photoUrl ? (
              <SeniorAvatar firstName={firstName} lastName={lastName} photoUrl={photoUrl} size="lg" />
            ) : (
              <div className="flex h-14 w-14 flex-shrink-0 items-center justify-center rounded-full border-[1.5px] border-dashed border-[#C9BCE3] text-[#8873AD]">
                <UserPlus size={24} strokeWidth={1.75} />
              </div>
            )}
            <div className="min-w-0">
              <p
                className={`text-base font-semibold leading-snug wrap-break-word ${
                  previewName ? 'text-[#2A1045]' : 'text-slate-300'
                }`}
              >
                {previewName || 'Imię i nazwisko'}
              </p>
              {senior && (
                <div className="mt-1 flex flex-wrap gap-x-3 text-[13px] font-medium">
                  <button
                    type="button"
                    onClick={() => photoInputRef.current?.click()}
                    className="flex items-center gap-1 text-[#6B4D8C] cursor-pointer hover:underline"
                  >
                    <Camera size={14} />
                    {photoUrl ? 'Zmień zdjęcie' : 'Dodaj zdjęcie'}
                  </button>
                  {photoUrl && (
                    <button
                      type="button"
                      onClick={() => setPhotoUrl(null)}
                      className="text-slate-500 cursor-pointer hover:text-[#3A1A5C] hover:underline"
                    >
                      Usuń zdjęcie
                    </button>
                  )}
                  <input ref={photoInputRef} type="file" accept="image/*" hidden onChange={handlePhotoChange} />
                </div>
              )}
            </div>
          </div>
          {photoError && (
            <p role="alert" className="mt-2 text-xs font-medium text-[#6B4D8C]">
              {photoError}
            </p>
          )}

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
              <Switch
                checked={hasWakeUpAlert}
                onChange={setHasWakeUpAlert}
                labelledBy="wake-up-alert-label"
                className="mt-0.5"
              />
            </div>

            <Collapse open={hasWakeUpAlert}>
              <div className="mt-4 w-36">
                <Dropdown
                  value={wakeUpTime}
                  onChange={setWakeUpTime}
                  options={WAKE_UP_TIME_OPTIONS}
                  minWidth="min-w-[144px]"
                  className="tabular-nums"
                />
              </div>
            </Collapse>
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
            {isSubmitting ? copy.submitting : copy.submit}
          </PrimaryButton>
        </div>
      </form>
    </Modal>
  );
};
