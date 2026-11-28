import React, { useCallback, useEffect, useRef, useState } from "react";
import type { User } from "firebase/auth";
import { CircleAlert, LoaderCircle, MailCheck } from "lucide-react";
import { Trans, useTranslation } from "react-i18next";
import { useAuth } from "../../auth/auth-context";
import { sendVerificationEmail, verificationEmailCooldownLeft } from "../../firebase";
import { getAuthErrorMessage } from "./auth-errors";

type Message = { tone: "info" | "error"; text: string };

const secondsLeft = () => Math.ceil(verificationEmailCooldownLeft() / 1000);

// Shown while signed in with an email whose address is not confirmed yet: after registration, or after
// signing in to such an account later. The link opens on Firebase's page, so this view checks again
// on mount, whenever the tab regains focus and on "Continue"
export const VerifyEmail: React.FC<{
  user: User;
  onSwitchAccount: () => void;
  // Clears the login screen's error (e.g. of the registration) once the user acts here
  onAction: () => void;
}> = ({ user, onSwitchAccount, onAction }) => {
  const { t } = useTranslation("login");
  const { checkEmailVerified } = useAuth();
  const [checking, setChecking] = useState(false);
  const [message, setMessage] = useState<Message | null>(null);
  const [cooldown, setCooldown] = useState(secondsLeft);
  const [resending, setResending] = useState(false);
  // Focus and visibilitychange fire together; one check at a time is enough
  const checkingRef = useRef(false);

  // The registration sends the first email a moment after this view appears, so the countdown
  // follows the time of the last email instead of counting down on its own
  useEffect(() => {
    const timer = window.setInterval(() => setCooldown(secondsLeft()), 1000);
    return () => window.clearInterval(timer);
  }, []);

  // Background checks (mount, focus) stay silent; only "Continue" reports the result
  const check = useCallback(
    async (reportResult: boolean) => {
      if (checkingRef.current) return;
      checkingRef.current = true;
      if (reportResult) {
        onAction();
        setMessage(null);
        setChecking(true);
      }
      try {
        const verified = await checkEmailVerified();
        if (!verified && reportResult) setMessage({ tone: "info", text: t("verify.notYet") });
      } catch (err) {
        if (reportResult) setMessage({ tone: "error", text: getAuthErrorMessage(err) ?? t("authErrors.default") });
      } finally {
        checkingRef.current = false;
        if (reportResult) setChecking(false);
      }
    },
    [checkEmailVerified, onAction, t],
  );

  useEffect(() => {
    const checkWhenVisible = () => {
      if (document.visibilityState === "visible") void check(false);
    };
    checkWhenVisible();
    document.addEventListener("visibilitychange", checkWhenVisible);
    window.addEventListener("focus", checkWhenVisible);
    return () => {
      document.removeEventListener("visibilitychange", checkWhenVisible);
      window.removeEventListener("focus", checkWhenVisible);
    };
  }, [check]);

  const resend = async () => {
    if (resending || cooldown > 0) return;
    setResending(true);
    onAction();
    setMessage(null);
    try {
      await sendVerificationEmail(user);
      setCooldown(secondsLeft());
      setMessage({ tone: "info", text: t("verify.resent") });
    } catch (err) {
      setMessage({ tone: "error", text: getAuthErrorMessage(err) ?? t("authErrors.default") });
    } finally {
      setResending(false);
    }
  };

  return (
    <div>
      <div className="flex h-12 w-12 items-center justify-center rounded-2xl bg-[#F3EFFA] text-[#6B4D8C]">
        <MailCheck size={24} aria-hidden />
      </div>
      <h1 className="mt-4 text-3xl font-bold tracking-tight text-[#2A1045]">{t("verify.title")}</h1>
      <p className="mt-2 text-sm text-slate-500 wrap-break-word">
        <Trans
          t={t}
          i18nKey="verify.text"
          values={{ email: user.email ?? "" }}
          components={{ email: <span className="font-semibold text-[#3A1A5C]" /> }}
        />
      </p>
      <p className="mt-2 text-sm text-slate-500">{t("verify.spamHint")}</p>

      {message && (
        <div
          role={message.tone === "error" ? "alert" : "status"}
          className={`mt-6 flex items-start gap-3 rounded-xl px-4 py-3 text-sm ${
            message.tone === "error"
              ? "border border-rose-200 bg-rose-50 text-rose-700"
              : "bg-[#F3EFFA] text-[#3A1A5C]"
          }`}
        >
          {message.tone === "error" && <CircleAlert size={18} className="mt-0.5 flex-shrink-0" aria-hidden />}
          <span>{message.text}</span>
        </div>
      )}

      <button
        type="button"
        onClick={() => void check(true)}
        disabled={checking}
        className="mt-8 flex h-12 w-full cursor-pointer items-center justify-center gap-2 rounded-xl bg-[#6B4D8C] px-5 text-[15px] font-semibold text-white shadow-[0_10px_24px_rgba(107,77,140,0.25)] transition-colors hover:bg-[#5A3F75] focus-visible:outline-none focus-visible:ring-4 focus-visible:ring-[#8873AD]/30 disabled:cursor-not-allowed disabled:opacity-60"
      >
        {checking && <LoaderCircle size={18} className="animate-spin" aria-hidden />}
        {checking ? t("verify.checking") : t("verify.continue")}
      </button>

      <div className="mt-4 flex flex-col items-center gap-2 text-sm sm:flex-row sm:justify-between">
        <button
          type="button"
          onClick={() => void resend()}
          disabled={resending || cooldown > 0}
          className="cursor-pointer rounded font-semibold text-[#6B4D8C] hover:underline focus-visible:outline-none focus-visible:ring-4 focus-visible:ring-[#8873AD]/20 disabled:cursor-not-allowed disabled:text-slate-400 disabled:no-underline"
        >
          {cooldown > 0 ? t("verify.resendIn", { seconds: cooldown }) : t("verify.resend")}
        </button>
        <button
          type="button"
          onClick={onSwitchAccount}
          className="cursor-pointer rounded text-slate-500 hover:text-[#3A1A5C] hover:underline focus-visible:outline-none focus-visible:ring-4 focus-visible:ring-[#8873AD]/20"
        >
          {t("verify.otherAccount")}
        </button>
      </div>
    </div>
  );
};
