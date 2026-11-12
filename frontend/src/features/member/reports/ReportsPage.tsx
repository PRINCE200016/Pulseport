import { useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { App, Button, Switch } from 'antd';
import { DownloadOutlined, RightOutlined } from '@ant-design/icons';
import { Capacitor } from '@capacitor/core';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { apiClient } from '../../../api/axios';
import { http } from '../../../api/http';
import { toApiError } from '../../../api/errors';
import { EmptyState, PageHeader, PageSkeleton } from '../../../components/ui/Page';
import { QueryError } from '../../../components/ui/state';
import { opensOutsideApp, shareOrDownload } from '../../../components/receipt/ReceiptButton';
import { formatDay, formatMinutes, formatMonth, formatNumber } from '../../../utils/format';
import { Pulsy } from '../../memberApp/parts';
import { PART_ICON } from '../../workoutLog/api';
import { reportKeys, SEEN_KEY, useReport, useReportSettings, useReports, type ReportPeriod, type ReportSettings, type ReportSummary } from './api';
import { writeFlag } from '../storage';
import '../../workoutLog/i18n';
import './reports.css';

/** "Week of 3 Nov – 9 Nov" or "October 2026". */
export const usePeriodLabel = () => {
  const { t } = useTranslation();
  return (r: Pick<ReportSummary, 'period' | 'periodStart' | 'periodEnd'>) =>
    r.period === 'MONTH' ? t('member.reports.month', { month: formatMonth(r.periodStart) }) : t('member.reports.week', { from: formatDay(r.periodStart), to: formatDay(r.periodEnd) });
};

/** /app/me/reports (D97): weekly and monthly reports from Pulsy, and the email setting. */
export const ReportsPage = () => {
  const { t } = useTranslation();
  const [period, setPeriod] = useState<ReportPeriod | ''>('');
  const reports = useReports(period);
  const label = usePeriodLabel();

  return (
    <div className="pp-member-page">
      <PageHeader title={t('member.reports.title')} subtitle={t('member.reports.subtitle')} back="/app/me" />
      <div className="pp-qlog__chips" role="group" aria-label={t('member.reports.period')}>
        {(['', 'WEEK', 'MONTH'] as const).map((p) => (
          <button key={p || 'all'} type="button" className="pp-qlog__chip pp-qlog__chip--sm" aria-pressed={period === p} onClick={() => setPeriod(p)}>
            {t(`member.reports.periods.${p || 'ALL'}`)}
          </button>
        ))}
      </div>
      {reports.isLoading ? (
        <PageSkeleton variant="list" />
      ) : reports.error ? (
        <QueryError error={reports.error} onRetry={() => void reports.refetch()} />
      ) : !reports.data?.items?.length ? (
        <EmptyState title={t('member.reports.empty')} description={t('member.reports.emptyHint')} />
      ) : (
        <ul className="pp-reports">
          {reports.data.items.map((r) => (
            <li key={r.id}>
              <Link to={`/app/me/reports/${r.id}`} className="pp-report-row pp-pressable">
                <span className="pp-report-row__tag">{t(`member.reports.kind.${r.period}`)}</span>
                <span className="pp-report-row__text">
                  <b>{label(r)}</b>
                  <small>
                    {t('member.reports.rowFacts', { visits: r.visitDays ?? 0, workouts: r.workoutSessions ?? 0, count: r.workoutSessions ?? 0 })}
                    {r.xpEarned ? ` · +${formatNumber(r.xpEarned)} XP` : ''}
                  </small>
                </span>
                <RightOutlined aria-hidden="true" />
              </Link>
            </li>
          ))}
        </ul>
      )}
      <EmailSetting />
    </div>
  );
};

/** "Email me my weekly and monthly report" (on by default). */
const EmailSetting = () => {
  const { t } = useTranslation();
  const { message } = App.useApp();
  const client = useQueryClient();
  const settings = useReportSettings();
  const save = useMutation({
    mutationFn: (emailEnabled: boolean) => http.put<ReportSettings>('/me/reports/settings', { emailEnabled }),
    onSuccess: (s) => client.setQueryData(reportKeys.settings, s),
    onError: (error) => void message.error(toApiError(error).message ?? t('errors.generic'), 4),
  });
  if (settings.error) return null;
  return (
    <label className="pp-switch-row pp-report-email">
      <span className="pp-switch-row__text">
        <span>{t('member.reports.email')}</span>
        <span className="pp-field__hint">{t('member.reports.emailHint')}</span>
      </span>
      <Switch checked={settings.data?.emailEnabled !== false} loading={settings.isLoading || save.isPending} onChange={(v) => save.mutate(v)} />
    </label>
  );
};

/** /app/me/reports/:id (D97): the report as a message from Pulsy, with the numbers and three actions. */
export const ReportPage = () => {
  const { t } = useTranslation();
  const { id = '' } = useParams();
  const report = useReport(id);
  const label = usePeriodLabel();
  // Seen: the Today card for this report does not come back
  useEffect(() => {
    if (report.data?.id != null) writeFlag('local', SEEN_KEY, String(report.data.id));
  }, [report.data?.id]);
  if (report.isLoading) return <PageSkeleton variant="detail" />;
  if (report.error || !report.data) return <QueryError error={report.error} onRetry={() => void report.refetch()} />;
  const r = report.data;
  const s = r.stats ?? {};
  const w = s.workouts ?? {};
  const visitsDelta = s.previousVisitDays != null && s.visitDays != null ? s.visitDays - s.previousVisitDays : null;

  return (
    <div className="pp-member-page pp-report">
      <PageHeader title={label(r)} subtitle={t(`member.reports.kind.${r.period}`)} back="/app/me/reports" />
      <div className="pp-report__from">
        <Pulsy size={44} />
        <p>{t(r.period === 'MONTH' ? 'member.reports.fromMonth' : 'member.reports.fromWeek')}</p>
      </div>

      <div className="pp-report__tiles">
        <section className="pp-report__tile" aria-labelledby="pp-rt-visits">
          <h2 id="pp-rt-visits">{t('member.reports.tiles.attendance')}</h2>
          <b>{t('member.reports.visits', { count: s.visitDays ?? 0, days: s.daysInPeriod ?? 0 })}</b>
          <small>
            {visitsDelta == null ? '' : visitsDelta === 0 ? t('member.reports.same') : t(visitsDelta > 0 ? 'member.reports.up' : 'member.reports.down', { count: Math.abs(visitsDelta) })}
            {s.longestVisitStreak ? ` · ${t('member.reports.streak', { count: s.longestVisitStreak })}` : ''}
          </small>
        </section>
        <section className="pp-report__tile" aria-labelledby="pp-rt-health">
          <h2 id="pp-rt-health">{t('member.reports.tiles.health')}</h2>
          <b>{s.steps?.avg != null ? t('member.reports.steps', { value: formatNumber(Math.round(s.steps.avg)) }) : '—'}</b>
          <small>
            {[
              s.sleep?.avgMinutes != null ? t('member.reports.sleep', { value: formatMinutes(Math.round(s.sleep.avgMinutes)) }) : null,
              s.water?.avgGlasses != null ? t('member.reports.water', { value: formatNumber(s.water.avgGlasses, { maximumFractionDigits: 1 }) }) : null,
              s.weight?.change != null ? t('member.reports.weight', { value: `${s.weight.change > 0 ? '+' : ''}${formatNumber(s.weight.change, { maximumFractionDigits: 1 })}` }) : null,
            ]
              .filter(Boolean)
              .join(' · ')}
          </small>
        </section>
        <section className="pp-report__tile" aria-labelledby="pp-rt-workouts">
          <h2 id="pp-rt-workouts">{t('member.reports.tiles.workouts')}</h2>
          <b>{t('member.reports.sessions', { count: w.sessions ?? 0 })}</b>
          <small>
            {w.minutes ? formatMinutes(w.minutes) : ''}
            {(w.parts ?? []).length ? ` · ${(w.parts ?? []).filter((p) => p.bodyPart).map((p) => `${PART_ICON[p.bodyPart!]} ${p.sessions ?? 0}`).join('  ')}` : ''}
          </small>
        </section>
        <section className="pp-report__tile" aria-labelledby="pp-rt-rest">
          <h2 id="pp-rt-rest">{t('member.reports.tiles.rest')}</h2>
          <b>{t('member.reports.restDays', { count: s.restDays ?? 0 })}</b>
          <small>{s.xp?.earned ? t('member.reports.xp', { xp: formatNumber(s.xp.earned) }) : ''}</small>
        </section>
      </div>

      {r.content?.wentWell && (
        <section className="pp-report__part pp-report__part--good">
          <h2>{t('member.reports.wentWell')}</h2>
          <p>{r.content.wentWell}</p>
        </section>
      )}
      {r.content?.mistakes && (
        <section className="pp-report__part pp-report__part--warn">
          <h2>{t('member.reports.mistakes')}</h2>
          <p>{r.content.mistakes}</p>
        </section>
      )}
      {(r.content?.fixNext || r.content?.actions?.length) && (
        <section className="pp-report__part">
          <h2>{t(r.period === 'MONTH' ? 'member.reports.fixMonth' : 'member.reports.fixWeek')}</h2>
          {r.content?.fixNext && <p>{r.content.fixNext}</p>}
          <ol className="pp-report__actions">
            {(r.content?.actions ?? []).map((a) => (
              <li key={a}>{a}</li>
            ))}
          </ol>
        </section>
      )}
      {r.id != null && <PdfButton id={r.id} name={label(r)} />}
    </div>
  );
};

/** PDF: shared or downloaded in the browser; the Android app opens a short-lived link outside the app. */
const PdfButton = ({ id, name }: { id: number; name: string }) => {
  const { t } = useTranslation();
  const { message } = App.useApp();
  const [busy, setBusy] = useState(false);
  const open = async () => {
    setBusy(true);
    try {
      if (Capacitor.isNativePlatform()) {
        const link = await http.post<{ url: string }>(`/me/reports/${id}/pdf-link`).catch(() => null);
        if (link?.url && opensOutsideApp(link.url)) return window.location.assign(link.url);
      }
      const pdf = (await apiClient.get<Blob>(`/me/reports/${id}/pdf`, { responseType: 'blob' })).data;
      await shareOrDownload(pdf, `syno-report-${id}.pdf`, name);
    } catch (error) {
      void message.error(toApiError(error).message ?? t('errors.generic'), 5);
    } finally {
      setBusy(false);
    }
  };
  return (
    <Button size="large" block icon={<DownloadOutlined />} loading={busy} onClick={() => void open()}>
      {t('member.reports.pdf')}
    </Button>
  );
};

export default ReportsPage;
