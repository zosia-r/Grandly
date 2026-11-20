import { useRef, useState, type ChangeEvent, type FormEvent, type ReactNode } from 'react';
import { Camera, Mars, UserPlus, Venus } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { Collapse, Dropdown, OptionCardGroup, Switch, type IconOption } from '../../components/ui';
import { FormModal, FormModalField } from '../../components/FormModal';
import {
  readPhotoAsDataUrl,
  sanitizePersonName,
  SENIOR_PHOTO_TYPES,
  SENIOR_NAME_MAX_LENGTH,
  SENIOR_SEXES,
  validateSeniorForm,
  type Senior,
  type SeniorFieldErrors,
  type SeniorFormData,
  type SeniorSex,
} from './seniors-data';
import { SeniorAvatar } from './SeniorAvatar';

// 00:00 – 23:30 every 30 min
const WAKE_UP_TIME_OPTIONS = Array.from({ length: 48 }, (_, i) => {
  const hours = String(Math.floor(i / 2)).padStart(2, '0');
  const time = `${hours}:${i % 2 ? '30' : '00'}`;
  return { value: time, label: time };
});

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
  onSubmit: (data: SeniorFormData, photoUrl: string | null) => Promise<void>;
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
  const [photoUrl, setPhotoUrl] = useState(senior?.photo_url ?? null);
  const [photoError, setPhotoError] = useState<string | null>(null);
  const [errors, setErrors] = useState<SeniorFieldErrors>({});
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [submitError, setSubmitError] = useState<string | null>(null);
  const photoInputRef = useRef<HTMLInputElement>(null);

  const sexOptions: IconOption<SeniorSex>[] = SENIOR_SEXES.map((value) => ({
    value,
    label: t(`form.sex.${value}`),
    icon: SEX_ICON[value],
  }));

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
    const draft = {
      first_name: sanitizePersonName(firstName),
      last_name: sanitizePersonName(lastName),
      sex,
      wake_up_alert_time: hasWakeUpAlert && wakeUpTime ? wakeUpTime : null,
    };
    const fieldErrors = validateSeniorForm(draft);
    setErrors(fieldErrors);
    if (Object.keys(fieldErrors).length > 0 || !draft.sex) return;
    const data: SeniorFormData = { ...draft, sex: draft.sex };

    setIsSubmitting(true);
    setSubmitError(null);
    try {
      await onSubmit(data, photoUrl);
    } catch {
      setSubmitError(copy.error);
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
      onSubmit={handleSubmit}
      onClose={onClose}
    >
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
            {previewName || t('common:fullName')}
          </p>
          {senior && (
            <div className="mt-1 flex flex-wrap gap-x-3 text-[13px] font-medium">
              <button
                type="button"
                onClick={() => photoInputRef.current?.click()}
                className="flex items-center gap-1 text-[#6B4D8C] cursor-pointer hover:underline"
              >
                <Camera size={14} />
                {photoUrl ? t('form.changePhoto') : t('form.addPhoto')}
              </button>
              {photoUrl && (
                <button
                  type="button"
                  onClick={() => setPhotoUrl(null)}
                  className="text-slate-500 cursor-pointer hover:text-[#3A1A5C] hover:underline"
                >
                  {t('form.removePhoto')}
                </button>
              )}
              <input ref={photoInputRef} type="file" accept={SENIOR_PHOTO_TYPES.join(',')} hidden onChange={handlePhotoChange} />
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
        />
        {errors.sex && (
          <p id="senior-sex-error" className="mt-1.5 text-xs font-medium text-[#6B4D8C]">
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
    </FormModal>
  );
};
