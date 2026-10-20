import { useEffect, useState } from 'react';
import { createPortal } from 'react-dom';
import { QRCodeSVG } from 'qrcode.react';
import { CircleCheck, LoaderCircle, TimerOff, X } from 'lucide-react';
import logoDark from '../assets/logo_dark.svg';
import { createPairingCode, getSeniorPairedAt } from '../api/seniors';
import { getSeniorFullName, type Senior } from '../features/seniors/seniors-data';

type PairingState =
  | { status: 'loading' }
  // ttlMs: the code's lifetime as seen at receipt, the base of the progress bar
  | { status: 'ready'; code: string; expiresAt: number; ttlMs: number }
  | { status: 'paired' }
  | { status: 'expired' }
  | { status: 'error' };

const modalKeyframes = `
@keyframes senior-modal-backdrop { from { opacity: 0; } to { opacity: 1; } }
@keyframes senior-modal-panel {
  from { opacity: 0; transform: translateY(12px) scale(0.98); }
  to { opacity: 1; transform: translateY(0) scale(1); }
}
`;

// 1×1 transparent GIF, only used to make qrcode.react cut out the middle of the code
const BLANK_IMAGE = 'data:image/gif;base64,R0lGODlhAQABAIAAAAAAAP///yH5BAEAAAAALAAAAAABAAEAAAIBRAA7';

// Under this many ms left the countdown turns red
const EXPIRING_SOON_MS = 30_000;

// Mirrors PAIRING_CODE_TTL on the backend: expires_at minus this is when the code was issued
const PAIRING_CODE_TTL_MS = 10 * 60_000;

const PAIRED_POLL_INTERVAL_MS = 3_000;

// The last check runs this long after the expiry: a phone that claimed the code just before
// it expired may still be waiting on Firebase, and paired_at is committed only after that
const FINAL_CHECK_DELAY_MS = 2_000;

const formatRemaining = (ms: number) => {
  const totalSeconds = Math.ceil(ms / 1000);
  return `${Math.floor(totalSeconds / 60)}:${String(totalSeconds % 60).padStart(2, '0')}`;
};

// "K7MPQ2XA" -> "K7MP-Q2XA", easier to type in; the backend ignores the dash
const formatCode = (code: string) => code.replace(/^(.{4})(?=.)/, '$1-');

export const PairingQrModal = ({
  senior,
  onClose,
}: {
  senior: Senior;
  onClose: () => void;
}) => {
  const [pairing, setPairing] = useState<PairingState>({ status: 'loading' });
  const [remainingMs, setRemainingMs] = useState(0);
  // Bumped to request a new code
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    let cancelled = false;
    createPairingCode(senior.id)
      .then(({ code, expires_at }) => {
        if (cancelled) return;
        const expiresAt = new Date(expires_at).getTime();
        const ttlMs = Math.max(0, expiresAt - Date.now());
        setRemainingMs(ttlMs);
        setPairing({ status: 'ready', code, expiresAt, ttlMs });
      })
      .catch(() => {
        if (!cancelled) setPairing({ status: 'error' });
      });
    return () => {
      cancelled = true;
    };
  }, [senior.id, attempt]);

  // Only counts down; whether the code expired unused is decided by the final check below
  const readyExpiresAt = pairing.status === 'ready' ? pairing.expiresAt : null;
  useEffect(() => {
    if (readyExpiresAt === null) return;
    const timer = setInterval(() => {
      const left = Math.max(0, readyExpiresAt - Date.now());
      setRemainingMs(left);
      if (left === 0) clearInterval(timer);
    }, 250);
    return () => clearInterval(timer);
  }, [readyExpiresAt]);

  // The backend sets paired_at when the phone claims a code. Both times come from the
  // server's clock, so a paired_at after this code was issued means it was used
  useEffect(() => {
    if (readyExpiresAt === null) return;
    const issuedAt = readyExpiresAt - PAIRING_CODE_TTL_MS;
    const finalCheckAt = readyExpiresAt + FINAL_CHECK_DELAY_MS;
    let cancelled = false;
    let timer: ReturnType<typeof setTimeout>;

    // The next check comes after the usual interval, but never later than the final one
    const scheduleNext = () =>
      setTimeout(poll, Math.max(0, Math.min(PAIRED_POLL_INTERVAL_MS, finalCheckAt - Date.now())));

    // setTimeout chain instead of setInterval, so a slow response never overlaps the next one
    const poll = async () => {
      let pairedAt: string | null = null;
      try {
        pairedAt = await getSeniorPairedAt(senior.id);
      } catch {
        // A failed check is not a failed pairing; the next one may succeed
      }
      if (cancelled) return;

      if (pairedAt !== null && new Date(pairedAt).getTime() >= issuedAt) {
        setPairing({ status: 'paired' });
      } else if (Date.now() >= finalCheckAt) {
        // The final check, after the expiry, still saw no pairing
        setPairing({ status: 'expired' });
      } else {
        timer = scheduleNext();
      }
    };

    timer = scheduleNext();
    return () => {
      cancelled = true;
      clearTimeout(timer);
    };
  }, [senior.id, readyExpiresAt]);

  const requestNewCode = () => {
    setPairing({ status: 'loading' });
    setAttempt((current) => current + 1);
  };

  useEffect(() => {
    const handleEscape = (event: KeyboardEvent) => {
      if (event.key === 'Escape') onClose();
    };
    document.addEventListener('keydown', handleEscape);
    return () => document.removeEventListener('keydown', handleEscape);
  }, [onClose]);

  const isExpiringSoon = remainingMs <= EXPIRING_SOON_MS;
  const progress = pairing.status === 'ready' && pairing.ttlMs > 0 ? remainingMs / pairing.ttlMs : 0;

  // No close on backdrop click
  return createPortal(
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-[#1A0B2E]/45 p-4 backdrop-blur-[3px] animate-[senior-modal-backdrop_180ms_ease-out] motion-reduce:animate-none">
      <style>{modalKeyframes}</style>
      <div
        role="dialog"
        aria-modal="true"
        aria-labelledby="pairing-title"
        className="relative w-full max-w-[400px] max-h-full overflow-y-auto rounded-3xl border border-[#E3DEF0] bg-white shadow-[0_32px_80px_rgba(26,11,46,0.28)] animate-[senior-modal-panel_220ms_cubic-bezier(0.16,1,0.3,1)] motion-reduce:animate-none"
      >
        <button
          type="button"
          onClick={onClose}
          aria-label="Zamknij"
          className="absolute right-4 top-4 flex h-8 w-8 items-center justify-center rounded-full text-slate-400 cursor-pointer transition-colors hover:bg-[#F3EFFA] hover:text-[#3A1A5C] focus-visible:outline-none focus-visible:ring-4 focus-visible:ring-[#8873AD]/20"
        >
          <X size={18} />
        </button>

        {pairing.status === 'paired' ? (
          <div className="px-7 pt-7 pb-7 sm:px-8 sm:pt-8 text-center">
            <div className="mx-auto mt-2 flex h-14 w-14 items-center justify-center rounded-full bg-emerald-50 text-emerald-600">
              <CircleCheck size={26} strokeWidth={1.75} />
            </div>
            <h2 id="pairing-title" className="mt-4 text-[22px] font-bold tracking-tight text-[#2A1045]">
              Telefon połączony
            </h2>
            <p role="status" className="mx-auto mt-2 max-w-[18rem] text-[13px] leading-relaxed text-slate-500">
              <span className="font-medium text-[#2A1045] wrap-break-word">{getSeniorFullName(senior)}</span> może
              już korzystać z aplikacji Grandly na swoim telefonie.
            </p>
            <div className="mt-7 flex justify-center">
              <button
                type="button"
                onClick={onClose}
                className="h-11 rounded-xl bg-[#3A1A5C] px-6 text-sm font-semibold text-white cursor-pointer shadow-[0_8px_20px_rgba(58,26,92,0.25)] transition-all duration-200 hover:-translate-y-px hover:bg-[#2A1045] hover:shadow-[0_12px_28px_rgba(58,26,92,0.32)] focus-visible:outline-none focus-visible:ring-4 focus-visible:ring-[#8873AD]/30 active:translate-y-0"
              >
                Gotowe
              </button>
            </div>
          </div>
        ) : pairing.status === 'expired' || pairing.status === 'error' ? (
          <div className="px-7 pt-7 pb-7 sm:px-8 sm:pt-8 text-center">
            <div className="mx-auto mt-2 flex h-14 w-14 items-center justify-center rounded-full bg-rose-50 text-rose-500">
              <TimerOff size={26} strokeWidth={1.75} />
            </div>
            <h2 id="pairing-title" className="mt-4 text-[22px] font-bold tracking-tight text-[#2A1045]">
              {pairing.status === 'expired' ? 'Kod wygasł' : 'Nie udało się wygenerować kodu'}
            </h2>
            <p role="alert" className="mx-auto mt-2 max-w-[18rem] text-[13px] leading-relaxed text-slate-500">
              {pairing.status === 'expired'
                ? 'Kod nie jest już ważny. Jeśli telefon seniora nie został połączony, wygeneruj nowy kod.'
                : 'Sprawdź połączenie z internetem i spróbuj ponownie.'}
            </p>
            <div className="mt-7 flex flex-col-reverse gap-2 sm:flex-row sm:justify-center">
              <button
                type="button"
                onClick={onClose}
                className="h-11 rounded-xl px-5 text-sm font-medium text-slate-600 cursor-pointer transition-colors hover:bg-[#F0EBF7] hover:text-[#3A1A5C] focus-visible:outline-none focus-visible:ring-4 focus-visible:ring-[#8873AD]/20"
              >
                Zamknij
              </button>
              <button
                type="button"
                onClick={requestNewCode}
                className="h-11 rounded-xl bg-[#3A1A5C] px-6 text-sm font-semibold text-white cursor-pointer shadow-[0_8px_20px_rgba(58,26,92,0.25)] transition-all duration-200 hover:-translate-y-px hover:bg-[#2A1045] hover:shadow-[0_12px_28px_rgba(58,26,92,0.32)] focus-visible:outline-none focus-visible:ring-4 focus-visible:ring-[#8873AD]/30 active:translate-y-0"
              >
                Wygeneruj nowy kod
              </button>
            </div>
          </div>
        ) : (
          <div className="px-7 pt-7 pb-7 sm:px-8 sm:pt-8 text-center">
            <h2 id="pairing-title" className="text-[22px] font-bold tracking-tight text-[#2A1045]">
              Połącz telefon seniora
            </h2>
            <p className="mx-auto mt-2 max-w-[18rem] text-[13px] leading-relaxed text-slate-500">
              Zeskanuj kod w aplikacji Grandly na telefonie, z którego korzysta{' '}
              <span className="font-medium text-[#2A1045] wrap-break-word">{getSeniorFullName(senior)}</span>.
            </p>

            <div className="mx-auto mt-6 w-fit rounded-2xl border border-[#E3DEF0] bg-white p-4 shadow-[0_12px_32px_rgba(58,26,92,0.08)]">
              {pairing.status === 'ready' ? (
                <div className="relative">
                  {/* Level H tolerates ~30% damage, which covers the area cut out of the middle.
                      The cut-out uses a blank image; the logo sits in its own badge on top, because
                      the heart tapers down and left the bottom of a bare cut-out looking empty */}
                  <QRCodeSVG
                    value={pairing.code}
                    size={192}
                    level="H"
                    fgColor="#3A1A5C"
                    bgColor="#FFFFFF"
                    imageSettings={{ src: BLANK_IMAGE, height: 52, width: 52, excavate: true }}
                  />
                  <div className="absolute left-1/2 top-1/2 flex h-12 w-12 -translate-x-1/2 -translate-y-1/2 items-center justify-center rounded-xl bg-white shadow-[0_0_0_1px_#E3DEF0]">
                    {/* Nudged down: the heart's visual centre sits above its geometric one */}
                    <img src={logoDark} alt="" className="h-8 w-8 translate-y-px" />
                  </div>
                </div>
              ) : (
                <div className="flex h-48 w-48 items-center justify-center text-[#8873AD]" aria-label="Generowanie kodu">
                  <LoaderCircle size={28} className="animate-spin" />
                </div>
              )}
            </div>

            <p className="mt-5 text-[13px] text-slate-500">Lub wpisz kod ręcznie</p>
            <p className="mt-1 h-8 font-mono text-2xl font-semibold tracking-[0.2em] text-[#2A1045]">
              {pairing.status === 'ready' ? formatCode(pairing.code) : ''}
            </p>

            <div className="mx-auto mt-6 max-w-[240px]">
              <div className="h-1 overflow-hidden rounded-full bg-[#EFEBF6]">
                <div
                  className={`h-full rounded-full transition-[width,background-color] duration-300 ease-linear ${
                    isExpiringSoon ? 'bg-rose-400' : 'bg-[#8873AD]'
                  }`}
                  style={{ width: `${progress * 100}%` }}
                />
              </div>
              <p
                role="timer"
                aria-live="off"
                className={`mt-2 text-[13px] tabular-nums ${isExpiringSoon ? 'text-rose-600' : 'text-slate-500'}`}
              >
                {pairing.status === 'ready' && remainingMs === 0 ? (
                  'Sprawdzanie połączenia…'
                ) : pairing.status === 'ready' ? (
                  <>
                    Kod wygaśnie za <span className="font-semibold">{formatRemaining(remainingMs)}</span>
                  </>
                ) : (
                  'Generowanie kodu…'
                )}
              </p>
            </div>
          </div>
        )}
      </div>
    </div>,
    document.body,
  );
};
