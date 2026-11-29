import { CalendarOff } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { Modal, PrimaryButton, SecondaryButton } from '../../components/ui';

// Asked before saving a running series with repetition switched off: it ends the series
export const EndSeriesDialog = ({
  title,
  lastDay,
  onConfirm,
  onClose,
}: {
  title: string;
  // Formatted last day of the series
  lastDay: string;
  onConfirm: () => void;
  onClose: () => void;
}) => {
  const { t } = useTranslation(['calendar', 'common']);

  return (
    <Modal onClose={onClose} labelledBy="end-series-title" contentClassName="p-8">
      <div className="flex flex-col gap-5">
        <div className="text-center">
          <div className="mx-auto mb-3 flex h-12 w-12 items-center justify-center rounded-full bg-[#F2F0F8] text-[#6B4D8C]">
            <CalendarOff size={22} />
          </div>
          <h2 id="end-series-title" className="text-xl font-bold text-[#3A1A5C]">
            {t('endSeries.title')}
          </h2>
          {title && <p className="text-sm text-gray-500 mt-1 wrap-break-word">{t('common:quoted', { text: title })}</p>}
        </div>

        <div className="flex flex-col gap-2 text-sm leading-relaxed text-gray-600">
          <p>{t('endSeries.text', { date: lastDay })}</p>
          <p>{t('endSeries.resume')}</p>
        </div>

        <div className="flex justify-end gap-3 pt-5 border-t border-gray-100">
          <SecondaryButton onClick={onClose}>{t('common:cancel')}</SecondaryButton>
          <PrimaryButton onClick={onConfirm}>{t('endSeries.confirm')}</PrimaryButton>
        </div>
      </div>
    </Modal>
  );
};
