import { useCallback, useState, type FormEvent } from 'react';
import { BellRing, CircleCheck, Phone } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { useAuth } from '../../auth/auth-context';
import { FormModal, FormModalField } from '../../components/FormModal';
import { useInvalidSubmit } from '../../hooks/useFormFeedback';
import { IconTile, SecondaryButton } from '../../components/ui';
import { normalizePhoneNumber, PHONE_INPUT_MAX_LENGTH } from '../../validation/phone';
import { useAlerts } from '../alerts/alerts-context';
import type { PushStatus } from '../alerts/usePushNotifications';
import { validateCaregiverForm } from './account-data';

// Push can be offered when the browser supports it and has not blocked it
const canOfferPush = (status: PushStatus) => status === 'default' || status === 'failed';

// Shown on every visit (each load of the app) while push notifications are off and the browser allows them,
// or while the caregiver has no phone number for SOS calls. Only the missing parts are shown.
export const OnboardingPrompt = () => {
  const { caregiver } = useAuth();
  const { pushStatus } = useAlerts();
  const [closed, setClosed] = useState(false);
  const close = useCallback(() => setClosed(true), []);

  // Decided once when the app opens: enabling push inside the dialog must not hide its section
  const [sections] = useState(() => ({
    push: canOfferPush(pushStatus),
    phone: Boolean(caregiver) && !caregiver!.phone_number,
  }));

  if (!caregiver || closed || (!sections.push && !sections.phone)) return null;
  return <OnboardingModal showPush={sections.push} showPhone={sections.phone} onClose={close} />;
};

const OnboardingModal = ({ showPush, showPhone, onClose }: { showPush: boolean; showPhone: boolean; onClose: () => void }) => {
  const { t } = useTranslation(['account', 'common']);
  const { caregiver, updateCaregiver } = useAuth();
  const { pushStatus, enablePush } = useAlerts();
  const [phoneNumber, setPhoneNumber] = useState(caregiver?.phone_number ?? '');
  const [phoneError, setPhoneError] = useState<string | undefined>();
  const [isEnablingPush, setIsEnablingPush] = useState(false);
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [submitError, setSubmitError] = useState<string | null>(null);
  const { invalidAttempts, reportInvalid } = useInvalidSubmit();

  const handleEnablePush = async () => {
    setIsEnablingPush(true);
    await enablePush();
    setIsEnablingPush(false);
  };

  const handleSubmit = async (event: FormEvent) => {
    event.preventDefault();
    if (isSubmitting || !caregiver) return;
    setSubmitError(null);
    const phone = phoneNumber.trim();
    if (!showPhone || !phone) {
      onClose();
      return;
    }
    const errors = validateCaregiverForm({
      first_name: caregiver.first_name,
      last_name: caregiver.last_name,
      phone_number: phone,
    });
    if (errors.phone_number) {
      setPhoneError(errors.phone_number);
      reportInvalid();
      return;
    }

    setIsSubmitting(true);
    try {
      await updateCaregiver({
        first_name: caregiver.first_name,
        last_name: caregiver.last_name,
        phone_number: normalizePhoneNumber(phone),
      });
      onClose();
    } catch {
      setSubmitError(t('common:saveError'));
      setIsSubmitting(false);
    }
  };

  const pushEnabled = pushStatus === 'enabled';

  return (
    <FormModal
      title={showPhone ? t('onboarding.title') : t('onboarding.pushOnlyTitle')}
      titleId="onboarding-title"
      submitLabel={showPhone ? t('common:save') : t('common:close')}
      submittingLabel={t('common:saving')}
      cancelLabel={showPhone ? t('onboarding.skip') : t('onboarding.later')}
      isSubmitting={isSubmitting}
      submitError={submitError}
      hasFieldErrors={Boolean(phoneError)}
      invalidAttempts={invalidAttempts}
      onSubmit={handleSubmit}
      onClose={onClose}
    >
      {showPush && showPhone && (
        <p className="mx-auto mt-2 max-w-sm text-center text-sm leading-relaxed text-slate-600">{t('onboarding.intro')}</p>
      )}

      {showPush && (
      <section className="mt-6 flex items-start gap-3">
        <IconTile tone="purple">
          <BellRing size={18} />
        </IconTile>
        <div className="min-w-0 flex-1">
          <h3 className="text-sm font-semibold text-[#2A1045]">{t('onboarding.push.title')}</h3>
          <p className="mt-1 text-[13px] leading-relaxed text-slate-500">{t('onboarding.push.text')}</p>
          <p className="mt-1 text-[13px] leading-relaxed text-slate-500">{t('onboarding.push.canTurnOff')}</p>
          <div className="mt-3">
            {pushEnabled ? (
              <p role="status" className="flex items-center gap-1.5 text-sm font-semibold text-emerald-600">
                <CircleCheck size={16} />
                {t('onboarding.push.enabled')}
              </p>
            ) : pushStatus === 'denied' || pushStatus === 'unsupported' ? (
              <p role="status" className="text-[13px] font-medium text-rose-600">
                {t(`onboarding.push.${pushStatus}`)}
              </p>
            ) : (
              <SecondaryButton onClick={isEnablingPush ? undefined : () => void handleEnablePush()}>
                {isEnablingPush ? t('common:loading') : t('onboarding.push.enable')}
              </SecondaryButton>
            )}
            {pushStatus === 'failed' && (
              <p className="mt-1.5 text-xs font-medium text-rose-600">{t('menu.notifications.failed')}</p>
            )}
          </div>
        </div>
      </section>
      )}

      {showPhone && (
      <section className={`mt-6 flex items-start gap-3 ${showPush ? 'border-t border-[#EFEBF6] pt-6' : ''}`}>
        <IconTile tone="purple">
          <Phone size={18} />
        </IconTile>
        <div className="min-w-0 flex-1">
          <h3 className="text-sm font-semibold text-[#2A1045]">{t('onboarding.phone.title')}</h3>
          <p className="mt-1 mb-3 text-[13px] leading-relaxed text-slate-500">{t('onboarding.phone.text')}</p>
          <FormModalField
            id="onboarding-phone-number"
            label={t('edit.phoneNumber')}
            type="tel"
            autoComplete="tel"
            inputMode="tel"
            maxLength={PHONE_INPUT_MAX_LENGTH}
            placeholder="+48 600 000 000"
            value={phoneNumber}
            onChange={(event) => {
              setPhoneNumber(event.target.value);
              setPhoneError(undefined);
            }}
            error={phoneError}
          />
        </div>
      </section>
      )}
    </FormModal>
  );
};
