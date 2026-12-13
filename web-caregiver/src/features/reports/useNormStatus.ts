import { useTranslation } from 'react-i18next';
import type { VoiceMetricSummary } from '../../api/voice';
import type { Tone } from '../../components/tone';

export interface NormStatus {
  label: string;
  tone: Tone;
}

type Latest = { value: number; high: number | null } | null;

export const useNormStatus = () => {
  const { t } = useTranslation('reports');
  return (summary: VoiceMetricSummary | undefined, latest: Latest): NormStatus => {
    const state = summary?.state ?? 'CALIBRATING';
    if (state === 'CALIBRATING') {
      const count = summary?.sessions_to_calibrate ?? 0;
      return { label: count > 0 ? t('norm.calibrating', { count }) : t('norm.calibratingNoCount'), tone: 'gray' };
    }
    if (state === 'LOWER') return { label: t('norm.lower'), tone: 'red' };
    if (latest && latest.high !== null && latest.value > latest.high) return { label: t('norm.higher'), tone: 'green' };
    return { label: t('norm.usual'), tone: 'purple' };
  };
};
