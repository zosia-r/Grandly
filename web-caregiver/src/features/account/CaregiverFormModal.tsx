import { useState, type FormEvent } from 'react';
import { useTranslation } from 'react-i18next';
import type { Caregiver, CaregiverFormData } from '../../api/caregivers';
import { FormModal, FormModalField } from '../../components/FormModal';
import { hasErrors, useInvalidSubmit } from '../../hooks/useFormFeedback';
import { SeniorAvatar } from '../seniors/SeniorAvatar';
import { PhotoSaveError } from '../photos/photo-file';
import { PhotoError, PhotoPicker } from '../photos/PhotoPicker';
import { usePhotoDraft, type PhotoChange } from '../photos/photo-draft';
import { usePhotoUrl } from '../photos/usePhotoUrl';
import { sanitizePersonName } from '../seniors/seniors-data';
import { normalizePhoneNumber, PHONE_INPUT_MAX_LENGTH } from '../../validation/phone';
import {
  CAREGIVER_NAME_MAX_LENGTH,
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
  onSubmit: (data: CaregiverFormData, photo: PhotoChange) => Promise<void>;
}) => {
  const { t } = useTranslation(['account', 'common']);
  const [firstName, setFirstName] = useState(caregiver.first_name);
  const [lastName, setLastName] = useState(caregiver.last_name);
  const [phoneNumber, setPhoneNumber] = useState(caregiver.phone_number ?? '');
  const [errors, setErrors] = useState<CaregiverFieldErrors>({});
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [submitError, setSubmitError] = useState<string | null>(null);
  const { invalidAttempts, reportInvalid } = useInvalidSubmit();
  const photo = usePhotoDraft(usePhotoUrl('caregivers', caregiver.id, caregiver.photo_updated_at));

  const previewName = [firstName.trim(), lastName.trim()].filter(Boolean).join(' ');

  const handleSubmit = async (event: FormEvent) => {
    event.preventDefault();
    if (isSubmitting || photo.isChecking) return;
    // A new attempt: the server's answer to the previous one no longer applies
    setSubmitError(null);
    const data: CaregiverFormData = {
      first_name: sanitizePersonName(firstName),
      last_name: sanitizePersonName(lastName),
      phone_number: phoneNumber.trim() || null,
    };
    const fieldErrors = validateCaregiverForm(data);
    setErrors(fieldErrors);
    if (hasErrors(fieldErrors)) {
      reportInvalid();
      return;
    }

    setIsSubmitting(true);
    try {
      await onSubmit(
        { ...data, phone_number: data.phone_number && normalizePhoneNumber(data.phone_number) },
        photo.change,
      );
    } catch (err) {
      setSubmitError(err instanceof PhotoSaveError ? t('edit.photoNotSaved', { reason: err.message }) : t('common:saveError'));
      setIsSubmitting(false);
    }
  };

  const clearError = (field: keyof CaregiverFieldErrors) =>
    setErrors((current) => (current[field] ? { ...current, [field]: undefined } : current));

  return (
    <FormModal
      title={t('edit.title')}
      titleId="caregiver-form-title"
      submitLabel={t('common:saveChanges')}
      submittingLabel={t('common:saving')}
      isSubmitting={isSubmitting}
      submitError={submitError}
      hasFieldErrors={hasErrors(errors)}
      invalidAttempts={invalidAttempts}
      onSubmit={handleSubmit}
      onClose={onClose}
    >
      <div className="mt-6 flex items-center gap-4">
        <SeniorAvatar firstName={firstName} lastName={lastName} photoUrl={photo.previewUrl} size="lg" />
        <div className="min-w-0">
          <p
            className={`text-base font-semibold leading-snug wrap-break-word ${
              previewName ? 'text-[#2A1045]' : 'text-slate-300'
            }`}
          >
            {previewName || t('common:fullName')}
          </p>
          <p className="mt-1 text-[13px] text-slate-500 break-all">{caregiver.email}</p>
          <PhotoPicker draft={photo} disabled={isSubmitting} />
        </div>
      </div>
      <PhotoError draft={photo} />

      <div className="mt-7 grid grid-cols-1 gap-4 sm:grid-cols-2">
        <FormModalField
          id="caregiver-first-name"
          label={t('common:firstName')}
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
          label={t('common:lastName')}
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
          label={t('edit.phoneNumber')}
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
