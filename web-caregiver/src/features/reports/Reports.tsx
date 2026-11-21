import { LineChart, Line, BarChart, Bar, Cell, XAxis, YAxis, CartesianGrid, Tooltip, ReferenceLine, ResponsiveContainer } from 'recharts';
import { MessageSquareText, Brain, Cpu, AlertTriangle, AlertCircle } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { Card, Dropdown, Dot, PageContainer } from '../../components/ui';
import { type Tone, toneHex } from '../../components/tone';
import { MetricCard, InlineAlert, GaugeChart, } from './reports-ui';
import { useSeniors } from '../seniors/seniors-context';
import { getSeniorFullName } from '../seniors/seniors-data';
import { mlReportsSummary, nlpAlertMessage, telemetryAlertMessage, nlpTrendData, nlpAxisTickDates, nlpThreshold, reactionTimeThreshold,
  reactionTimeData, typingSpeedThreshold, typingSpeedData, stabilityDetails, formatShortDate, type SummaryStatus} from './ml-reports-data';


// ============================================================
// API DATA -> UI
// ============================================================

const statusToneMap: Record<SummaryStatus, Tone> = {
  OK: 'green',
  MONITOR: 'amber',
  WARNING: 'red',
};

// Status labels in reports:status.<value>, trend texts in reports:anomalyTrend.<value>
const anomalyTrendMap: Record<'UP' | 'DOWN' | 'FLAT', { arrow: string; tone: Tone }> = {
  UP: { arrow: '↑', tone: 'red' },
  DOWN: { arrow: '↓', tone: 'green' },
  FLAT: { arrow: '→', tone: 'gray' },
};

// X axis
const nlpTickFormatter = (date: string) => (nlpAxisTickDates.includes(date) ? formatShortDate(date) : '');

export const Reports = () => {
  const { t } = useTranslation('reports');
  const { nlpScore, behavioralDeviation, modelConfidence, weeklyAnomalies } = mlReportsSummary;
  const anomTrend = anomalyTrendMap[weeklyAnomalies.trend];
  const { selectedSenior } = useSeniors();

  return (
    <PageContainer>
      {/* HEADING */}
      <div className="flex flex-col lg:flex-row lg:items-center lg:justify-between gap-4">
        <div>
          <div className="flex items-center gap-3">
            <h1 className="text-2xl font-bold text-gray-800">{t('title')}</h1>
          </div>
          {selectedSenior && (
            <p className="text-[#6B4D8C] font-medium mt-1">{getSeniorFullName(selectedSenior)}</p>
          )}
          <p className="text-gray-500 mt-1">
            {t('subtitle')}
          </p>
        </div>

        <div className="flex items-center gap-3">
          <Dropdown
            value="6m"
            onChange={() => {}}
            options={[{ value: '6m', label: t('period.last6Months') }]}
          />
        </div>
      </div>

      {/* SUMMARY */}
      <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
        <MetricCard
          icon={<MessageSquareText size={18} />}
          value={`${nlpScore.value} / ${nlpScore.max}`}
          label={t('metrics.voiceScore')}
          statusLabel={t(`status.${nlpScore.status}`)}
          statusTone={statusToneMap[nlpScore.status]}
          trendText={`${nlpScore.trend > 0 ? '↑ +' : '↓ '}${t('metrics.pointsPer30Days', { value: nlpScore.trend })}`}
          trendTone={nlpScore.trend < 0 ? 'red' : 'green'}
        />
        <MetricCard
          icon={<Brain size={18} />}
          value={behavioralDeviation.value}
          unit={behavioralDeviation.unit}
          label={t('metrics.behavioralDeviation')}
          statusLabel={t(`status.${behavioralDeviation.status}`)}
          statusTone={statusToneMap[behavioralDeviation.status]}
          trendText={`${behavioralDeviation.trend > 0 ? '↑ +' : '↓ '}${t('metrics.percentPer30Days', { value: behavioralDeviation.trend })}`}
          trendTone={behavioralDeviation.trend > 0 ? 'amber' : 'green'}
        />
        <MetricCard
          icon={<Cpu size={18} />}
          value={modelConfidence.value}
          unit={modelConfidence.unit}
          label={t('metrics.modelConfidence')}
          statusLabel={t('metrics.systemOk')}
          statusTone="green"
          trendText={t('metrics.modelVersion', { version: modelConfidence.version })}
          trendTone="gray"
        />
        <MetricCard
          icon={<AlertTriangle size={18} />}
          value={`${weeklyAnomalies.value} / ${weeklyAnomalies.total}`}
          label={t('metrics.weeklyAnomalies')}
          statusLabel={t(weeklyAnomalies.value > 5 ? 'status.WARNING' : 'status.OK')}
          statusTone={weeklyAnomalies.value > 5 ? 'amber' : 'green'}
          trendText={`${anomTrend.arrow} ${t(`anomalyTrend.${weeklyAnomalies.trend}`)}`}
          trendTone={anomTrend.tone}
        />
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
        {/* LEFT COLUMN */}
        <div className="lg:col-span-2 flex flex-col gap-6">
          {/* VOICE ANALYSIS  */}
          <Card>
            <div className="flex items-start justify-between mb-1">
              <div className="flex items-center gap-2">
                <h2 className="font-bold text-gray-800">{t('voice.title')}</h2>
              </div>
              <div className="hidden sm:flex items-center gap-4 text-xs text-gray-500">
                <span className="flex items-center gap-1.5">
                  <Dot tone="purple" className="w-2 h-2" /> {t('voice.nounPronounRatio')}
                </span>
                <span className="flex items-center gap-1.5">
                  <Dot tone="blue" className="w-2 h-2" /> {t('voice.vocabularyRichness')}
                </span>
                <span className="flex items-center gap-1.5">
                  <Dot tone="amber" className="w-2 h-2" /> {t('voice.pauseFrequency')}
                </span>
              </div>
            </div>
            <p className="text-xs text-gray-400 mb-4">
              {t('voice.description')}
            </p>

            <div className="h-64">
              <ResponsiveContainer width="100%" height="100%">
                <LineChart data={nlpTrendData} margin={{ top: 8, right: 8, left: -16, bottom: 0 }}>
                  <CartesianGrid vertical={false} stroke="#F1F5F9" />
                  <XAxis
                    dataKey="date"
                    tickFormatter={nlpTickFormatter}
                    interval={0}
                    tick={{ fontSize: 11, fill: '#9CA3AF' }}
                    axisLine={{ stroke: '#E5E7EB' }}
                    tickLine={false}
                  />
                  <YAxis
                    domain={[0, 100]}
                    tick={{ fontSize: 11, fill: '#9CA3AF' }}
                    axisLine={false}
                    tickLine={false}
                  />
                  <Tooltip
                    labelFormatter={(d) => formatShortDate(d as string)}
                    contentStyle={{ borderRadius: 12, border: '1px solid #E5E7EB', fontSize: 12 }}
                  />
                  <ReferenceLine
                    y={nlpThreshold}
                    stroke={toneHex.red}
                    strokeDasharray="4 4"
                    label={{ value: t('threshold'), position: 'insideTopRight', fontSize: 10, fill: toneHex.red }}
                  />
                  <Line type="monotone" dataKey="nounPronounRatio" stroke={toneHex.purple} strokeWidth={2} dot={{ r: 3 }} />
                  <Line type="monotone" dataKey="vocabularyRichness" stroke={toneHex.blue} strokeWidth={2} dot={{ r: 3 }} />
                  <Line
                    type="monotone"
                    dataKey="pauseFrequency"
                    stroke={toneHex.amber}
                    strokeWidth={2}
                    strokeDasharray="5 3"
                    dot={{ r: 3 }}
                  />
                </LineChart>
              </ResponsiveContainer>
            </div>

            <div className="mt-4">
              <InlineAlert tone="red" icon={<AlertCircle size={18} />} title={t('voice.alertTitle')}>
                {nlpAlertMessage.replace('Analiza ML: ', '')}
              </InlineAlert>
            </div>
          </Card>

          {/* TELEMETRY */}
          <Card>
            <div className="flex items-start justify-between mb-1">
              <div className="flex items-center gap-2">
                <h2 className="font-bold text-gray-800">{t('telemetry.title')}</h2>
              </div>
              <div className="hidden sm:flex items-center gap-4 text-xs text-gray-500">
                <span className="flex items-center gap-1.5">
                  <Dot tone="purple" className="w-2 h-2" /> {t('telemetry.normal')}
                </span>
                <span className="flex items-center gap-1.5">
                  <Dot tone="amber" className="w-2 h-2" /> {t('telemetry.anomaly')}
                </span>
              </div>
            </div>
            <p className="text-xs text-gray-400 mb-4">{t('telemetry.description')}</p>

            <p className="text-xs font-semibold text-gray-500 mb-2">
              {t('telemetry.reactionTime')}{' '}
              <span className="text-rose-500 font-normal">↑ {t('telemetry.reactionThreshold', { value: reactionTimeThreshold })}</span>
            </p>
            <div className="h-36 mb-6">
              <ResponsiveContainer width="100%" height="100%">
                <BarChart data={reactionTimeData} margin={{ top: 4, right: 8, left: -16, bottom: 0 }}>
                  <CartesianGrid vertical={false} stroke="#F1F5F9" />
                  <XAxis
                    dataKey="date"
                    tickFormatter={(d) => formatShortDate(d)}
                    tick={{ fontSize: 10, fill: '#9CA3AF' }}
                    axisLine={{ stroke: '#E5E7EB' }}
                    tickLine={false}
                  />
                  <YAxis domain={[380, 540]} tick={{ fontSize: 10, fill: '#9CA3AF' }} axisLine={false} tickLine={false} />
                  <Tooltip contentStyle={{ borderRadius: 12, border: '1px solid #E5E7EB', fontSize: 12 }} />
                  <ReferenceLine y={reactionTimeThreshold} stroke={toneHex.red} strokeDasharray="4 4" />
                  <Bar dataKey="value" radius={[4, 4, 0, 0]}>
                    {reactionTimeData.map((d, i) => (
                      <Cell key={i} fill={d.isAnomaly ? toneHex.amber : toneHex.purple} />
                    ))}
                  </Bar>
                </BarChart>
              </ResponsiveContainer>
            </div>

            <p className="text-xs font-semibold text-gray-500 mb-2">
              {t('telemetry.typingSpeed')}{' '}
              <span className="text-rose-500 font-normal">↓ {t('telemetry.typingThreshold', { value: typingSpeedThreshold })}</span>
            </p>
            <div className="h-36">
              <ResponsiveContainer width="100%" height="100%">
                <LineChart data={typingSpeedData} margin={{ top: 4, right: 8, left: -16, bottom: 0 }}>
                  <CartesianGrid vertical={false} stroke="#F1F5F9" />
                  <XAxis
                    dataKey="date"
                    tickFormatter={(d) => formatShortDate(d)}
                    tick={{ fontSize: 10, fill: '#9CA3AF' }}
                    axisLine={{ stroke: '#E5E7EB' }}
                    tickLine={false}
                  />
                  <YAxis domain={[140, 200]} tick={{ fontSize: 10, fill: '#9CA3AF' }} axisLine={false} tickLine={false} />
                  <Tooltip contentStyle={{ borderRadius: 12, border: '1px solid #E5E7EB', fontSize: 12 }} />
                  <ReferenceLine y={typingSpeedThreshold} stroke={toneHex.red} strokeDasharray="4 4" />
                  <Line
                    type="monotone"
                    dataKey="value"
                    stroke={toneHex.blue}
                    strokeWidth={2}
                    dot={(props: any) => (
                      <circle
                        key={props.payload.date}
                        cx={props.cx}
                        cy={props.cy}
                        r={3.5}
                        fill={props.payload.isAnomaly ? toneHex.amber : toneHex.blue}
                      />
                    )}
                  />
                </LineChart>
              </ResponsiveContainer>
            </div>
{/* TODO: parametryzowanie alertu  */}
            <div className="mt-4">
              <InlineAlert tone="amber" icon={<AlertTriangle size={18} />} title={t('telemetry.alertTitle')}>
                {telemetryAlertMessage.replace('Anomalie wykryte: ', '')}
              </InlineAlert>
            </div>
          </Card>
        </div>

        {/* RIGHT COLUMN */}
        <div className="lg:col-span-1">
          <Card>
            <div className="flex items-center gap-2 mb-1">
              <h2 className="font-bold text-gray-800">{t('stability.title')}</h2>
            </div>

            <GaugeChart
              value={stabilityDetails.score}
              centerLabel={t('metrics.behavioralDeviation')}
              thresholdValue={stabilityDetails.consultationThreshold}
              zones={[
                { max: 25, tone: 'green', label: t('stability.zones.normal') },
                { max: 50, tone: 'amber', label: t('stability.zones.monitor') },
                { max: 100, tone: 'red', label: t('stability.zones.consultation') },
              ]}
            />

            <div className="flex flex-col gap-3 mt-5">
              <div className="flex items-center justify-between text-sm">
                <span className="text-gray-500">{t('stability.mlDeviation')}</span>
                <span className="font-semibold text-amber-600">{stabilityDetails.score.toFixed(1)}%</span>
              </div>
              <div className="flex items-center justify-between text-sm">
                <span className="text-gray-500">{t('stability.trend30d')}</span>
                <span className="font-semibold text-amber-600">↑ +{stabilityDetails.trend30d}%</span>
              </div>
              <div className="flex items-center justify-between text-sm">
                <span className="text-gray-500">{t('stability.lastAnalysis')}</span>
                <span className="font-semibold text-gray-700">
                  {formatShortDate(stabilityDetails.lastAnalysis)},{' '}
                  {stabilityDetails.lastAnalysis.slice(11, 16)}
                </span>
              </div>
              {/* TODO: parametryzowanie alertu  */}
              <div className="mt-5">
                <InlineAlert tone="amber" icon={<AlertTriangle size={18} />} title={t('stability.alertTitle')}>
                  {t('stability.alertText', { score: stabilityDetails.score, threshold: stabilityDetails.consultationThreshold })}
                </InlineAlert>
              </div>
            </div>
          </Card>
        </div>
      </div>
    </PageContainer>
  );
};
