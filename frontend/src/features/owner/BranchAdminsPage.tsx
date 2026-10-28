import { useEffect, useMemo, useState } from 'react';
import { Link, Outlet, useNavigate, useParams } from 'react-router-dom';
import { App, Button, Select, Tag } from 'antd';
import { PlusOutlined } from '@ant-design/icons';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useForm, useWatch } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { z } from 'zod';
import { useTranslation } from 'react-i18next';
import { PageHeader, ListCard, PageSkeleton, Section } from '../../components/ui/Page';
import { DataTable, QueryError, usePagedQuery, useIsCompact } from '../../components/ui/data';
import { ConfirmDangerModal, FilterBar, ResponsiveSheet, StickyActionBar } from '../../components/ui/controls';
import { applyServerErrors, SelectField, TextField } from '../../components/form/form';
import { StatusTag } from '../../components/StatusTag';
import { useUrlState } from '../../hooks/useUrlState';
import { formatDate, formatRelative } from '../../utils/format';
import { optional, ownerApi, ownerKeys, type BranchAdmin } from './api';
import { Kv, PhoneField, useOwnerErrors, useRules, useSheetClose } from './shared';
import { StaffCredentials } from './StaffCredentials';
import './owner.css';

const LIST = '/owner/branch-admins';

const useBranchOptions = (activeOnly: boolean) => {
  const query = useQuery({
    queryKey: activeOnly ? ownerKeys.activeBranches : [...ownerKeys.branches, 'all'],
    queryFn: activeOnly ? ownerApi.activeBranches : ownerApi.allBranches,
  });
  return { ...query, options: (query.data?.items ?? []).map((b) => ({ value: b.id!, label: b.name ?? '' })) };
};

const LastLogin = ({ admin }: { admin: BranchAdmin }) => {
  const { t } = useTranslation();
  return <>{admin.lastLoginAt ? t('owner.admins.lastLogin', { when: formatRelative(admin.lastLoginAt) }) : t('owner.admins.neverLoggedIn')}</>;
};

const TempTag = ({ admin }: { admin: BranchAdmin }) => {
  const { t } = useTranslation();
  return admin.mustChangePassword ? <Tag className="pp-temp-tag">{t('owner.admins.tempPassword')}</Tag> : null;
};

export const BranchAdminsList = () => {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const compact = useIsCompact();
  const { values, page, set } = useUrlState(['branchId', 'status'] as const);
  const branches = useBranchOptions(false);
  const query = usePagedQuery<BranchAdmin>({
    queryKey: [...ownerKeys.admins, 'list', values.branchId, values.status],
    fetchPage: (p) => ownerApi.admins({ branchId: values.branchId, status: values.status, page: p, size: 20, sort: 'fullName,asc' }),
    page,
    accumulate: compact,
  });
  const filtered = !!(values.branchId || values.status);
  const addButton = (
    <Button type="primary" size="large" icon={<PlusOutlined />} onClick={() => navigate('new')}>
      {t('owner.admins.add')}
    </Button>
  );
  const branchName = (id: string) => branches.options.find((o) => String(o.value) === id)?.label ?? id;

  return (
    <div className="pp-page">
      <PageHeader title={t('nav.branchAdmins')} actions={compact ? undefined : addButton} />
      <FilterBar
        values={values}
        onApply={set}
        filters={[
          {
            key: 'branchId',
            label: t('owner.common.branch'),
            chip: branchName,
            render: (value, onChange) => (
              <Select
                value={value}
                onChange={onChange}
                aria-label={t('owner.common.branch')}
                loading={branches.isLoading}
                options={[{ value: '', label: t('owner.common.allBranches') }, ...branches.options.map((o) => ({ ...o, value: String(o.value) }))]}
              />
            ),
          },
          {
            key: 'status',
            label: t('owner.common.status'),
            chip: (v) => t(`statusNames.${v}`),
            render: (value, onChange) => (
              <Select
                value={value}
                onChange={onChange}
                aria-label={t('owner.common.status')}
                options={[
                  { value: '', label: t('filters.all') },
                  { value: 'ACTIVE', label: t('statusNames.ACTIVE') },
                  { value: 'INACTIVE', label: t('statusNames.INACTIVE') },
                ]}
              />
            ),
          },
        ]}
      />
      <DataTable<BranchAdmin>
        rowKey="id"
        query={query}
        page={page}
        onPageChange={(p) => set({ page: p })}
        caption={t('nav.branchAdmins')}
        onRowClick={(row) => navigate(String(row.id))}
        empty={
          filtered
            ? { title: t('owner.admins.emptyFiltered') }
            : { title: t('owner.admins.empty'), description: t('owner.admins.emptyHint'), action: compact ? undefined : addButton }
        }
        columns={[
          {
            title: t('owner.admins.fullName'),
            dataIndex: 'fullName',
            render: (name: string, row) => (
              <span className="pp-inline-meta">
                <Link to={String(row.id)}>{name}</Link>
                <TempTag admin={row} />
              </span>
            ),
          },
          { title: t('owner.admins.staffId'), dataIndex: 'staffCode', render: (code: string | null) => code ?? '—' },
          { title: t('owner.admins.email'), dataIndex: 'email', render: (email: string | null) => (email ? <span className="pp-truncate" title={email}>{email}</span> : '—') },
          { title: t('owner.common.branch'), dataIndex: 'branchName' },
          { title: t('owner.admins.lastLoginColumn'), dataIndex: 'lastLoginAt', render: (_: unknown, row) => <LastLogin admin={row} /> },
          { title: t('owner.common.status'), dataIndex: 'status', render: (s: string) => <StatusTag status={s} /> },
        ]}
        mobileRender={(row) => (
          <ListCard
            to={String(row.id)}
            title={row.fullName}
            status={<StatusTag status={row.status ?? ''} />}
            meta={[row.branchName, row.staffCode].filter(Boolean).join(' · ')}
            keyValue={
              <span className="pp-inline-meta">
                <LastLogin admin={row} />
                <TempTag admin={row} />
              </span>
            }
          />
        )}
      />
      {compact && <StickyActionBar>{addButton}</StickyActionBar>}
      <Outlet />
    </div>
  );
};

type CreateValues = { fullName: string; email: string; phone?: string; branchId?: number };

export const BranchAdminCreateSheet = () => {
  const { t } = useTranslation();
  const { message } = App.useApp();
  const queryClient = useQueryClient();
  const sheet = useSheetClose(LIST);
  const branches = useBranchOptions(true);
  const r = useRules();
  const schema = useMemo(
    () =>
      z.object({
        fullName: r.required(120, 2),
        // Optional (D80): admins sign in with their staff ID
        email: r.email.or(z.literal('')),
        phone: r.optionalPhone,
        branchId: z.number({ required_error: t('owner.admins.branchRequired'), invalid_type_error: t('owner.admins.branchRequired') }),
      }),
    [r.t],
  );
  const form = useForm<CreateValues>({ resolver: zodResolver(schema), defaultValues: { fullName: '', email: '', phone: '' } });
  const [created, setCreated] = useState<BranchAdmin | null>(null);
  const create = useMutation({
    // The temporary password comes back once in this answer (D80) and is shown once
    mutationFn: (v: CreateValues) =>
      ownerApi.createAdmin({ fullName: v.fullName.trim(), email: optional(v.email) as string, phone: optional(v.phone), branchId: v.branchId! }),
    onSuccess: (admin) => {
      void queryClient.invalidateQueries({ queryKey: ownerKeys.admins });
      void message.success(t('owner.admins.created', { name: admin.fullName }));
      setCreated(admin);
    },
    onError: (error) => applyServerErrors(error, form.setError),
  });
  const submit = form.handleSubmit((v) => create.mutate(v));
  return (
    <ResponsiveSheet
      title={t('owner.admins.add')}
      onClose={sheet.close}
      dirty={form.formState.isDirty && !sheet.saved}
      footer={
        <>
          <Button size="large" onClick={sheet.close}>
            {t('common.cancel')}
          </Button>
          <Button type="primary" size="large" loading={create.isPending} onClick={submit}>
            {t('owner.admins.add')}
          </Button>
        </>
      }
    >
      <form onSubmit={submit} noValidate className="pp-form-stack">
        <p className="pp-muted">{t('owner.admins.emailedNote')}</p>
        <TextField control={form.control} name="fullName" label={t('owner.admins.fullName')} maxLength={120} autoComplete="off" />
        <TextField
          control={form.control}
          name="email"
          label={t('owner.admins.email')}
          hint={t('owner.admins.emailHint')}
          required={false}
          type="email"
          inputMode="email"
          autoComplete="off"
          spellCheck={false}
          maxLength={160}
        />
        <PhoneField control={form.control} name="phone" label={t('owner.admins.phone')} required={false} />
        <SelectField
          control={form.control}
          name="branchId"
          label={t('owner.common.branch')}
          options={branches.options}
          loading={branches.isLoading}
          placeholder={t('owner.common.chooseBranch')}
          showSearch
        />
        <button type="submit" hidden />
      </form>
      <StaffCredentials
        admin={created}
        onClose={() => {
          setCreated(null);
          sheet.closeAfterSave();
        }}
      />
    </ResponsiveSheet>
  );
};

export const BranchAdminDetail = () => {
  const { id = '' } = useParams();
  const { t } = useTranslation();
  const { message } = App.useApp();
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const query = useQuery({ queryKey: ownerKeys.admin(id), queryFn: () => ownerApi.admin(id) });
  const { handle } = useOwnerErrors(() => void query.refetch());
  const [confirm, setConfirm] = useState<'reset' | 'disable' | null>(null);
  const [credentials, setCredentials] = useState<BranchAdmin | null>(null);

  const onSaved = (admin: BranchAdmin) => {
    queryClient.setQueryData(ownerKeys.admin(id), admin);
    void queryClient.invalidateQueries({ queryKey: ownerKeys.admins });
    setConfirm(null);
  };
  const status = useMutation({
    mutationFn: (next: 'ACTIVE' | 'INACTIVE') => ownerApi.adminStatus(id, { status: next }),
    onSuccess: (admin) => {
      onSaved(admin);
      void message.success(t(admin.status === 'ACTIVE' ? 'owner.admins.enabled' : 'owner.admins.disabled', { name: admin.fullName }));
    },
    onError: (error) => {
      setConfirm(null);
      handle(error);
    },
  });
  const reset = useMutation({
    mutationFn: () => ownerApi.resetAdminPassword(id),
    onSuccess: (admin) => {
      // The password is shown once and not kept in the cache
      onSaved({ ...admin, temporaryPassword: undefined });
      void message.success(t('owner.admins.resetDone'));
      setCredentials(admin);
    },
    onError: (error) => {
      setConfirm(null);
      handle(error);
    },
  });

  if (query.isLoading) return <PageSkeleton variant="detail" />;
  if (query.error || !query.data) return <QueryError error={query.error} onRetry={() => void query.refetch()} />;
  const admin = query.data;
  const active = admin.status === 'ACTIVE';

  return (
    <div className="pp-page pp-detail">
      <PageHeader
        title={admin.fullName ?? ''}
        back={LIST}
        subtitle={
          <span className="pp-inline-meta">
            <StatusTag status={admin.status ?? ''} />
            <TempTag admin={admin} />
          </span>
        }
        actions={
          <Button size="large" onClick={() => navigate('edit')}>
            {t('common.edit')}
          </Button>
        }
      />
      <Section title={t('owner.admins.profile')} id="pp-admin-profile">
        <Kv
          items={[
            [t('owner.admins.staffId'), admin.staffCode ?? '—'],
            [t('owner.admins.email'), admin.email ?? '—'],
            [t('owner.admins.phone'), admin.phone ? <a href={`tel:+91${admin.phone}`}>{admin.phone}</a> : '-'],
            [t('owner.common.branch'), admin.branchName ? `${admin.branchName} (${admin.branchCode})` : '-'],
            [t('owner.admins.lastLoginColumn'), <LastLogin key="l" admin={admin} />],
            [t('owner.common.created'), formatDate(admin.createdAt)],
          ]}
        />
      </Section>
      {active && (
        <Section title={t('owner.admins.signIn')} id="pp-admin-signin">
          <p className="pp-muted">{t('owner.admins.resetHelp')}</p>
          <div>
            <Button size="large" onClick={() => setConfirm('reset')}>
              {t('owner.admins.reset')}
            </Button>
          </div>
        </Section>
      )}
      <Section title={t('owner.common.dangerZone')} id="pp-admin-danger">
        <div className="pp-surface pp-danger-zone pp-form-stack">
          <p className="pp-muted">{active ? t('owner.admins.disableHelp') : t('owner.admins.enableHelp')}</p>
          {active ? (
            <Button danger size="large" onClick={() => setConfirm('disable')}>
              {t('owner.admins.disable')}
            </Button>
          ) : (
            <Button size="large" loading={status.isPending} onClick={() => status.mutate('ACTIVE')}>
              {t('owner.admins.enable')}
            </Button>
          )}
        </div>
      </Section>
      <ConfirmDangerModal
        open={confirm === 'reset'}
        title={t('owner.admins.resetTitle', { name: admin.fullName })}
        consequences={[t('owner.admins.resetConsequence', { name: admin.fullName })]}
        confirmText={t('owner.admins.reset')}
        loading={reset.isPending}
        onConfirm={() => reset.mutate()}
        onCancel={() => setConfirm(null)}
      />
      <ConfirmDangerModal
        open={confirm === 'disable'}
        title={t('owner.admins.disableTitle', { name: admin.fullName })}
        consequences={[t('owner.admins.disableConsequence', { name: admin.fullName })]}
        confirmText={t('owner.admins.disable')}
        loading={status.isPending}
        onConfirm={() => status.mutate('INACTIVE')}
        onCancel={() => setConfirm(null)}
      />
      <Outlet />
      <StaffCredentials admin={credentials} onClose={() => setCredentials(null)} />
    </div>
  );
};

type EditValues = { fullName: string; phone?: string; branchId?: number };

export const BranchAdminEditSheet = () => {
  const { id = '' } = useParams();
  const { t } = useTranslation();
  const { message } = App.useApp();
  const queryClient = useQueryClient();
  const sheet = useSheetClose(`${LIST}/${id}`);
  const query = useQuery({ queryKey: ownerKeys.admin(id), queryFn: () => ownerApi.admin(id) });
  const branches = useBranchOptions(true);
  const r = useRules();
  const schema = useMemo(
    () =>
      z.object({
        fullName: r.required(120, 2),
        phone: r.optionalPhone,
        branchId: z.number({ required_error: t('owner.admins.branchRequired'), invalid_type_error: t('owner.admins.branchRequired') }),
      }),
    [r.t],
  );
  const form = useForm<EditValues>({ resolver: zodResolver(schema), defaultValues: { fullName: '', phone: '' } });
  const { reset } = form;
  useEffect(() => {
    if (query.data) reset({ fullName: query.data.fullName ?? '', phone: query.data.phone ?? '', branchId: query.data.branchId });
  }, [query.data, reset]);
  const branchId = useWatch({ control: form.control, name: 'branchId' });
  const moving = !!query.data && branchId !== undefined && branchId !== query.data.branchId;
  // The current branch stays selectable even when it is inactive (the backend only checks a new branch)
  const options =
    query.data && !branches.options.some((o) => o.value === query.data.branchId)
      ? [{ value: query.data.branchId!, label: query.data.branchName ?? '' }, ...branches.options]
      : branches.options;

  const save = useMutation({
    mutationFn: (v: EditValues) => ownerApi.updateAdmin(id, { fullName: v.fullName.trim(), phone: optional(v.phone), branchId: v.branchId! }),
    onSuccess: (admin) => {
      queryClient.setQueryData(ownerKeys.admin(id), admin);
      void queryClient.invalidateQueries({ queryKey: ownerKeys.admins });
      void message.success(t('owner.admins.saved'));
      sheet.closeAfterSave();
    },
    onError: (error) => applyServerErrors(error, form.setError),
  });
  const submit = form.handleSubmit((v) => save.mutate(v));

  return (
    <ResponsiveSheet
      title={t('owner.admins.editTitle')}
      onClose={sheet.close}
      dirty={form.formState.isDirty && !sheet.saved}
      footer={
        <>
          <Button size="large" onClick={sheet.close}>
            {t('common.cancel')}
          </Button>
          <Button type="primary" size="large" loading={save.isPending} disabled={!query.data} onClick={submit}>
            {t('owner.admins.save')}
          </Button>
        </>
      }
    >
      {query.isLoading ? (
        <PageSkeleton variant="form" />
      ) : query.error ? (
        <QueryError error={query.error} onRetry={() => void query.refetch()} />
      ) : (
        <form onSubmit={submit} noValidate className="pp-form-stack">
          <TextField control={form.control} name="fullName" label={t('owner.admins.fullName')} maxLength={120} autoComplete="off" />
          <div className="pp-field">
            <span className="pp-field__label">{t('owner.admins.email')}</span>
            <span className="pp-readonly">{query.data?.email}</span>
            <span className="pp-field__hint">{t('owner.admins.emailFixed')}</span>
          </div>
          <PhoneField control={form.control} name="phone" label={t('owner.admins.phone')} required={false} />
          <SelectField
            control={form.control}
            name="branchId"
            label={t('owner.common.branch')}
            options={options}
            loading={branches.isLoading}
            showSearch
          />
          {moving && (
            <p className="pp-warning-note" role="status">
              {t('owner.admins.moveWarning', { name: query.data?.fullName })}
            </p>
          )}
          <button type="submit" hidden />
        </form>
      )}
    </ResponsiveSheet>
  );
};
