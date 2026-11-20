import { useEffect } from 'react';
import { Trans, useTranslation } from 'react-i18next';
import { Modal } from '../../components/ui';
import { getSeniorFullName, type Senior } from './seniors-data';

const AUTO_CLOSE_MS = 2_500;

export const SeniorSelectedModal = ({ senior, onClose }: { senior: Senior; onClose: () => void }) => {
  const { t } = useTranslation('seniors');
  useEffect(() => {
    const timer = setTimeout(onClose, AUTO_CLOSE_MS);
    return () => clearTimeout(timer);
  }, [onClose]);

  return (
    <Modal onClose={onClose} maxWidth="max-w-sm" contentClassName="px-14 py-6 text-center" labelledBy="senior-selected-title">
      <h2 id="senior-selected-title" className="text-lg font-bold tracking-tight text-[#2A1045]">
        {t('selected.title')}
      </h2>
      <p role="status" className="mt-2 text-sm text-gray-600">
        <Trans
          t={t}
          i18nKey="selected.text"
          values={{ name: getSeniorFullName(senior) }}
          components={{ name: <span className="font-semibold text-[#2A1045] wrap-break-word" /> }}
        />
      </p>
    </Modal>
  );
};
