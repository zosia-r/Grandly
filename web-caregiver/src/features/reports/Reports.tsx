import { useState } from 'react';
import { ComposedChart, Area, Line, XAxis, YAxis, CartesianGrid, Tooltip, ResponsiveContainer } from 'recharts';
import { Mic, ShieldOff } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { Card, Dot, EmptyState, Dropdown, ErrorBanner, LoadingState, PageContainer, PageHeader, SectionHeader } from '../../components/ui';
import { toneHex } from '../../components/tone';
import { MetricCard, InlineAlert, NormText, SummaryRow } from './reports-ui';
import { useNormStatus } from './useNormStatus';
import { useSeniors } from '../seniors/seniors-context';
import { getSeniorFullName } from '../seniors/seniors-data';
import { type ReportPeriod, DEFAULT_REPORT_PERIOD, REPORT_PERIODS, OVERALL_KEY, VOICE_TASKS, TASK_METRIC, SPEECH_SHARE_KEY,
  summarizeReport, consentProblem, formatShortDate } from './ml-reports-data';
import { useVoiceReport } from './useVoiceReport';

export const Reports = () => {
  const { t } = useTranslation('reports');
  const { selectedSenior } = useSeniors();
  const [period, setPeriod] = useState<ReportPeriod>(DEFAULT_REPORT_PERIOD);
  const { report, loading, error, reload } = useVoiceReport(period);
  const normStatus = useNormStatus();

  const { sessions, points, last, latestScore, usualScore, latestMetric, summaryOf } = summarizeReport(report);
  const periodOptions = REPORT_PERIODS.map((value) => ({ value, label: t(`period.${value}`) }));
  const consent = consentProblem(report);

  // Compared with the senior's personal norm, not with a threshold
  const overall = summaryOf(OVERALL_KEY);
  const lower = overall?.state === 'LOWER';
  const speechShare = latestMetric(SPEECH_SHARE_KEY);
  const speechShareStatus = normStatus(summaryOf(SPEECH_SHARE_KEY), speechShare);

  return (
    <PageContainer>
      <PageHeader title={t('title')} subtitle={selectedSenior ? getSeniorFullName(selectedSenior) : t('subtitle')}>
        <Dropdown value={period} onChange={setPeriod} options={periodOptions} />
      </PageHeader>

      {error && <ErrorBanner message={error} onRetry={reload} />}

      {loading ? (
        <Card>
          <LoadingState text={t('loading')} />
        </Card>
      ) : !last ? (
        <Card>
          {consent ? (
            <EmptyState icon={<ShieldOff size={28} />} text={t(`consent.${consent}`)} />
          ) : (
            <EmptyState icon={<Mic size={28} />} text={t('empty')} />
          )}
        </Card>
      ) : (
        <>
          {consent && (
            <InlineAlert tone="red" icon={<ShieldOff size={18} />}>
              {t(`consent.${consent}`)} {t('consent.noNew')}
            </InlineAlert>
          )}

          {/* INDICATORS PER TASK */}
          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
            {VOICE_TASKS.map((task) => {
              const latest = latestMetric(TASK_METRIC[task]);
              const status = normStatus(summaryOf(TASK_METRIC[task]), latest);
              return (
                <MetricCard
                  key={task}
                  value={latest?.value ?? '–'}
                  unit={latest ? (task === 'CTD' ? t('ofUnits', { max: latest.max }) : t('words', { count: latest.value })) : undefined}
                  label={t(`tasks.${task}`)}
                  description={task === 'CTD' ? t('hints.CTD') : undefined}
                  footer={<NormText status={status} />}
                />
              );
            })}
            <MetricCard
              value={speechShare?.value ?? '–'}
              unit={speechShare ? t('speechShareUnit') : undefined}
              label={t('speechShare')}
              description={t('hints.speechShare')}
              footer={<NormText status={speechShareStatus} />}
            />
          </div>

          <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
            {/* SCORE */}
            <Card className="lg:col-span-2">
              <SectionHeader
                title={t('score.title')}
                subtitle={t('score.description')}
                subtitleBelow
                badge={
                  <div className="hidden sm:flex items-center gap-4 text-xs text-gray-500">
                    <span className="flex items-center gap-1.5">
                      <Dot tone="purple" className="w-2 h-2" /> {t('score.legend')}
                    </span>
                    <span className="flex items-center gap-1.5">
                      <span className="w-3 border-t border-gray-400" /> {t('score.usual')}
                    </span>
                    <span className="flex items-center gap-1.5">
                      <span className="w-3 h-2 rounded-sm bg-[#8873AD]/15" /> {t('score.band')}
                    </span>
                  </div>
                }
              />

              <div className="h-72">
                <ResponsiveContainer width="100%" height="100%">
                  <ComposedChart data={points} margin={{ top: 8, right: 8, left: -16, bottom: 0 }}>
                    <CartesianGrid vertical={false} stroke="#F1F5F9" />
                    <XAxis
                      dataKey="date"
                      tickFormatter={formatShortDate}
                      tick={{ fontSize: 11, fill: '#9CA3AF' }}
                      axisLine={{ stroke: '#E5E7EB' }}
                      tickLine={false}
                    />
                    <YAxis domain={[0, 100]} tick={{ fontSize: 11, fill: '#9CA3AF' }} axisLine={false} tickLine={false} />
                    <Tooltip
                      labelFormatter={(d) => formatShortDate(d as string)}
                      itemSorter={(item) => (item.dataKey === 'score' ? 0 : 1)}
                      formatter={(value, name) =>
                        name === 'band'
                          ? [Array.isArray(value) ? `${value[0]}–${value[1]}` : value, t('score.band')]
                          : [value, t('score.legend')]
                      }
                      contentStyle={{ borderRadius: 12, border: '1px solid #E5E7EB', fontSize: 12 }}
                    />
                    <Area
                      type="monotone"
                      dataKey="band"
                      stroke="none"
                      fill={toneHex.purple}
                      fillOpacity={0.08}
                      activeDot={false}
                      isAnimationActive={false}
                    />
                    <Line
                      type="monotone"
                      dataKey="usual"
                      tooltipType="none"
                      stroke={toneHex.gray}
                      strokeWidth={1}
                      dot={false}
                      activeDot={false}
                    />
                    <Line type="monotone" dataKey="score" stroke={toneHex.purple} strokeWidth={2.5} dot={{ r: 3 }} />
                  </ComposedChart>
                </ResponsiveContainer>
              </div>

            </Card>

            {/* SUMMARY */}
            <Card className="flex flex-col">
              <SectionHeader title={t('summary.title')} />
              <div className="flex-1 flex flex-col justify-evenly gap-3 divide-y divide-gray-100 [&>*]:pt-3 [&>*:first-child]:pt-0">
                <SummaryRow label={t('summary.sessions')}>{sessions.length}</SummaryRow>
                <SummaryRow label={t('summary.last')}>{formatShortDate(last.completed_at)}</SummaryRow>
                <SummaryRow label={t('summary.score')} tone={lower ? 'red' : undefined}>
                  {latestScore ?? '–'}
                </SummaryRow>
                <SummaryRow label={t('summary.usual')}>{usualScore ?? t('summary.usualUnknown')}</SummaryRow>
              </div>
              <div className="pt-5">
                <InlineAlert tone={lower ? 'red' : 'purple'}>
                  {overall?.state === 'LOWER'
                    ? t('summary.lower')
                    : overall?.state === 'USUAL'
                      ? t('summary.stable')
                      : overall && overall.sessions_to_calibrate > 0
                        ? t('summary.calibrating', { count: overall.sessions_to_calibrate })
                        : t('summary.calibratingNoCount')}
                </InlineAlert>
              </div>
            </Card>
          </div>
        </>
      )}
    </PageContainer>
  );
};
