import { useState } from 'react';
import { LineChart, Line, XAxis, YAxis, CartesianGrid, Tooltip, ResponsiveContainer } from 'recharts';
import { Mic } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { Card, Dot, EmptyState, Dropdown, PageContainer, PageHeader, SectionHeader } from '../../components/ui';
import { toneHex } from '../../components/tone';
import { MetricCard, InlineAlert, SummaryRow, TrendValue } from './reports-ui';
import { useSeniors } from '../seniors/seniors-context';
import { getSeniorFullName } from '../seniors/seniors-data';
import { type ReportPeriod, DEFAULT_REPORT_PERIOD, REPORT_PERIODS, RISK_THRESHOLD, VOICE_TASKS, voiceSessions, filterByPeriod,
  summarizeSessions, signed, formatShortDate } from './ml-reports-data';

export const Reports = () => {
  const { t } = useTranslation('reports');
  const { selectedSenior } = useSeniors();
  const [period, setPeriod] = useState<ReportPeriod>(DEFAULT_REPORT_PERIOD);

  const sessions = filterByPeriod(voiceSessions, period);
  const { points, last, latestScore, scoreChange, wordChange } = summarizeSessions(sessions);
  const periodOptions = REPORT_PERIODS.map((value) => ({ value, label: t(`period.${value}`) }));

  const overThreshold = latestScore >= RISK_THRESHOLD;

  return (
    <PageContainer>
      <PageHeader title={t('title')} subtitle={selectedSenior ? getSeniorFullName(selectedSenior) : t('subtitle')}>
        <Dropdown value={period} onChange={setPeriod} options={periodOptions} />
      </PageHeader>

      {!last ? (
        <Card>
          <EmptyState icon={<Mic size={28} />} text={t('empty')} />
        </Card>
      ) : (
        <>
          {/* WORDS PER TASK */}
          <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
            {VOICE_TASKS.map((task) => {
              const change = wordChange(task);
              return (
                <MetricCard
                  key={task}
                  value={last.words[task]}
                  unit={t('words', { count: last.words[task] })}
                  label={t(`tasks.${task}`)}
                  trendText={t('changeInPeriod', { value: signed(change) })}
                  trendTone={change < 0 ? 'red' : 'purple'}
                />
              );
            })}
          </div>

          <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
            {/* SCORE */}
            <Card className="lg:col-span-2">
              <SectionHeader
                title={t('score.title')}
                subtitle={t('score.description')}
                badge={
                  <div className="hidden sm:flex items-center gap-4 text-xs text-gray-500">
                    <span className="flex items-center gap-1.5">
                      <Dot tone="purple" className="w-2 h-2" /> {t('score.legend')}
                    </span>
                    <span className="flex items-center gap-1.5">
                      <span className="w-3 border-t-2 border-dashed border-[#8873AD]" /> {t('score.trend')}
                    </span>
                  </div>
                }
              />

              <div className="h-72">
                <ResponsiveContainer width="100%" height="100%">
                  <LineChart data={points} margin={{ top: 8, right: 8, left: -16, bottom: 0 }}>
                    <CartesianGrid vertical={false} stroke="#F1F5F9" />
                    <XAxis
                      dataKey="date"
                      tickFormatter={formatShortDate}
                      tick={{ fontSize: 11, fill: '#9CA3AF' }}
                      axisLine={{ stroke: '#E5E7EB' }}
                      tickLine={false}
                    />
                    <YAxis domain={[0, 100]} unit="%" tick={{ fontSize: 11, fill: '#9CA3AF' }} axisLine={false} tickLine={false} />
                    <Tooltip
                      labelFormatter={(d) => formatShortDate(d as string)}
                      formatter={(value, name) => [`${value}%`, name === 'score' ? t('score.legend') : t('score.trend')]}
                      contentStyle={{ borderRadius: 12, border: '1px solid #E5E7EB', fontSize: 12 }}
                    />
                    <Line type="monotone" dataKey="score" stroke={toneHex.purple} strokeWidth={2.5} dot={{ r: 3 }} />
                    <Line
                      type="linear"
                      dataKey="trend"
                      stroke={toneHex.lightPurple}
                      strokeWidth={2}
                      strokeDasharray="6 4"
                      dot={false}
                      activeDot={false}
                    />
                  </LineChart>
                </ResponsiveContainer>
              </div>
            </Card>

            {/* SUMMARY */}
            <Card className="flex flex-col">
              <SectionHeader title={t('summary.title')} />
              <div className="flex-1 flex flex-col justify-evenly gap-3 divide-y divide-gray-100 [&>*]:pt-3 [&>*:first-child]:pt-0">
                <SummaryRow label={t('summary.sessions')}>{sessions.length}</SummaryRow>
                <SummaryRow label={t('summary.last')}>{formatShortDate(last.date)}</SummaryRow>
                <SummaryRow label={t('summary.score')}>{latestScore}%</SummaryRow>
                <SummaryRow label={t('summary.trend')}>
                  <TrendValue change={scoreChange} tone={scoreChange > 0 ? 'red' : 'green'}>
                    {t('summary.points', { value: signed(scoreChange) })}
                  </TrendValue>
                </SummaryRow>
              </div>
              <div className="pt-5">
                <InlineAlert tone={overThreshold ? 'red' : 'purple'}>
                  {t(overThreshold ? 'summary.overThreshold' : scoreChange > 0 ? 'summary.rising' : 'summary.stable')}
                </InlineAlert>
              </div>
            </Card>
          </div>
        </>
      )}
    </PageContainer>
  );
};
