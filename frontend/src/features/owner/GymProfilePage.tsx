import { useEffect, useMemo } from 'react';
import { App, Button } from 'antd';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { z } from 'zod';
import { useTranslation } from 'react-i18next';
import { PageHeader, PageSkeleton, Section } from '../../components/ui/Page';
import { QueryError } from '../../components/ui/data';
import { StickyActionBar } from '../../components/ui/controls';
import { applyServerErrors, TextField } from '../../components/form/form';
import { StatusTag } from '../../components/StatusTag';
import { optional, ownerApi, ownerKeys } from './api';
import { Kv, PhoneField, useRules, useUnsavedGuard } from './shared';
import { GymLogoSection } from './GymLogoSection';
import { MonthlyReportSection } from './MonthlyReportSection';
import './owner.css';

type Values = { name: string; ownerName: string; email: string; phone: string; address?: string; city: string; state: string };

export const GymProfilePage = () => {
  const { t } = useTranslation();
  const { message } = App.useApp();
  const queryClient = useQueryClient();
  const query = useQuery({ queryKey: ownerKeys.gym, queryFn: ownerApi.gym });
  const r = useRules();
  const schema = useMemo(
    () =>
      z.object({
        name: r.required(120),
        ownerName: r.required(120, 2),
        email: r.email,
        phone: r.phone,
        address: r.optionalText(255),
        city: r.required(100),
        state: r.required(100),
      }),
    [r.t],
  );
  const form = useForm<Values>({ resolver: zodResolver(schema) });
  const { reset } = form;
  useEffect(() => {
    const g = query.data;
    if (g) reset({ name: g.name ?? '', ownerName: g.ownerName ?? '', email: g.email ?? '', phone: g.phone ?? '', address: g.address ?? '', city: g.city ?? '', state: g.state ?? '' });
  }, [query.data, reset]);
  useUnsavedGuard(form.formState.isDirty);

  const save = useMutation({
    mutationFn: (v: Values) =>
      ownerApi.updateGym({
        name: v.name.trim(),
        ownerName: v.ownerName.trim(),
        email: v.email.trim(),
        phone: v.phone.trim(),
        address: optional(v.address),
        city: v.city.trim(),
        state: v.state.trim(),
      }),
    onSuccess: (gym) => {
      queryClient.setQueryData(ownerKeys.gym, gym);
      void message.success(t('owner.gym.saved'));
    },
    onError: (error) => applyServerErrors(error, form.setError),
  });
  const submit = form.handleSubmit((v) => save.mutate(v));

  if (query.isLoading) return <PageSkeleton variant="form" />;
  if (query.error || !query.data) return <QueryError error={query.error} onRetry={() => void query.refetch()} />;
  const gym = query.data;

  return (
    <div className="pp-page pp-narrow">
      <PageHeader title={t('nav.gymProfile')} />
      <GymLogoSection gym={gym} />
      <MonthlyReportSection />
      <Section>
        <Kv
          items={[
            [t('owner.gym.code'), gym.gymCode],
            [t('owner.common.status'), <StatusTag key="s" status={gym.status ?? ''} />],
            [t('owner.gym.timezone'), gym.timezone],
          ]}
        />
      </Section>
      <form onSubmit={submit} noValidate className="pp-form-stack">
        <p className="pp-muted">{t('form.allRequired')}</p>
        <TextField control={form.control} name="name" label={t('owner.gym.name')} maxLength={120} autoComplete="organization" />
        <TextField control={form.control} name="ownerName" label={t('owner.gym.ownerName')} maxLength={120} autoComplete="name" />
        <TextField
          control={form.control}
          name="email"
          label={t('owner.gym.email')}
          hint={t('owner.gym.contactHint')}
          type="email"
          inputMode="email"
          autoComplete="email"
          spellCheck={false}
          maxLength={160}
        />
        <PhoneField control={form.control} name="phone" label={t('owner.gym.phone')} />
        <TextField control={form.control} name="address" label={t('owner.gym.address')} required={false} maxLength={255} autoComplete="street-address" />
        <TextField control={form.control} name="city" label={t('owner.gym.city')} maxLength={100} autoComplete="address-level2" />
        <TextField control={form.control} name="state" label={t('owner.gym.state')} maxLength={100} autoComplete="address-level1" />
        <StickyActionBar>
          <Button type="primary" size="large" htmlType="submit" loading={save.isPending}>
            {t('owner.gym.save')}
          </Button>
        </StickyActionBar>
      </form>
    </div>
  );
};
