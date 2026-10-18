import { useEffect, useState } from 'react';
import { createPortal } from 'react-dom';
import { QRCodeSVG } from 'qrcode.react';
import { X } from 'lucide-react';
import logoLight from '../assets/logo_light.svg';
import { getSeniorFullName, MOCK_PAIRING_CODE, PAIRING_CODE_TTL_MS, type Senior } from '../features/seniors/seniors-data';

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

const formatRemaining = (ms: number) => {
  const totalSeconds = Math.ceil(ms / 1000);
  return `${Math.floor(totalSeconds / 60)}:${String(totalSeconds % 60).padStart(2, '0')}`;
};

export const PairingQrModal = ({
  senior,
  onClose,
}: {
  senior: Senior;
  onClose: () => void;
}) => {
  const [remainingMs, setRemainingMs] = useState(PAIRING_CODE_TTL_MS);

  // The code is no longer valid after the TTL, so the window closes itself
  useEffect(() => {
    const expiresAt = Date.now() + PAIRING_CODE_TTL_MS;
    const timer = setInterval(() => {
      const left = Math.max(0, expiresAt - Date.now());
      setRemainingMs(left);
      if (left === 0) onClose();
    }, 250);
    return () => clearInterval(timer);
  }, [onClose]);

  useEffect(() => {
    const handleEscape = (event: KeyboardEvent) => {
      if (event.key === 'Escape') onClose();
    };
    document.addEventListener('keydown', handleEscape);
    return () => document.removeEventListener('keydown', handleEscape);
  }, [onClose]);

  const isExpiringSoon = remainingMs <= EXPIRING_SOON_MS;
  const progress = remainingMs / PAIRING_CODE_TTL_MS;

  // MOCK
  const qrValue = `https://www.youtube.com/watch?v=dQw4w9WgXcQ`;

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

        <div className="px-7 pt-7 pb-7 sm:px-8 sm:pt-8 text-center">
          <h2 id="pairing-title" className="text-[22px] font-bold tracking-tight text-[#2A1045]">
            Połącz telefon seniora
          </h2>
          <p className="mx-auto mt-2 max-w-[18rem] text-[13px] leading-relaxed text-slate-500">
            Zeskanuj kod w aplikacji Grandly na telefonie, z którego korzysta{' '}
            <span className="font-medium text-[#2A1045] wrap-break-word">{getSeniorFullName(senior)}</span>.
          </p>

          <div className="mx-auto mt-6 w-fit rounded-2xl border border-[#E3DEF0] bg-white p-4 shadow-[0_12px_32px_rgba(58,26,92,0.08)]">
            <div className="relative">
              {/* Level H tolerates ~30% damage, which covers the area cut out of the middle.
                  The cut-out uses a blank image; the logo sits in its own badge on top, because
                  the heart tapers down and left the bottom of a bare cut-out looking empty */}
              <QRCodeSVG
                value={qrValue}
                size={192}
                level="H"
                fgColor="#3A1A5C"
                bgColor="#FFFFFF"
                imageSettings={{ src: BLANK_IMAGE, height: 52, width: 52, excavate: true }}
              />
              <div className="absolute left-1/2 top-1/2 flex h-12 w-12 -translate-x-1/2 -translate-y-1/2 items-center justify-center rounded-xl bg-white shadow-[0_0_0_1px_#E3DEF0]">
                {/* Nudged down: the heart's visual centre sits above its geometric one */}
                <img src={logoLight} alt="" className="h-8 w-8 translate-y-px" />
              </div>
            </div>
          </div>

          <p className="mt-5 text-[13px] text-slate-500">Lub wpisz kod ręcznie</p>
          <p className="mt-1 font-mono text-2xl font-semibold tracking-[0.3em] text-[#2A1045]">{MOCK_PAIRING_CODE}</p>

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
              Kod wygaśnie za <span className="font-semibold">{formatRemaining(remainingMs)}</span>
            </p>
          </div>
        </div>
      </div>
    </div>,
    document.body,
  );
};
