import { useState, type FormEvent } from 'react';
import type { Caregiver, CaregiverFormData } from '../../api/caregivers';
import { FormModal, FormModalField } from '../../components/form-modal';
import { SeniorAvatar } from '../seniors/SeniorAvatar';
import { sanitizePersonName } from '../seniors/seniors-data';
import { PHONE_INPUT_MAX_LENGTH } from '../../validation/text';
import {
  CAREGIVER_NAME_MAX_LENGTH,
  normalizePhoneNumber,
  validateCaregiverForm,
  type CaregiverFieldErrors,
} from './account-data';

export const CaregiverFormModal = ({
  caregiver,
  onClose,
  onSubmit,
}: {
  caregiver: Caregiver;
  onClose: () => void;
  onSubmit: (data: CaregiverFormData) => Promise<void>;
}) => {
  const [firstName, setFirstName] = useState(caregiver.first_name);
  const [lastName, setLastName] = useState(caregiver.last_name);
  const [phoneNumber, setPhoneNumber] = useState(caregiver.phone_number ?? '');
  const [errors, setErrors] = useState<CaregiverFieldErrors>({});
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [submitError, setSubmitError] = useState<string | null>(null);

  const previewName = [firstName.trim(), lastName.trim()].filter(Boolean).join(' ');

  const handleSubmit = async (event: FormEvent) => {
    event.preventDefault();
    if (isSubmitting) return;
    const data: CaregiverFormData = {
      first_name: sanitizePersonName(firstName),
      last_name: sanitizePersonName(lastName),
      phone_number: phoneNumber.trim() || null,
    };
    const fieldErrors = validateCaregiverForm(data);
    setErrors(fieldErrors);
    if (Object.keys(fieldErrors).length > 0) return;

    setIsSubmitting(true);
    setSubmitError(null);
    try {
      await onSubmit({ ...data, phone_number: data.phone_number && normalizePhoneNumber(data.phone_number) });
    } catch {
      setSubmitError('Nie udało się zapisać zmian. Spróbuj ponownie.');
      setIsSubmitting(false);
    }
  };

  const clearError = (field: keyof CaregiverFieldErrors) =>
    setErrors((current) => (current[field] ? { ...current, [field]: undefined } : current));

  return (
    <FormModal
      title="Edytuj konto"
      titleId="caregiver-form-title"
      submitLabel="Zapisz zmiany"
      submittingLabel="Zapisywanie…"
      isSubmitting={isSubmitting}
      submitError={submitError}
      onSubmit={handleSubmit}
      onClose={onClose}
    >
      <div className="mt-6 flex items-center gap-4">
        <SeniorAvatar firstName={firstName} lastName={lastName} size="lg" />
        <div className="min-w-0">
          <p
            className={`text-base font-semibold leading-snug wrap-break-word ${
              previewName ? 'text-[#2A1045]' : 'text-slate-300'
            }`}
          >
            {previewName || 'Imię i nazwisko'}
          </p>
          <p className="mt-1 text-[13px] text-slate-500 break-all">{caregiver.email}</p>
        </div>
      </div>

      <div className="mt-7 grid grid-cols-1 gap-4 sm:grid-cols-2">
        <FormModalField
          id="caregiver-first-name"
          label="Imię"
          type="text"
          autoFocus
          autoComplete="given-name"
          maxLength={CAREGIVER_NAME_MAX_LENGTH}
          value={firstName}
          onChange={(event) => {
            setFirstName(event.target.value);
            clearError('first_name');
          }}
          error={errors.first_name}
        />
        <FormModalField
          id="caregiver-last-name"
          label="Nazwisko"
          type="text"
          autoComplete="family-name"
          maxLength={CAREGIVER_NAME_MAX_LENGTH}
          value={lastName}
          onChange={(event) => {
            setLastName(event.target.value);
            clearError('last_name');
          }}
          error={errors.last_name}
        />
      </div>

      <div className="mt-4">
        <FormModalField
          id="caregiver-phone-number"
          label="Numer telefonu (opcjonalnie)"
          type="tel"
          autoComplete="tel"
          inputMode="tel"
          maxLength={PHONE_INPUT_MAX_LENGTH}
          placeholder="+48 600 000 000"
          value={phoneNumber}
          onChange={(event) => {
            setPhoneNumber(event.target.value);
            clearError('phone_number');
          }}
          error={errors.phone_number}
        />
      </div>
    </FormModal>
  );
};
