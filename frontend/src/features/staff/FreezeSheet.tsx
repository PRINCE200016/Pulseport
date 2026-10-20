import { useEffect, useMemo } from 'react';
import { useNavigate, useParams } from 'react-router-dom';
import { useForm, useWatch } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { z } from 'zod';
import { App, Button } from 'antd';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { http, type Schemas } from '../../api/http';
import { ResponsiveSheet } from '../../components/ui/controls';
import { PageSkeleton, Section } from '../../components/ui/Page';
import { QueryError } from '../../components/ui/data';
import { StatusTag } from '../../components/StatusTag';
import { applyServerErrors, DateField, SegmentedField, TextAreaField } from '../../components/form/form';
import { formatDay, isoToday } from '../../utils/format';
import { addDays, invalidateStaff, useMember, useStaff } from './api';
import './staff.css';

export type Freeze = Schemas['FreezeDto'];
const DAYS = ['7', '15', '30', '60', '90'] as const;

/** .../members/:id/freeze (M7.4): 7-90 days from today or a later start, with a reason; shows the new end date. */
export const FreezeSheet = () => {
  const { t } = useTranslation();
  const { id = '' } = useParams();
  const { base } = useStaff();
  const { message } = App.useApp();
  const client = useQueryClient();
  const navigate = useNavigate();
  const member = useMember(id);
  const today = isoToday();
  const close = () => navigate(`${base}/members/${id}?tab=membership`);
  const schema = useMemo(
    () =>
      z.object({
        days: z.enum(DAYS),
        startDate: z.string().nullable().optional(),
        reason: z.string().trim().min(2, t('staff.freeze.reasonRequired')).max(200),
      }),
    [t],
  );
  type Values = z.infer<typeof schema>;
  const { control, handleSubmit, setError, formState } = useForm<Values>({
    resolver: zodResolver(schema),
    defaultValues: { days: '15', startDate: today, reason: '' },
  });
  const days = Number(useWatch({ control, name: 'days' }));
  const paidUntil = member.data?.paidUntil;
  const save = useMutation({
    mutationFn: (v: Values) => http.post<Freeze>(`/manage/members/${id}/freeze`, { days: Number(v.days), startDate: v.startDate || undefined, reason: v.reason.trim() }),
    onSuccess: (f) => {
      void message.success(t('staff.freeze.done', { date: formatDay(f.membershipEnd) }), 3);
      invalidateStaff(client);
    },
    onError: (error) => {
      const apiError = applyServerErrors(error, setError, { toastOther: false });
      if (!apiError.fieldErrors.length) void message.error(apiError.message ?? t('errors.generic'), 5);
    },
  });
  useEffect(() => {
    if (save.isSuccess) close();
  }, [save.isSuccess]);
  const submit = handleSubmit((v) => save.mutate(v));

  return (
    <ResponsiveSheet
      title={t('staff.freeze.title', { name: member.data?.fullName ?? '' })}
      onClose={close}
      dirty={formState.isDirty && !save.isSuccess}
      footer={
        <Button type="primary" size="large" loading={save.isPending} onClick={submit}>
          {t('staff.freeze.submit')}
        </Button>
      }
    >
      {member.isLoading ? (
        <PageSkeleton variant="form" />
      ) : (
        <form className="pp-form-stack" onSubmit={submit} noValidate>
          <p className="pp-muted">{t('staff.freeze.intro')}</p>
          <SegmentedField
            control={control}
            name="days"
            label={t('staff.freeze.days')}
            options={DAYS.map((d) => ({ value: d, label: t('staff.freeze.daysOption', { count: Number(d) }) }))}
          />
          <DateField control={control} name="startDate" label={t('staff.freeze.start')} minDate={today} maxDate={addDays(today, 30)} />
          <TextAreaField control={control} name="reason" label={t('staff.freeze.reason')} maxLength={200} hint={t('staff.freeze.reasonHint')} />
          {paidUntil && (
            <p className="pp-freeze-preview" aria-live="polite">
              {t('staff.freeze.newEnd', { date: formatDay(addDays(paidUntil, days)) })}
            </p>
          )}
          <p className="pp-staff-caption">{t('staff.freeze.rules')}</p>
        </form>
      )}
    </ResponsiveSheet>
  );
};

/** Running or planned freeze on the member detail, with End freeze (M7.4). */
export const FreezeBanner = ({ memberId, freeze }: { memberId: number; freeze: Freeze }) => {
  const { t } = useTranslation();
  const { message } = App.useApp();
  const client = useQueryClient();
  const end = useMutation({
    mutationFn: () => http.post<Freeze>(`/manage/members/${memberId}/unfreeze`),
    onSuccess: (f) => {
      void message.success(t('staff.freeze.ended', { count: f.daysReturned ?? 0 }), 3);
      invalidateStaff(client);
    },
    onError: (error) => void message.error(applyServerErrors(error, () => undefined, { toastOther: false }).message ?? t('errors.generic'), 5),
  });
  const running = freeze.state === 'RUNNING';
  return (
    <div className="pp-freeze-banner" role="status">
      <span className="pp-freeze-banner__icon" aria-hidden="true">❄</span>
      <div className="pp-freeze-banner__text">
        <strong>{running ? t('staff.freeze.runningUntil', { date: formatDay(freeze.endDate) }) : t('staff.freeze.planned', { from: formatDay(freeze.startDate), to: formatDay(freeze.endDate) })}</strong>
        <span>{freeze.reason}</span>
      </div>
      <Button loading={end.isPending} onClick={() => end.mutate()}>
        {running ? t('staff.freeze.endNow') : t('staff.freeze.cancel')}
      </Button>
    </div>
  );
};

/** Freeze history in the membership tab. */
export const FreezeHistory = ({ memberId }: { memberId: number }) => {
  const { t } = useTranslation();
  const query = useQuery({
    queryKey: ['staff', 'freezes', memberId],
    queryFn: () => http.get<Freeze[]>(`/manage/members/${memberId}/freezes`),
  });
  return (
    <Section title={t('staff.freeze.history')} id="pp-freeze-history">
      {query.isLoading ? (
        <PageSkeleton variant="list" />
      ) : query.error ? (
        <QueryError error={query.error} onRetry={() => void query.refetch()} />
      ) : !query.data?.length ? (
        <p className="pp-muted">{t('staff.freeze.none')}</p>
      ) : (
        <ul className="pp-staff-list">
          {query.data.map((f) => (
            <li key={f.id} className="pp-surface pp-staff-card">
              <div className="pp-staff-card__top">
                <span className="pp-staff-card__title">{t('staff.freeze.range', { from: formatDay(f.startDate), to: formatDay(f.endDate) })}</span>
                <StatusTag status={`FREEZE_${f.state}`} />
              </div>
              <p className="pp-staff-card__meta">
                {[f.reason, f.daysReturned ? t('staff.freeze.returned', { count: f.daysReturned }) : null, f.createdByName].filter(Boolean).join(' · ')}
              </p>
            </li>
          ))}
        </ul>
      )}
    </Section>
  );
};
