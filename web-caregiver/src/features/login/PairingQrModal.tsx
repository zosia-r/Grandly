import { useEffect, useState } from 'react';
import { QRCodeSVG } from 'qrcode.react';
import { Trans, useTranslation } from 'react-i18next';
import { ImageOff, LoaderCircle, TimerOff } from 'lucide-react';
import { Modal, PrimaryButton } from '../../components/ui';
import { ModalFooter, ModalTextButton, modalTitleClass } from '../../components/FormModal';
import logoDark from '../../assets/logo_dark.svg';
import { createPairingCode, getSeniorPairedAt } from '../../api/seniors';
import { getSeniorFullName, type Senior } from '../seniors/seniors-data';

type PairingState =
  | { status: 'loading' }
  // ttlMs: the code's lifetime as seen at receipt, the base of the progress bar
  | { status: 'ready'; code: string; expiresAt: number; ttlMs: number }
  | { status: 'paired' }
  | { status: 'expired' }
  | { status: 'error' };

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
const bodyTextClass = 'mx-auto mt-2 max-w-sm text-sm leading-relaxed text-slate-600';

const formatCode = (code: string) => code.replace(/^(.{4})(?=.)/, '$1-');

export const PairingQrModal = ({
  senior,
  photoWarning = null,
  onClose,
}: {
  senior: Senior;
  photoWarning?: string | null;
  onClose: () => void;
}) => {
  const { t } = useTranslation(['login', 'common']);
  const [pairing, setPairing] = useState<PairingState>({ status: 'loading' });
  const seniorName = getSeniorFullName(senior);
  const nameComponents = { name: <span className="font-medium text-[#2A1045] wrap-break-word" /> };
  const pairedNameComponents = { name: <span className="font-semibold text-gray-900 wrap-break-word" /> };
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

  const isExpiringSoon = remainingMs <= EXPIRING_SOON_MS;
  const progress = pairing.status === 'ready' && pairing.ttlMs > 0 ? remainingMs / pairing.ttlMs : 0;

  // No close on backdrop click
  return (
    <Modal onClose={onClose} closeOnBackdrop={false} labelledBy="pairing-title" maxWidth="max-w-[440px]" contentClassName="">
      {pairing.status === 'paired' ? (
        <div className="relative px-7 pt-7 pb-7 sm:px-8 sm:pt-8 text-center">
          {/* Soft green glow behind the title */}
          <div
            aria-hidden
            className="pointer-events-none absolute inset-0 bg-[radial-gradient(ellipse_at_top,rgba(16,185,129,0.18),transparent_65%)]"
          />
          <h2 id="pairing-title" className="relative text-[22px] font-bold tracking-tight text-gray-900">
            {t('pairing.paired.title')}
          </h2>
          <p role="status" className="relative mx-auto mt-2 max-w-[18rem] text-[13px] leading-relaxed text-gray-700">
            <Trans t={t} i18nKey="pairing.paired.text" values={{ name: seniorName }} components={pairedNameComponents} />
          </p>
          <div className="relative mt-7 flex justify-center">
            <PrimaryButton onClick={onClose} className="h-11 px-6 !bg-emerald-600 hover:!bg-emerald-700">
              {t('pairing.done')}
            </PrimaryButton>
          </div>
        </div>
      ) : pairing.status === 'expired' || pairing.status === 'error' ? (
        <>
          <div className="px-7 pt-7 sm:px-8 sm:pt-8 text-center">
            <div className="mx-auto mt-2 flex h-14 w-14 items-center justify-center rounded-full bg-[#F2F0F8] text-[#6B4D8C]">
              <TimerOff size={26} strokeWidth={1.75} />
            </div>
            <h2 id="pairing-title" className={`mt-4 ${modalTitleClass}`}>
              {pairing.status === 'expired' ? t('pairing.expired.title') : t('pairing.error.title')}
            </h2>
            <p role="alert" className={bodyTextClass}>
              {pairing.status === 'expired' ? t('pairing.expired.text') : t('pairing.error.text')}
            </p>
          </div>
          <ModalFooter>
            <ModalTextButton onClick={onClose}>{t('common:close')}</ModalTextButton>
            <PrimaryButton onClick={requestNewCode} className="h-11 px-6">
              {t('pairing.newCode')}
            </PrimaryButton>
          </ModalFooter>
        </>
      ) : (
        <div className="px-7 pt-7 pb-7 sm:px-8 sm:pt-8 text-center">
          <h2 id="pairing-title" className={modalTitleClass}>
            {t('pairing.title')}
          </h2>
          <p className={bodyTextClass}>
            <Trans t={t} i18nKey="pairing.scan" values={{ name: seniorName }} components={nameComponents} />
          </p>
          {photoWarning && (
            <div
              role="alert"
              className="mx-auto mt-4 flex max-w-sm items-start gap-2 rounded-xl bg-amber-50 px-3 py-2.5 text-left text-[13px] leading-relaxed text-amber-900"
            >
              <ImageOff size={16} className="mt-0.5 flex-shrink-0" />
              <span>{t('pairing.photoNotSaved', { reason: photoWarning })}</span>
            </div>
          )}

          <div className="mx-auto mt-6 w-fit rounded-2xl border border-[#E3DEF0] bg-white p-4 shadow-[0_12px_32px_rgba(58,26,92,0.08)]">
            {pairing.status === 'ready' ? (
              <div className="relative">
                <QRCodeSVG
                  value={pairing.code}
                  size={192}
                  level="H"
                  fgColor="#3A1A5C"
                  bgColor="#FFFFFF"
                  imageSettings={{ src: BLANK_IMAGE, height: 52, width: 52, excavate: true }}
                />
                <div className="absolute left-1/2 top-1/2 flex h-12 w-12 -translate-x-1/2 -translate-y-1/2 items-center justify-center rounded-xl bg-white shadow-[0_0_0_1px_#E3DEF0]">
                  <img src={logoDark} alt="" className="h-8 w-8 translate-y-px" />
                </div>
              </div>
            ) : (
              <div className="flex h-48 w-48 items-center justify-center text-[#8873AD]" aria-label={t('pairing.generating')}>
                <LoaderCircle size={28} className="animate-spin" />
              </div>
            )}
          </div>

          <p className="mt-5 text-[13px] text-slate-500">{t('pairing.manualCode')}</p>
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
                t('pairing.checking')
              ) : pairing.status === 'ready' ? (
                <>
                  <Trans
                    t={t}
                    i18nKey="pairing.expiresIn"
                    values={{ time: formatRemaining(remainingMs) }}
                    components={{ time: <span className="font-semibold" /> }}
                  />
                </>
              ) : (
                t('pairing.generatingEllipsis')
              )}
            </p>
          </div>
        </div>
      )}
    </Modal>
  );
};
