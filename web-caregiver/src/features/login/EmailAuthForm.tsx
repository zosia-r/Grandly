import React, { useState } from "react";
import type { FormEvent, InputHTMLAttributes } from "react";
import { Eye, EyeOff, LoaderCircle, MailCheck } from "lucide-react";
import { useTranslation } from "react-i18next";
import { FormModalField } from "../../components/FormModal";
import { modalInputClass } from "../../components/form-input";
import { FixErrorsNotice } from "../../components/form-feedback";
import { hasErrors, shakeClass, useFocusOnInvalid, useInvalidSubmit } from "../../hooks/useFormFeedback";
import { errorTextClass } from "../../components/ui";
import { loginWithEmail, registerWithEmail, resetPassword } from "../../firebase";
import { sanitizeText, validatePersonName, PERSON_NAME_MAX_LENGTH } from "../../validation/text";
import {
  EMAIL_MAX_LENGTH,
  validateEmail,
  validateNewPassword,
  validatePasswordConfirmation,
  validatePasswordPresent,
} from "../../validation/credentials";
import { getAuthErrorMessage } from "./auth-errors";

export type EmailAuthMode = "signIn" | "register" | "reset";

type Field = "firstName" | "lastName" | "email" | "password" | "passwordConfirmation";
type FieldErrors = Partial<Record<Field, string>>;

const PasswordField = ({
  id,
  label,
  error,
  hint,
  ...props
}: InputHTMLAttributes<HTMLInputElement> & { id: string; label: string; error?: string; hint?: string }) => {
  const { t } = useTranslation("login");
  const [visible, setVisible] = useState(false);
  const describedBy = [error && `${id}-error`, hint && `${id}-hint`].filter(Boolean).join(" ") || undefined;

  return (
    <div>
      <label htmlFor={id} className="mb-1.5 block text-[13px] font-medium text-slate-600">
        {label}
      </label>
      <div className="relative">
        <input
          {...props}
          id={id}
          type={visible ? "text" : "password"}
          aria-invalid={Boolean(error)}
          aria-describedby={describedBy}
          className={`${modalInputClass(Boolean(error))} pr-11`}
        />
        <button
          type="button"
          onClick={() => setVisible((v) => !v)}
          // A toggle keeps one label; aria-pressed tells whether the password is shown
          aria-label={t("form.showPassword")}
          aria-pressed={visible}
          className="absolute right-1.5 top-1/2 flex h-8 w-8 -translate-y-1/2 cursor-pointer items-center justify-center rounded-lg text-slate-400 transition-colors hover:bg-[#F3EFFA] hover:text-[#3A1A5C] focus-visible:outline-none focus-visible:ring-4 focus-visible:ring-[#8873AD]/20"
        >
          {visible ? <EyeOff size={17} aria-hidden /> : <Eye size={17} aria-hidden />}
        </button>
      </div>
      {error ? (
        <p id={`${id}-error`} className={`mt-1.5 ${errorTextClass}`}>
          {error}
        </p>
      ) : (
        hint && (
          <p id={`${id}-hint`} className="mt-1.5 text-xs text-slate-500">
            {hint}
          </p>
        )
      )}
    </div>
  );
};

// Sign-in, registration and password reset with an email address. Successful sign-ins are picked up
// by onAuthStateChanged in AuthProvider; Firebase errors go to the banner of the login screen
export const EmailAuthForm: React.FC<{
  mode: EmailAuthMode;
  onModeChange: (mode: EmailAuthMode) => void;
  // Another sign-in (Google) is running
  disabled: boolean;
  submitting: boolean;
  onSubmittingChange: (submitting: boolean) => void;
  onError: (message: string | null) => void;
}> = ({ mode, onModeChange, disabled, submitting, onSubmittingChange, onError }) => {
  const busy = disabled || submitting;
  const { t } = useTranslation(["login", "common"]);
  const [firstName, setFirstName] = useState("");
  const [lastName, setLastName] = useState("");
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [passwordConfirmation, setPasswordConfirmation] = useState("");
  const [errors, setErrors] = useState<FieldErrors>({});
  // The address a reset link was sent to
  const [resetSentTo, setResetSentTo] = useState<string | null>(null);
  // A submit that failed validation shakes the button and moves focus to the first invalid field
  const { invalidAttempts, reportInvalid } = useInvalidSubmit();
  const { formRef } = useFocusOnInvalid(invalidAttempts);

  const changeMode = (next: EmailAuthMode) => {
    if (busy) return;
    setErrors({});
    setPassword("");
    setPasswordConfirmation("");
    setResetSentTo(null);
    onError(null);
    onModeChange(next);
  };

  const validate = (): FieldErrors => {
    const result: FieldErrors = { email: validateEmail(email) };
    if (mode === "signIn") result.password = validatePasswordPresent(password);
    if (mode === "register") {
      result.firstName = validatePersonName(firstName, "firstName");
      result.lastName = validatePersonName(lastName, "lastName");
      result.password = validateNewPassword(password);
      result.passwordConfirmation = validatePasswordConfirmation(password, passwordConfirmation);
    }
    return Object.fromEntries(Object.entries(result).filter(([, message]) => message)) as FieldErrors;
  };

  const handleSubmit = async (event: FormEvent) => {
    event.preventDefault();
    if (busy) return;
    // A new attempt: the banner with the previous attempt's error goes away
    onError(null);

    const fieldErrors = validate();
    setErrors(fieldErrors);
    if (hasErrors(fieldErrors)) {
      reportInvalid();
      return;
    }

    onSubmittingChange(true);
    try {
      if (mode === "signIn") {
        await loginWithEmail(email, password);
      } else if (mode === "register") {
        await registerWithEmail(email, password, sanitizeText(firstName), sanitizeText(lastName));
      } else {
        await resetPassword(email);
        setResetSentTo(email.trim());
      }
    } catch (err) {
      console.error("Email sign-in failed:", err);
      onError(getAuthErrorMessage(err));
    } finally {
      onSubmittingChange(false);
    }
  };

  const clearFieldError = (field: Field) =>
    setErrors((current) => (current[field] ? { ...current, [field]: undefined } : current));

  const submitLabel = {
    signIn: submitting ? t("signingIn") : t("form.signIn"),
    register: submitting ? t("form.registering") : t("form.register"),
    reset: submitting ? t("form.sending") : t("form.sendResetLink"),
  }[mode];

  if (mode === "reset" && resetSentTo) {
    return (
      <div className="mt-6">
        <div role="status" className="flex items-start gap-3 rounded-xl bg-[#F3EFFA] px-4 py-3 text-sm text-[#3A1A5C]">
          <MailCheck size={18} className="mt-0.5 flex-shrink-0 text-[#6B4D8C]" aria-hidden />
          <span>{t("form.resetSent", { email: resetSentTo })}</span>
        </div>
        <ModeLink onClick={() => changeMode("signIn")} className="mx-auto mt-6 block text-sm">
          {t("form.backToSignIn")}
        </ModeLink>
      </div>
    );
  }

  return (
    <form ref={formRef} onSubmit={handleSubmit} noValidate className="mt-6">
      <div className="flex flex-col gap-4">
        {mode === "register" && (
          <div className="grid gap-4 sm:grid-cols-2">
            <FormModalField
              id="register-first-name"
              label={t("common:firstName")}
              autoComplete="given-name"
              maxLength={PERSON_NAME_MAX_LENGTH}
              value={firstName}
              error={errors.firstName}
              onChange={(e) => {
                setFirstName(e.target.value);
                clearFieldError("firstName");
              }}
            />
            <FormModalField
              id="register-last-name"
              label={t("common:lastName")}
              autoComplete="family-name"
              maxLength={PERSON_NAME_MAX_LENGTH}
              value={lastName}
              error={errors.lastName}
              onChange={(e) => {
                setLastName(e.target.value);
                clearFieldError("lastName");
              }}
            />
          </div>
        )}

        <FormModalField
          id="auth-email"
          label={t("form.email")}
          type="email"
          inputMode="email"
          // The account's username in every mode, so password managers store it with the password
          autoComplete="username"
          maxLength={EMAIL_MAX_LENGTH}
          value={email}
          error={errors.email}
          onChange={(e) => {
            setEmail(e.target.value);
            clearFieldError("email");
          }}
        />

        {mode !== "reset" && (
          <PasswordField
            id="auth-password"
            label={t("form.password")}
            autoComplete={mode === "register" ? "new-password" : "current-password"}
            value={password}
            error={errors.password}
            hint={mode === "register" ? t("form.passwordHint") : undefined}
            onChange={(e) => {
              setPassword(e.target.value);
              clearFieldError("password");
            }}
          />
        )}

        {mode === "register" && (
          <PasswordField
            id="auth-password-confirmation"
            label={t("form.passwordConfirmation")}
            autoComplete="new-password"
            value={passwordConfirmation}
            error={errors.passwordConfirmation}
            onChange={(e) => {
              setPasswordConfirmation(e.target.value);
              clearFieldError("passwordConfirmation");
            }}
          />
        )}

        {mode === "signIn" && (
          <div className="-mt-1 flex justify-end">
            <button
              type="button"
              onClick={() => changeMode("reset")}
              disabled={busy}
              className="cursor-pointer rounded text-[13px] font-medium text-[#6B4D8C] hover:underline focus-visible:outline-none focus-visible:ring-4 focus-visible:ring-[#8873AD]/20 disabled:cursor-not-allowed disabled:opacity-60 disabled:no-underline"
            >
              {t("form.forgotPassword")}
            </button>
          </div>
        )}
      </div>

      {hasErrors(errors) && (
        <div className="mt-6">
          <FixErrorsNotice show />
        </div>
      )}

      <button
        key={invalidAttempts}
        type="submit"
        disabled={busy}
        className={`mt-6 ${invalidAttempts > 0 ? shakeClass : ""} flex h-12 w-full cursor-pointer items-center justify-center gap-2 rounded-xl bg-[#6B4D8C] px-5 text-[15px] font-semibold text-white shadow-[0_10px_24px_rgba(107,77,140,0.25)] transition-colors hover:bg-[#5A3F75] focus-visible:outline-none focus-visible:ring-4 focus-visible:ring-[#8873AD]/30 disabled:cursor-not-allowed disabled:opacity-60`}
      >
        {submitting && <LoaderCircle size={18} className="animate-spin" aria-hidden />}
        {submitLabel}
      </button>

      <p className="mt-6 text-center text-sm text-slate-500">
        {mode === "signIn" && (
          <>
            {t("form.noAccount")}{" "}
            <ModeLink onClick={() => changeMode("register")} disabled={busy}>{t("form.register")}</ModeLink>
          </>
        )}
        {mode === "register" && (
          <>
            {t("form.haveAccount")}{" "}
            <ModeLink onClick={() => changeMode("signIn")} disabled={busy}>{t("form.signIn")}</ModeLink>
          </>
        )}
        {mode === "reset" && <ModeLink onClick={() => changeMode("signIn")} disabled={busy}>{t("form.backToSignIn")}</ModeLink>}
      </p>
    </form>
  );
};

const ModeLink = ({
  onClick,
  disabled = false,
  className = "",
  children,
}: {
  onClick: () => void;
  disabled?: boolean;
  className?: string;
  children: React.ReactNode;
}) => (
  <button
    type="button"
    onClick={onClick}
    disabled={disabled}
    className={`cursor-pointer rounded font-semibold text-[#6B4D8C] hover:underline focus-visible:outline-none focus-visible:ring-4 focus-visible:ring-[#8873AD]/20 disabled:cursor-not-allowed disabled:opacity-60 disabled:no-underline ${className}`}
  >
    {children}
  </button>
);
