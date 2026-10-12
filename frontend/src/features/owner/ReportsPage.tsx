import { useMemo } from 'react';
import { Button, Radio } from 'antd';
import { Controller, useForm, useWatch } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { z } from 'zod';
import dayjs from 'dayjs';
import { useTranslation } from 'react-i18next';
import { PageHeader, Section } from '../../components/ui/Page';
import { DownloadButton, StickyActionBar } from '../../components/ui/controls';
import { DateField, SegmentedField, SelectField } from '../../components/form/form';
import { useOwnerBranches } from '../staff/api';
import './owner.css';

export const REPORT_TYPES = ['members', 'renewals', 'branch-summary', 'activity'] as const;
export type ReportType = (typeof REPORT_TYPES)[number];
/** Longest range the server accepts, both ends included. */
export const MAX_RANGE_DAYS = 366;

type Values = { type: ReportType; format: 'xlsx' | 'pdf'; from?: string | null; to?: string | null; branchId: string };

/** Why a from-to range is refused (the server's rule), or null; an open end uses the server default. */
export const rangeIssue = (from?: string | null, to?: string | null): 'endBeforeStart' | 'tooLong' | null => {
  if (!from || !to) return null;
  if (to < from) return 'endBeforeStart';
  return dayjs(to).diff(dayjs(from), 'day') + 1 > MAX_RANGE_DAYS ? 'tooLong' : null;
};

/** GET /owner/reports/{type} with only the filters that are set; the members report ignores dates. */
export const reportUrl = ({ type, format, from, to, branchId }: Values) => {
  const params = new URLSearchParams({ format });
  if (type !== 'members') {
    if (from) params.set('from', from);
    if (to) params.set('to', to);
  }
  if (branchId) params.set('branchId', branchId);
  return `/owner/reports/${type}?${params.toString()}`;
};

/** /owner/reports: pick a report, its dates, a branch and a format, then download (spec 9.6, M6.1). */
export const ReportsPage = () => {
  const { t } = useTranslation();
  const branches = useOwnerBranches(true);
  const schema = useMemo(
    () =>
      z
        .object({
          type: z.enum(REPORT_TYPES),
          format: z.enum(['xlsx', 'pdf']),
          from: z.string().nullish(),
          to: z.string().nullish(),
          branchId: z.string(),
        })
        .superRefine((v, ctx) => {
          const issue = v.type === 'members' ? null : rangeIssue(v.from, v.to);
          if (issue) ctx.addIssue({ code: 'custom', path: ['to'], message: t(`owner.reports.${issue}`, { max: MAX_RANGE_DAYS }) });
        }),
    [t],
  );
  const form = useForm<Values>({
    resolver: zodResolver(schema),
    mode: 'onChange',
    defaultValues: { type: 'members', format: 'xlsx', from: null, to: null, branchId: '' },
  });
  const values = useWatch({ control: form.control }) as Values;
  const type = values.type ?? 'members';

  const branchOptions = [
    { value: '', label: t('owner.common.allBranches') },
    ...(branches.data?.items ?? []).map((b) => ({ value: String(b.id), label: b.name ?? '' })),
  ];

  return (
    <div className="pp-page pp-narrow">
      <PageHeader title={t('nav.reports')} subtitle={t('owner.reports.subtitle')} />
      <form className="pp-reports" onSubmit={(e) => e.preventDefault()} noValidate>
        <Section title={t('owner.reports.typeTitle')}>
          <Controller
            control={form.control}
            name="type"
            render={({ field }) => (
              <Radio.Group
                {...field}
                className="pp-report-types"
                aria-label={t('owner.reports.typeTitle')}
                onChange={(e) => {
                  field.onChange(e.target.value);
                  void form.trigger();
                }}
              >
                {REPORT_TYPES.map((value) => (
                  <Radio key={value} value={value} className="pp-report-type">
                    <span className="pp-report-type__name">{t(`owner.reports.types.${value}.name`)}</span>
                    <span className="pp-report-type__desc">{t(`owner.reports.types.${value}.description`)}</span>
                  </Radio>
                ))}
              </Radio.Group>
            )}
          />
        </Section>

        <Section title={t('owner.reports.filtersTitle')}>
          {type === 'members' ? (
            <p className="pp-muted pp-reports__note">{t('owner.reports.membersToday')}</p>
          ) : (
            <div className="pp-reports__dates">
              <DateField control={form.control} name="from" label={t('owner.reports.from')} required={false} />
              <DateField
                control={form.control}
                name="to"
                label={t('owner.reports.to')}
                required={false}
                hint={t(type === 'renewals' ? 'owner.reports.defaultAhead' : 'owner.reports.defaultPast')}
              />
            </div>
          )}
          <SelectField
            control={form.control}
            name="branchId"
            label={t('owner.common.branch')}
            options={branchOptions}
            loading={branches.isLoading}
            showSearch
          />
          {branches.error && (
            <p className="pp-field__error" role="alert">
              {t('owner.reports.branchesFailed')}{' '}
              <Button type="link" size="small" onClick={() => void branches.refetch()}>
                {t('owner.reports.retry')}
              </Button>
            </p>
          )}
          <SegmentedField
            control={form.control}
            name="format"
            label={t('owner.reports.format')}
            options={[
              { value: 'xlsx', label: t('owner.reports.xlsx') },
              { value: 'pdf', label: t('owner.reports.pdf') },
            ]}
          />
        </Section>

        <p className="pp-field__hint">{t('owner.reports.limits')}</p>
        <StickyActionBar>
          <DownloadButton
            url={reportUrl({ ...values, type })}
            fileName={`pulseport-${type}.${values.format ?? 'xlsx'}`}
            label={t('owner.reports.download')}
            type="primary"
            block
            disabled={!form.formState.isValid}
          />
        </StickyActionBar>
      </form>
    </div>
  );
};
