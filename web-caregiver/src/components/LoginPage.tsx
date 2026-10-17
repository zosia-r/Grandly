import React, { useEffect, useState } from "react";
import {
  BellRing,
  CalendarCheck,
  CircleAlert,
  FileChartColumn,
  LayoutDashboard,
  LoaderCircle,
} from "lucide-react";
import { useAuth } from "../auth/AuthContext";
import { completeRedirectLogin, loginWithGoogle } from "../firebase";
import type { LoginResult } from "../firebase";
import logoDark from "../assets/logo_dark.svg";
import logoLight from "../assets/logo_light.svg";

interface LoginPageProps {
  onLoginSuccess?: (data: LoginResult) => void;
}

// The user closing the popup is not an error worth showing
const IGNORED_AUTH_ERRORS = ["auth/popup-closed-by-user", "auth/cancelled-popup-request"];

const DEFAULT_AUTH_ERROR = "Nie udało się zalogować przez Google. Spróbuj ponownie.";

// Errors where "try again" is not enough – the user needs to know what to do
const AUTH_ERROR_MESSAGES: Record<string, string> = {
  "auth/popup-blocked": "Przeglądarka zablokowała okno logowania. Zezwól na wyskakujące okna dla tej strony i spróbuj ponownie.",
  "auth/network-request-failed": "Brak połączenia z internetem. Sprawdź połączenie i spróbuj ponownie.",
  "auth/too-many-requests": "Zbyt wiele prób logowania. Odczekaj chwilę i spróbuj ponownie.",
  "auth/user-disabled": "To konto zostało zablokowane. Skontaktuj się z administratorem.",
  "auth/unauthorized-domain": "Logowanie z tego adresu nie jest skonfigurowane. Skontaktuj się z administratorem.",
  "auth/account-exists-with-different-credential":
    "Konto z tym adresem e-mail istnieje już z inną metodą logowania.",
};

// Returns null for errors that should not be shown
const getAuthErrorMessage = (err: unknown): string | null => {
  const code = (err as { code?: string }).code;
  if (code && IGNORED_AUTH_ERRORS.includes(code)) return null;
  return (code && AUTH_ERROR_MESSAGES[code]) || DEFAULT_AUTH_ERROR;
};

const modules = [
  { icon: LayoutDashboard, title: "Dashboard", text: "Podsumowanie stanu podopiecznego" },
  { icon: BellRing, title: "Powiadomienia", text: "Alerty i zdarzenia" },
  { icon: CalendarCheck, title: "Kalendarz i leki", text: "Wizyty, przypomnienia" },
  { icon: FileChartColumn, title: "Raporty zdrowotne", text: "Wiele parametrów" },
] as const;

// Subtle background of the purple panel: drifting light blobs and floating particles
const particles = [
  { left: "8%", size: 4, duration: "22s", delay: "0s" },
  { left: "21%", size: 3, duration: "28s", delay: "-9s" },
  { left: "34%", size: 5, duration: "25s", delay: "-17s" },
  { left: "47%", size: 3, duration: "31s", delay: "-4s" },
  { left: "60%", size: 4, duration: "24s", delay: "-13s" },
  { left: "73%", size: 3, duration: "29s", delay: "-21s" },
  { left: "86%", size: 5, duration: "27s", delay: "-7s" },
  { left: "93%", size: 3, duration: "33s", delay: "-25s" },
] as const;

const backgroundKeyframes = `
@keyframes login-drift-a { 0% { transform: translate(0, 0) scale(1); } 100% { transform: translate(-60px, 80px) scale(1.15); } }
@keyframes login-drift-b { 0% { transform: translate(0, 0) scale(1); } 100% { transform: translate(70px, -60px) scale(1.1); } }
@keyframes login-drift-c { 0% { transform: translate(0, 0) scale(1); } 100% { transform: translate(90px, 40px) scale(0.9); } }
@keyframes login-float {
  0% { transform: translateY(0); opacity: 0; }
  15% { opacity: 0.25; }
  85% { opacity: 0.25; }
  100% { transform: translateY(-100vh); opacity: 0; }
}
`;

export const LoginPage: React.FC<LoginPageProps> = ({ onLoginSuccess }) => {
  const [loading, setLoading] = useState<boolean>(false);
  const [firebaseError, setFirebaseError] = useState<string | null>(null);
  // Set when Google sign-in succeeded but the backend rejected the user
  const { error: backendError, clearError } = useAuth();
  const error = firebaseError ?? backendError;

  // Shows the error of a redirect login, used when the popup is not available
  useEffect(() => {
    completeRedirectLogin().catch((err: unknown) => setFirebaseError(getAuthErrorMessage(err)));
  }, []);

  const handleGoogleLogin = async (): Promise<void> => {
    setLoading(true);
    setFirebaseError(null);
    clearError();

    try {
      const authData = await loginWithGoogle();
      onLoginSuccess?.(authData);
    } catch (err) {
      setFirebaseError(getAuthErrorMessage(err));
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="min-h-screen flex bg-[#F5F5F9] font-sans">
      {/* Brand panel with the module list – visible from lg */}
      {/* Golden ratio split: brand panel 38.2%, form 61.8% */}
      <aside className="relative hidden lg:flex lg:w-[38.2%] flex-shrink-0 flex-col overflow-hidden bg-gradient-to-br from-[#2A1045] via-[#3A1A5C] to-[#6B4D8C] px-10 xl:px-14 text-white">
        <style>{backgroundKeyframes}</style>
        <div className="pointer-events-none absolute -top-32 -right-32 h-96 w-96 rounded-full bg-[#8873AD]/30 blur-3xl animate-[login-drift-a_26s_ease-in-out_infinite_alternate] motion-reduce:animate-none" />
        <div className="pointer-events-none absolute -bottom-40 -left-24 h-[28rem] w-[28rem] rounded-full bg-[#B9A6E0]/20 blur-3xl animate-[login-drift-b_32s_ease-in-out_infinite_alternate] motion-reduce:animate-none" />
        <div className="pointer-events-none absolute top-1/3 -left-20 h-72 w-72 rounded-full bg-[#6B4D8C]/40 blur-3xl animate-[login-drift-c_38s_ease-in-out_infinite_alternate] motion-reduce:animate-none" />
        {particles.map((p, i) => (
          <span
            key={i}
            className="pointer-events-none absolute bottom-0 rounded-full bg-white opacity-0 animate-[login-float_linear_infinite] motion-reduce:hidden"
            style={{
              left: p.left,
              width: p.size,
              height: p.size,
              animationDuration: p.duration,
              animationDelay: p.delay,
            }}
          />
        ))}

        {/* The divider splits the panel height by the golden ratio: 61.8% top, 38.2% bottom */}
        <div className="relative flex min-h-0 flex-[1.618_1_0%] flex-col items-center justify-center pt-10 text-center">
          <div className="absolute h-72 w-72 rounded-full bg-[#B9A6E0]/25 blur-3xl" />
          <img
            src={logoDark}
            alt="Logo Grandly"
            className="relative h-32 w-32 xl:h-40 xl:w-40 drop-shadow-[0_12px_32px_rgba(20,6,40,0.45)]"
          />
          <h2 className="relative mt-6 text-5xl xl:text-6xl font-bold tracking-tight bg-gradient-to-b from-white to-[#E4D9F7] bg-clip-text text-transparent">
            Grandly
          </h2>
          <p className="relative mt-3 text-sm font-semibold uppercase tracking-[0.3em] text-white/60">Panel opiekuna</p>
        </div>

        <div className="relative flex min-h-0 flex-[1_1_0%] flex-col border-t border-white/10 pt-8 pb-8">
          <ul className="mx-auto grid w-fit grid-cols-1 gap-x-8 gap-y-3 xl:w-full xl:grid-cols-[auto_auto] xl:justify-between">
            {modules.map(({ icon: Icon, title, text }) => (
              <li key={title} className="flex items-start gap-2.5 text-white/55">
                <Icon size={16} className="mt-0.5 flex-shrink-0 text-white/40" />
                <div className="text-xs leading-snug">
                  <p className="font-medium text-white/70">{title}</p>
                  <p className="text-white/40">{text}</p>
                </div>
              </li>
            ))}
          </ul>

          <p className="mt-auto pt-6 text-center text-xs text-white/35">© Grandly {new Date().getFullYear()}</p>
        </div>
      </aside>

      {/* Login form */}
      <main className="relative flex flex-1 items-center justify-center p-6 sm:p-10">
        <div className="pointer-events-none absolute inset-0 bg-[radial-gradient(ellipse_at_top,#EEEAF5_0%,transparent_60%)] lg:hidden" />

        <div className="relative w-full max-w-md">
          <div className="mb-10 flex flex-col items-center lg:hidden">
            <img src={logoLight} alt="Logo Grandly" className="h-24 w-24 drop-shadow-[0_10px_24px_rgba(58,26,92,0.25)]" />
            <span className="mt-3 text-5xl font-bold tracking-tight bg-gradient-to-b from-[#3A1A5C] to-[#6B4D8C] bg-clip-text text-transparent">
              Grandly
            </span>
          </div>

          <div className="rounded-3xl border border-[#E3DEF0] bg-white p-8 sm:p-10 shadow-[0_24px_60px_rgba(58,26,92,0.10)]">
            <span className="inline-flex items-center rounded-full bg-[#F3EFFA] px-3 py-1 text-[11px] font-bold uppercase tracking-[0.14em] text-[#6B4D8C]">
              Panel opiekuna
            </span>
            <h1 className="mt-4 text-3xl font-bold tracking-tight text-[#2A1045]">Zaloguj się</h1>
            <p className="mt-2 text-sm text-slate-500">Użyj swojego konta Google.</p>

            {error && (
              <div
                role="alert"
                className="mt-6 flex items-start gap-3 rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-sm text-rose-700"
              >
                <CircleAlert size={18} className="mt-0.5 flex-shrink-0" />
                <span>{error}</span>
              </div>
            )}

            <button
              type="button"
              onClick={handleGoogleLogin}
              disabled={loading}
              className="mt-8 flex w-full cursor-pointer items-center justify-center gap-3 rounded-xl border border-slate-200 bg-white px-5 py-3.5 text-[15px] font-semibold text-slate-700 shadow-sm transition-all duration-200 hover:-translate-y-0.5 hover:border-[#C9BCE3] hover:shadow-[0_10px_24px_rgba(107,77,140,0.15)] focus-visible:outline-none focus-visible:ring-4 focus-visible:ring-[#8873AD]/25 active:translate-y-0 disabled:cursor-not-allowed disabled:opacity-60 disabled:hover:translate-y-0 disabled:hover:shadow-sm"
            >
              {loading ? (
                <LoaderCircle size={20} className="animate-spin text-[#6B4D8C]" />
              ) : (
                <GoogleIcon />
              )}
              {loading ? "Logowanie..." : "Zaloguj się przez Google"}
            </button>
          </div>
        </div>
      </main>
    </div>
  );
};

const GoogleIcon = () => (
  <svg width="20" height="20" viewBox="0 0 48 48" aria-hidden="true">
    <path fill="#FFC107" d="M43.6 20.5H42V20H24v8h11.3C33.7 32.7 29.2 36 24 36c-6.6 0-12-5.4-12-12s5.4-12 12-12c3.1 0 5.8 1.2 7.9 3.1l5.7-5.7C34 6.1 29.3 4 24 4 12.9 4 4 12.9 4 24s8.9 20 20 20 20-8.9 20-20c0-1.3-.1-2.4-.4-3.5z" />
    <path fill="#FF3D00" d="M6.3 14.7l6.6 4.8C14.7 15.1 19 12 24 12c3.1 0 5.8 1.2 7.9 3.1l5.7-5.7C34 6.1 29.3 4 24 4 16.3 4 9.7 8.3 6.3 14.7z" />
    <path fill="#4CAF50" d="M24 44c5.2 0 9.9-2 13.4-5.2l-6.2-5.2C29.2 35.1 26.7 36 24 36c-5.2 0-9.6-3.3-11.3-7.9l-6.5 5C9.5 39.6 16.2 44 24 44z" />
    <path fill="#1976D2" d="M43.6 20.5H42V20H24v8h11.3c-.8 2.2-2.2 4.2-4.1 5.6l6.2 5.2C37 39.2 44 34 44 24c0-1.3-.1-2.4-.4-3.5z" />
  </svg>
);
