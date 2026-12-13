import { useState, type FormEvent, type ReactNode } from 'react';
import { Mars, UserPlus, Venus } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { Collapse, errorTextClass, OptionCardGroup, Switch, TimeInput, type IconOption } from '../../components/ui';
import { FormModal, FormModalField } from '../../components/FormModal';
import { hasErrors, useInvalidSubmit } from '../../hooks/useFormFeedback';
import {
  sanitizePersonName,
  SENIOR_NAME_MAX_LENGTH,
  SENIOR_SEXES,
  validateSeniorForm,
  type Senior,
  type SeniorFieldErrors,
  type SeniorFormData,
  type SeniorSex,
} from './seniors-data';
import { SeniorAvatar } from './SeniorAvatar';
import { PhotoSaveError } from '../photos/photo-file';
import { PhotoError, PhotoPicker } from '../photos/PhotoPicker';
import { usePhotoDraft, type PhotoChange } from '../photos/photo-draft';
import { usePhotoUrl } from '../photos/usePhotoUrl';

const SEX_ICON: Record<SeniorSex, ReactNode> = {
  FEMALE: <Venus size={18} />,
  MALE: <Mars size={18} />,
};

// Adds a senior, or edits one when `senior` is given
export const SeniorFormModal = ({
  senior,
  onClose,
  onSubmit,
}: {
  senior?: Senior;
  onClose: () => void;
  onSubmit: (data: SeniorFormData, photo: PhotoChange) => Promise<void>;
}) => {
  const { t } = useTranslation(['seniors', 'common']);
  const copy = senior
    ? { title: t('form.editTitle'), submit: t('common:saveChanges'), submitting: t('common:saving'), error: t('common:saveError') }
    : { title: t('form.createTitle'), submit: t('addSenior'), submitting: t('form.adding'), error: t('form.addError') };
  const [firstName, setFirstName] = useState(senior?.first_name ?? '');
  const [lastName, setLastName] = useState(senior?.last_name ?? '');
  const [sex, setSex] = useState<SeniorSex | null>(senior?.sex ?? null);
  const [hasWakeUpAlert, setHasWakeUpAlert] = useState(Boolean(senior?.wake_up_alert_time));
  const [wakeUpTime, setWakeUpTime] = useState(senior?.wake_up_alert_time ?? '09:00');
  const photo = usePhotoDraft(usePhotoUrl('seniors', senior?.id, senior?.photo_updated_at));
  const [errors, setErrors] = useState<SeniorFieldErrors>({});
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [submitError, setSubmitError] = useState<string | null>(null);
  const { invalidAttempts, reportInvalid } = useInvalidSubmit();

  const sexOptions: IconOption<SeniorSex>[] = SENIOR_SEXES.map((value) => ({
    value,
    label: t(`form.sex.${value}`),
    icon: SEX_ICON[value],
  }));

  const previewName = [firstName.trim(), lastName.trim()].filter(Boolean).join(' ');

  const handleSubmit = async (event: FormEvent) => {
    event.preventDefault();
    if (isSubmitting || photo.isChecking) return;
    // A new attempt: the server's answer to the previous one no longer applies
    setSubmitError(null);
    const draft = {
      first_name: sanitizePersonName(firstName),
      last_name: sanitizePersonName(lastName),
      sex,
      wake_up_alert_time: hasWakeUpAlert && wakeUpTime ? wakeUpTime : null,
    };
    const fieldErrors = validateSeniorForm(draft);
    setErrors(fieldErrors);
    if (hasErrors(fieldErrors) || !draft.sex) {
      reportInvalid();
      return;
    }
    const data: SeniorFormData = { ...draft, sex: draft.sex };

    setIsSubmitting(true);
    try {
      await onSubmit(data, photo.change);
    } catch (err) {
      setSubmitError(err instanceof PhotoSaveError ? t('form.photoNotSaved', { reason: err.message }) : copy.error);
      setIsSubmitting(false);
    }
  };

  const clearError = (field: keyof SeniorFieldErrors) =>
    setErrors((current) => (current[field] ? { ...current, [field]: undefined } : current));

  return (
    <FormModal
      title={copy.title}
      titleId="senior-form-title"
      submitLabel={copy.submit}
      submittingLabel={copy.submitting}
      isSubmitting={isSubmitting}
      submitError={submitError}
      hasFieldErrors={hasErrors(errors)}
      invalidAttempts={invalidAttempts}
      onSubmit={handleSubmit}
      onClose={onClose}
    >
      <div className="mt-6 flex items-center gap-4">
        {previewName || photo.previewUrl ? (
          <SeniorAvatar firstName={firstName} lastName={lastName} photoUrl={photo.previewUrl} size="lg" />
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
            {previewName || t('common:fullName')}
          </p>
          <PhotoPicker draft={photo} disabled={isSubmitting} />
        </div>
      </div>
      <PhotoError draft={photo} />

      <div className="mt-7 grid grid-cols-1 gap-4 sm:grid-cols-2">
        <FormModalField
          id="senior-first-name"
          label={t('common:firstName')}
          type="text"
          autoFocus
          autoComplete="off"
          maxLength={SENIOR_NAME_MAX_LENGTH}
          value={firstName}
          onChange={(event) => {
            setFirstName(event.target.value);
            clearError('first_name');
          }}
          error={errors.first_name}
        />
        <FormModalField
          id="senior-last-name"
          label={t('common:lastName')}
          type="text"
          autoComplete="off"
          maxLength={SENIOR_NAME_MAX_LENGTH}
          value={lastName}
          onChange={(event) => {
            setLastName(event.target.value);
            clearError('last_name');
          }}
          error={errors.last_name}
        />
      </div>

      <div
        role="group"
        aria-labelledby="senior-sex-label"
        aria-describedby={errors.sex ? 'senior-sex-error' : undefined}
        className="mt-4"
      >
        <p id="senior-sex-label" className="mb-1.5 text-[13px] font-medium text-slate-600">
          {t('form.sex.label')}
        </p>
        <OptionCardGroup
          value={sex}
          onChange={(value) => {
            setSex(value);
            clearError('sex');
          }}
          options={sexOptions}
          size="sm"
          className="grid-cols-2"
          invalid={Boolean(errors.sex)}
        />
        {errors.sex && (
          <p id="senior-sex-error" className={`mt-1.5 ${errorTextClass}`}>
            {errors.sex}
          </p>
        )}
      </div>

      <div className="mt-6 border-t border-[#EFEBF6] pt-5">
        <div className="flex items-start justify-between gap-6">
          <div>
            <p id="wake-up-alert-label" className="text-sm font-semibold text-[#2A1045]">
              {t('form.wakeUpAlert')}
            </p>
            <p className="mt-1 text-[13px] leading-relaxed text-slate-500">
              {t('form.wakeUpAlertHint')}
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
            <TimeInput
              value={wakeUpTime}
              onChange={setWakeUpTime}
              stepMinutes={30}
              aria-labelledby="wake-up-alert-label"
            />
          </div>
        </Collapse>
      </div>
    </FormModal>
  );
};
