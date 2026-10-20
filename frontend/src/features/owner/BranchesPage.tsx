import { useEffect, useMemo, useState } from 'react';
import { Link, Outlet, useNavigate, useParams } from 'react-router-dom';
import { App, Button, Select, Skeleton, Switch } from 'antd';
import { PlusOutlined } from '@ant-design/icons';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { z } from 'zod';
import { useTranslation } from 'react-i18next';
import { apiClient } from '../../api/axios';
import { toApiError } from '../../api/errors';
import { PageHeader, ListCard, PageSkeleton, Section } from '../../components/ui/Page';
import { DataTable, QueryError, usePagedQuery, useIsCompact } from '../../components/ui/data';
import { ConfirmDangerModal, DownloadButton, FilterBar, ResponsiveSheet, StickyActionBar } from '../../components/ui/controls';
import { usePlanFeatures } from '../../components/plans/features';
import { applyServerErrors, TextField } from '../../components/form/form';
import { StatusTag } from '../../components/StatusTag';
import { useUrlState } from '../../hooks/useUrlState';
import { formatDate } from '../../utils/format';
import { optional, ownerApi, ownerKeys, type Branch } from './api';
import { Kv, PhoneField, PlanLimitMeter, useOwnerErrors, useRules, useSheetClose } from './shared';
import './owner.css';

const LIST = '/owner/branches';

/** Lower-cased branch code, as the backend names the files (Design.md 13.2.6). */
const fileCode = (branch: Branch) => (branch.branchCode ? branch.branchCode.toLowerCase() : `branch-${branch.id}`);

export const BranchesList = () => {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const compact = useIsCompact();
  const { values, page, set } = useUrlState(['status'] as const);
  const query = usePagedQuery<Branch>({
    queryKey: [...ownerKeys.branches, 'list', values.status],
    fetchPage: (p) => ownerApi.branches({ status: values.status, page: p, size: 20, sort: 'name,asc' }),
    page,
    accumulate: compact,
  });
  const subscription = useQuery({ queryKey: ownerKeys.subscription, queryFn: ownerApi.subscription });
  const usage = subscription.data?.usage;
  const noPlan = subscription.isSuccess && usage?.branchesMax == null;
  const atLimit = !!usage && usage.branchesMax != null && usage.branchesUsed >= usage.branchesMax;
  const blockedReason = noPlan ? t('owner.branches.noPlan') : atLimit ? t('owner.branches.atLimit') : null;

  const statusFilter = (value: string, onChange: (v: string) => void) => (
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
  );

  const addButton = (
    <Button type="primary" size="large" icon={<PlusOutlined />} disabled={!!blockedReason} onClick={() => navigate('new')} aria-describedby={blockedReason ? 'pp-branch-limit' : undefined}>
      {t('owner.branches.add')}
    </Button>
  );

  return (
    <div className="pp-page">
      <PageHeader title={t('nav.branches')} actions={compact ? undefined : addButton} />
      {subscription.isLoading ? (
        <Skeleton.Input active block />
      ) : (
        usage && usage.branchesMax != null && <PlanLimitMeter used={usage.branchesUsed} max={usage.branchesMax} labelKey="owner.meter.branches" />
      )}
      {blockedReason && !compact && (
        <p id="pp-branch-limit" className="pp-muted">
          {blockedReason}
        </p>
      )}
      <FilterBar
        filters={[{ key: 'status', label: t('owner.common.status'), render: statusFilter, chip: (v) => t(`statusNames.${v}`) }]}
        values={values}
        onApply={set}
      />
      <DataTable<Branch>
        rowKey="id"
        query={query}
        page={page}
        onPageChange={(p) => set({ page: p })}
        caption={t('nav.branches')}
        onRowClick={(row) => navigate(String(row.id))}
        empty={{ title: values.status ? t('owner.branches.emptyFiltered') : t('owner.branches.empty') }}
        columns={[
          { title: t('owner.branches.name'), dataIndex: 'name', render: (name: string, row) => <Link to={String(row.id)}>{name}</Link> },
          { title: t('owner.branches.code'), dataIndex: 'branchCode' },
          { title: t('owner.branches.city'), dataIndex: 'city' },
          { title: t('owner.common.status'), dataIndex: 'status', render: (s: string) => <StatusTag status={s} /> },
        ]}
        mobileRender={(row) => (
          <ListCard to={String(row.id)} title={row.name} status={<StatusTag status={row.status ?? ''} />} meta={row.branchCode} keyValue={row.city} />
        )}
      />
      {compact && (
        <StickyActionBar>
          <div className="pp-sticky-stack">
            {addButton}
            {blockedReason && (
              <span id="pp-branch-limit" className="pp-field__hint">
                {blockedReason}
              </span>
            )}
          </div>
        </StickyActionBar>
      )}
      <Outlet />
    </div>
  );
};

type BranchValues = { name: string; address?: string; city: string; phone?: string };

const useBranchSchema = () => {
  const r = useRules();
  return useMemo(() => z.object({ name: r.required(120), address: r.optionalText(255), city: r.required(100), phone: r.optionalPhone }), [r.t]);
};

/** Fields shared by create and edit (BranchRequest). */
const BranchFields = ({ control }: { control: ReturnType<typeof useForm<BranchValues>>['control'] }) => {
  const { t } = useTranslation();
  return (
    <div className="pp-form-stack">
      <TextField control={control} name="name" label={t('owner.branches.name')} maxLength={120} autoComplete="off" />
      <TextField control={control} name="address" label={t('owner.branches.address')} required={false} maxLength={255} autoComplete="street-address" />
      <TextField control={control} name="city" label={t('owner.branches.city')} maxLength={100} autoComplete="address-level2" />
      <PhoneField control={control} name="phone" label={t('owner.branches.phone')} required={false} />
    </div>
  );
};

const toRequest = (v: BranchValues) => ({ name: v.name.trim(), city: v.city.trim(), address: optional(v.address), phone: optional(v.phone) });

export const BranchCreateSheet = () => {
  const { t } = useTranslation();
  const { message } = App.useApp();
  const queryClient = useQueryClient();
  const sheet = useSheetClose(LIST);
  const { handle, dialog } = useOwnerErrors();
  const schema = useBranchSchema();
  const form = useForm<BranchValues>({ resolver: zodResolver(schema), defaultValues: { name: '', address: '', city: '', phone: '' } });
  const create = useMutation({
    mutationFn: (v: BranchValues) => ownerApi.createBranch(toRequest(v)),
    onSuccess: (branch) => {
      void queryClient.invalidateQueries({ queryKey: ownerKeys.branches });
      void queryClient.invalidateQueries({ queryKey: ownerKeys.subscription });
      void message.success(t('owner.branches.created', { name: branch.name }));
      sheet.closeAfterSave();
    },
    // PLAN_LIMIT_REACHED carries a `branches` field error that no form field shows: it gets the dialog
    onError: (error) => (toApiError(error).code === 'PLAN_LIMIT_REACHED' ? handle(error) : applyServerErrors(error, form.setError)),
  });
  return (
    <ResponsiveSheet
      title={t('owner.branches.add')}
      onClose={sheet.close}
      dirty={form.formState.isDirty && !sheet.saved}
      footer={
        <>
          <Button size="large" onClick={sheet.close}>
            {t('common.cancel')}
          </Button>
          <Button type="primary" size="large" loading={create.isPending} onClick={form.handleSubmit((v) => create.mutate(v))}>
            {t('owner.branches.add')}
          </Button>
        </>
      }
    >
      <form onSubmit={form.handleSubmit((v) => create.mutate(v))} noValidate>
        <BranchFields control={form.control} />
        <button type="submit" hidden />
      </form>
      {dialog}
    </ResponsiveSheet>
  );
};

export const BranchDetail = () => {
  const { id = '' } = useParams();
  const { t } = useTranslation();
  const { message } = App.useApp();
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const query = useQuery({ queryKey: ownerKeys.branch(id), queryFn: () => ownerApi.branch(id) });
  const { handle, dialog } = useOwnerErrors(() => void query.refetch());
  const [confirmOpen, setConfirmOpen] = useState(false);

  const onSaved = (branch: Branch) => {
    queryClient.setQueryData(ownerKeys.branch(id), branch);
    void queryClient.invalidateQueries({ queryKey: ownerKeys.branches });
  };
  const status = useMutation({
    mutationFn: (next: 'ACTIVE' | 'INACTIVE') => ownerApi.branchStatus(id, { status: next }),
    onSuccess: (branch) => {
      onSaved(branch);
      void queryClient.invalidateQueries({ queryKey: ownerKeys.subscription });
      setConfirmOpen(false);
      void message.success(t(branch.status === 'ACTIVE' ? 'owner.branches.activated' : 'owner.branches.deactivated', { name: branch.name }));
    },
    onError: (error) => {
      setConfirmOpen(false);
      handle(error);
    },
  });
  const features = usePlanFeatures();
  const settings = useMutation({
    mutationFn: (attendanceEnabled: boolean) => ownerApi.branchSettings(id, { attendanceEnabled }),
    onSuccess: (branch) => {
      onSaved(branch);
      void message.success(t('owner.branches.settingsSaved'));
    },
    onError: handle,
  });

  if (query.isLoading) return <PageSkeleton variant="detail" />;
  if (query.error || !query.data) return <QueryError error={query.error} onRetry={() => void query.refetch()} />;
  const branch = query.data;
  const active = branch.status === 'ACTIVE';

  return (
    <div className="pp-page pp-detail">
      <PageHeader
        title={branch.name ?? ''}
        back={LIST}
        subtitle={
          <span className="pp-inline-meta">
            <span>{branch.branchCode}</span>
            <StatusTag status={branch.status ?? ''} />
          </span>
        }
        actions={
          <Button size="large" onClick={() => navigate('edit')}>
            {t('common.edit')}
          </Button>
        }
      />
      <div className="pp-detail__columns">
        <div className="pp-detail__main">
          <Section title={t('owner.branches.contact')} id="pp-branch-contact">
            <Kv
              items={[
                [t('owner.branches.address'), branch.address || '-'],
                [t('owner.branches.city'), branch.city],
                [t('owner.branches.phone'), branch.phone ? <a href={`tel:+91${branch.phone}`}>{branch.phone}</a> : '-'],
                [t('owner.common.created'), formatDate(branch.createdAt)],
              ]}
            />
          </Section>
          <Section title={t('owner.branches.qrTitle')} id="pp-branch-qr">
            <QrPreview branchId={id} name={branch.name ?? ''} />
            <div className="pp-button-row">
              <DownloadButton url={`/manage/branches/${id}/qr`} fileName={`pulseport-${fileCode(branch)}-qr.png`} label={t('owner.branches.downloadQr')} />
              <DownloadButton
                url={`/manage/branches/${id}/qr-poster`}
                fileName={`pulseport-${fileCode(branch)}-poster.pdf`}
                label={t('owner.branches.downloadPoster')}
                type="primary"
              />
            </div>
            <p className="pp-field__hint">{t('owner.branches.printTip')}</p>
            {features.has('SELF_CHECK_IN') && (
              <div className="pp-checkin-qr">
                <h3 className="pp-section__title">{t('owner.branches.checkInTitle')}</h3>
                <p className="pp-field__hint">{t('owner.branches.checkInHint')}</p>
                <div className="pp-button-row">
                  <DownloadButton url={`/manage/branches/${id}/checkin-qr`} fileName={`pulseport-${fileCode(branch)}-check-in-qr.png`} label={t('owner.branches.checkInQr')} />
                  <DownloadButton url={`/manage/branches/${id}/checkin-poster`} fileName={`pulseport-${fileCode(branch)}-check-in-poster.pdf`} label={t('owner.branches.checkInPoster')} />
                </div>
              </div>
            )}
          </Section>
        </div>
        <div className="pp-detail__side">
          <Section title={t('owner.branches.settings')} id="pp-branch-settings">
            <label className="pp-switch-row">
              <span className="pp-switch-row__text">
                <span>{t('owner.branches.attendance')}</span>
                <span className="pp-field__hint">{t('owner.branches.attendanceHint')}</span>
              </span>
              <Switch checked={!!branch.attendanceEnabled} loading={settings.isPending} onChange={(v) => settings.mutate(v)} />
            </label>
          </Section>
          <Section title={t('owner.common.dangerZone')} id="pp-branch-danger">
            <div className="pp-surface pp-danger-zone pp-form-stack">
              {active ? (
                <>
                  <p className="pp-muted">{t('owner.branches.deactivateHelp')}</p>
                  <Button danger size="large" onClick={() => setConfirmOpen(true)}>
                    {t('owner.branches.deactivate')}
                  </Button>
                </>
              ) : (
                <>
                  <p className="pp-muted">{t('owner.branches.activateHelp')}</p>
                  <Button size="large" loading={status.isPending} onClick={() => status.mutate('ACTIVE')}>
                    {t('owner.branches.activate')}
                  </Button>
                </>
              )}
            </div>
          </Section>
        </div>
      </div>
      <ConfirmDangerModal
        open={confirmOpen}
        title={t('owner.branches.deactivateTitle', { name: branch.name })}
        consequences={[t('owner.branches.deactivateConsequence', { name: branch.name })]}
        confirmText={t('owner.branches.deactivate')}
        loading={status.isPending}
        onConfirm={() => status.mutate('INACTIVE')}
        onCancel={() => setConfirmOpen(false)}
      />
      {dialog}
      <Outlet />
    </div>
  );
};

/** QR preview from the same endpoint as the PNG download (QRPosterPreview, Design.md 7.1). */
const QrPreview = ({ branchId, name }: { branchId: string; name: string }) => {
  const { t } = useTranslation();
  const qr = useQuery({
    queryKey: ['owner', 'branch-qr', branchId],
    queryFn: async () => (await apiClient.get<Blob>(`/manage/branches/${branchId}/qr`, { responseType: 'blob' })).data,
    staleTime: Infinity,
  });
  const [src, setSrc] = useState<string>();
  useEffect(() => {
    if (!qr.data || typeof URL.createObjectURL !== 'function') return;
    const url = URL.createObjectURL(qr.data);
    setSrc(url);
    return () => URL.revokeObjectURL(url);
  }, [qr.data]);
  return (
    <div className="pp-qr-preview">
      {src ? (
        <img src={src} alt={t('owner.branches.qrAlt', { name })} width={176} height={176} />
      ) : qr.isError ? (
        <span className="pp-muted">{t('owner.branches.qrError')}</span>
      ) : (
        <Skeleton.Image active />
      )}
    </div>
  );
};

export const BranchEditSheet = () => {
  const { id = '' } = useParams();
  const { t } = useTranslation();
  const { message } = App.useApp();
  const queryClient = useQueryClient();
  const sheet = useSheetClose(`${LIST}/${id}`);
  const query = useQuery({ queryKey: ownerKeys.branch(id), queryFn: () => ownerApi.branch(id) });
  const schema = useBranchSchema();
  const form = useForm<BranchValues>({ resolver: zodResolver(schema), defaultValues: { name: '', address: '', city: '', phone: '' } });
  const { reset } = form;
  useEffect(() => {
    if (query.data) reset({ name: query.data.name ?? '', address: query.data.address ?? '', city: query.data.city ?? '', phone: query.data.phone ?? '' });
  }, [query.data, reset]);
  const save = useMutation({
    mutationFn: (v: BranchValues) => ownerApi.updateBranch(id, toRequest(v)),
    onSuccess: (branch) => {
      queryClient.setQueryData(ownerKeys.branch(id), branch);
      void queryClient.invalidateQueries({ queryKey: ownerKeys.branches });
      void message.success(t('owner.branches.saved'));
      sheet.closeAfterSave();
    },
    onError: (error) => applyServerErrors(error, form.setError),
  });
  return (
    <ResponsiveSheet
      title={t('owner.branches.editTitle')}
      onClose={sheet.close}
      dirty={form.formState.isDirty && !sheet.saved}
      footer={
        <>
          <Button size="large" onClick={sheet.close}>
            {t('common.cancel')}
          </Button>
          <Button type="primary" size="large" loading={save.isPending} disabled={!query.data} onClick={form.handleSubmit((v) => save.mutate(v))}>
            {t('owner.branches.save')}
          </Button>
        </>
      }
    >
      {query.isLoading ? (
        <PageSkeleton variant="form" />
      ) : query.error ? (
        <QueryError error={query.error} onRetry={() => void query.refetch()} />
      ) : (
        <form onSubmit={form.handleSubmit((v) => save.mutate(v))} noValidate>
          <BranchFields control={form.control} />
          <button type="submit" hidden />
        </form>
      )}
    </ResponsiveSheet>
  );
};
