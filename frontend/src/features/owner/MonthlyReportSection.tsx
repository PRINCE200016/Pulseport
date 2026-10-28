import { App, Switch } from 'antd';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { http } from '../../api/http';
import { toApiError } from '../../api/errors';
import { Section } from '../../components/ui/Page';
import { formatMonth } from '../../utils/format';

/** GET/PUT /owner/monthly-report (#19, D84); newer than the generated API types. */
export type MonthlyReport = { enabled?: boolean; lastSentFor?: string | null };
const KEY = ['owner', 'monthly-report'] as const;

/**
 * The owner's "Monthly report by email" switch on the gym profile (#19, D84): last month's money,
 * members, renewals and attendance as a PDF by email on the 1st. On by default.
 */
export const MonthlyReportSection = () => {
  const { t } = useTranslation();
  const { message } = App.useApp();
  const queryClient = useQueryClient();
  const query = useQuery({ queryKey: KEY, queryFn: () => http.get<MonthlyReport>('/owner/monthly-report') });
  const save = useMutation({
    mutationFn: (enabled: boolean) => http.put<MonthlyReport>('/owner/monthly-report', { enabled }),
    onSuccess: (report) => {
      queryClient.setQueryData(KEY, report);
      void message.success(t(report.enabled ? 'owner.report.turnedOn' : 'owner.report.turnedOff'));
    },
    onError: (error) => void message.error(toApiError(error).message ?? t('errors.generic')),
  });
  if (query.error) return null;
  const report = query.data;
  const lastSent = report?.lastSentFor;
  return (
    <Section title={t('owner.report.title')} id="pp-monthly-report">
      <label className="pp-switch-row">
        <span className="pp-switch-row__text">
          <span>{t('owner.report.label')}</span>
          <span className="pp-field__hint">{t('owner.report.hint')}</span>
        </span>
        <Switch checked={!!report?.enabled} loading={query.isLoading || save.isPending} onChange={(v) => save.mutate(v)} />
      </label>
      {report && (
        <p className="pp-field__hint">{lastSent ? t('owner.report.lastSent', { month: formatMonth(lastSent) }) : t('owner.report.notSentYet')}</p>
      )}
    </Section>
  );
};
