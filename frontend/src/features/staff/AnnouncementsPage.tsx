import { useState } from 'react';
import { Outlet, useNavigate } from 'react-router-dom';
import { App, Button, type TableColumnsType } from 'antd';
import { DeleteOutlined } from '@ant-design/icons';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { z } from 'zod';
import dayjs from 'dayjs';
import type { TFunction } from 'i18next';
import { useTranslation } from 'react-i18next';
import { http, type Page } from '../../api/http';
import { toApiError } from '../../api/errors';
import { ListCard, PageHeader } from '../../components/ui/Page';
import { DataTable, useIsCompact, usePagedQuery } from '../../components/ui/data';
import { ConfirmDangerModal, ResponsiveSheet, StickyActionBar } from '../../components/ui/controls';
import { applyServerErrors, DateField, SelectField, TextAreaField, TextField } from '../../components/form/form';
import { StatusTag } from '../../components/StatusTag';
import { useUrlState } from '../../hooks/useUrlState';
import { formatDate, formatDateTime, isoToday } from '../../utils/format';
import { addDays, invalidateStaff, staffKeys, useOwnerBranches, useStaff, type Announcement } from './api';
import { BranchScope } from './components';
import './staff.css';

/** Who an announcement reaches: the whole gym (no branchId) or one branch. */
const useAudience = () => {
  const { t } = useTranslation();
  const { isOwner } = useStaff();
  const branches = useOwnerBranches(isOwner);
  return (a: Announcement) =>
    a.branchId == null
      ? t('staff.announcements.allBranches')
      : isOwner
        ? (branches.data?.items.find((b) => b.id === a.branchId)?.name ?? t('staff.announcements.oneBranch'))
        : t('staff.announcements.yourBranch');
};

/** Announcements to members (Design.md 13.2.14): newest first, expired ones muted. */
export const AnnouncementsPage = () => {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const { message } = App.useApp();
  const client = useQueryClient();
  const { isOwner } = useStaff();
  const compact = useIsCompact();
  const audience = useAudience();
  const { values, page, set } = useUrlState(['branchId'] as const);
  const [deleting, setDeleting] = useState<Announcement | null>(null);

  const query = usePagedQuery({
    queryKey: staffKeys.announcements(values.branchId),
    fetchPage: (p) => http.get<Page<Announcement>>('/manage/announcements', { branchId: values.branchId, page: p }),
    page,
    accumulate: compact,
  });

  const remove = useMutation({
    mutationFn: (id: number) => http.delete(`/manage/announcements/${id}`),
    onSuccess: () => {
      void message.success(t('staff.announcements.deleted'), 2.5);
      setDeleting(null);
      invalidateStaff(client);
    },
    onError: (error) => {
      setDeleting(null);
      void message.error(toApiError(error).message ?? t('errors.generic'), 5);
      invalidateStaff(client);
    },
  });

  // A Branch Admin cannot delete a gym-wide announcement (403), so the action is hidden
  const canDelete = (a: Announcement) => isOwner || a.branchId != null;
  const deleteButton = (a: Announcement) =>
    canDelete(a) && (
      <Button
        type="text"
        danger
        className="pp-icon-btn"
        icon={<DeleteOutlined />}
        aria-label={t('staff.announcements.deleteNamed', { title: a.title })}
        onClick={(e) => {
          e.stopPropagation();
          setDeleting(a);
        }}
      />
    );
  const status = (a: Announcement) => <StatusTag status={a.active ? 'ACTIVE' : 'EXPIRED'} />;
  const until = (a: Announcement) =>
    a.active ? t('staff.announcements.until', { date: formatDate(a.expiresAt) }) : t('staff.announcements.ended', { date: formatDate(a.expiresAt) });

  const columns: TableColumnsType<Announcement> = [
    {
      title: t('staff.announcements.titleLabel'),
      dataIndex: 'title',
      render: (_, a) => (
        <div className="pp-staff-announcement">
          <strong>{a.title}</strong>
          <span className="pp-staff-caption">{a.message}</span>
        </div>
      ),
    },
    { title: t('staff.announcements.audience'), key: 'audience', render: (_, a) => audience(a) },
    { title: t('staff.announcements.posted'), dataIndex: 'createdAt', render: (v: string) => formatDateTime(v) },
    { title: t('staff.announcements.expires'), dataIndex: 'expiresAt', render: (v: string) => formatDate(v) },
    { title: t('staff.announcements.status'), key: 'status', render: (_, a) => status(a) },
    { title: <span className="pp-visually-hidden">{t('staff.announcements.actions')}</span>, key: 'delete', render: (_, a) => deleteButton(a) },
  ];

  const add = () => navigate('new');

  return (
    <div className="pp-page">
      <PageHeader
        title={t('staff.announcements.title')}
        subtitle={t('staff.announcements.subtitle')}
        actions={!compact && <Button type="primary" onClick={add}>{t('staff.announcements.add')}</Button>}
      />
      <BranchScope />
      <DataTable<Announcement>
        columns={columns}
        rowKey="id"
        query={query}
        page={page}
        onPageChange={(p) => set({ page: p })}
        caption={t('staff.announcements.title')}
        empty={{ title: t('staff.announcements.empty'), description: t('staff.announcements.emptyHint') }}
        mobileRender={(a) => (
          <ListCard
            title={<span title={a.title}>{a.title}</span>}
            status={status(a)}
            meta={<span className="pp-staff-clamp">{a.message}</span>}
            keyValue={`${audience(a)} · ${until(a)}`}
            actions={deleteButton(a)}
          />
        )}
      />
      {compact && (
        <StickyActionBar>
          <Button type="primary" size="large" onClick={add}>
            {t('staff.announcements.add')}
          </Button>
        </StickyActionBar>
      )}
      <ConfirmDangerModal
        open={!!deleting}
        title={t('staff.announcements.deleteTitle', { title: deleting?.title })}
        consequences={[t('staff.announcements.deleteBody')]}
        confirmText={t('staff.announcements.delete')}
        loading={remove.isPending}
        onConfirm={() => deleting?.id && remove.mutate(deleting.id)}
        onCancel={() => setDeleting(null)}
      />
      <Outlet />
    </div>
  );
};

const schema = (t: TFunction) =>
  z.object({
    title: z.string().trim().min(1, t('form.required')).max(120, t('staff.announcements.maxChars', { count: 120 })),
    message: z.string().trim().min(1, t('form.required')).max(2000, t('staff.announcements.maxChars', { count: 2000 })),
    branchId: z.string(),
    expiresOn: z.string().nullable(),
  });
type Values = z.infer<ReturnType<typeof schema>>;

/** Post sheet over the list (route `new`): owner picks the whole gym or one branch. */
export const AnnouncementCreateSheet = () => {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const { message } = App.useApp();
  const client = useQueryClient();
  const { isOwner, base } = useStaff();
  const branches = useOwnerBranches(isOwner);
  const close = () => navigate(`${base}/announcements`);
  const form = useForm<Values>({ resolver: zodResolver(schema(t)), defaultValues: { title: '', message: '', branchId: '', expiresOn: null } });
  const today = isoToday();

  const post = useMutation({
    mutationFn: (v: Values) =>
      http.post<Announcement>('/manage/announcements', {
        title: v.title,
        message: v.message,
        branchId: v.branchId ? Number(v.branchId) : undefined,
        // The chosen day stays visible to the end of that day
        expiresAt: v.expiresOn ? dayjs(v.expiresOn).endOf('day').toISOString() : undefined,
      }),
    onSuccess: () => {
      void message.success(t('staff.announcements.postedToast'), 2.5);
      invalidateStaff(client);
      form.reset(form.getValues());
      close();
    },
    onError: (error) => applyServerErrors(error, form.setError, { fieldMap: { expiresAt: 'expiresOn' } }),
  });
  const submit = form.handleSubmit((v) => post.mutate(v));

  return (
    <ResponsiveSheet
      title={t('staff.announcements.newTitle')}
      onClose={close}
      dirty={form.formState.isDirty && !post.isSuccess}
      footer={
        <Button type="primary" size="large" loading={post.isPending} onClick={submit}>
          {t('staff.announcements.post')}
        </Button>
      }
    >
      <form className="pp-form-stack" onSubmit={submit} noValidate>
        <TextField control={form.control} name="title" label={t('staff.announcements.titleLabel')} maxLength={120} autoFocus />
        <TextAreaField control={form.control} name="message" label={t('staff.announcements.message')} maxLength={2000} />
        {isOwner && (
          <SelectField
            control={form.control}
            name="branchId"
            label={t('staff.announcements.audience')}
            loading={branches.isLoading}
            options={[
              { value: '', label: t('staff.announcements.allBranches') },
              ...(branches.data?.items ?? []).filter((b) => b.status === 'ACTIVE').map((b) => ({ value: String(b.id), label: b.name ?? '' })),
            ]}
          />
        )}
        <DateField
          control={form.control}
          name="expiresOn"
          label={t('staff.announcements.expires')}
          hint={t('staff.announcements.expiresHint')}
          required={false}
          minDate={today}
          maxDate={addDays(today, 90)}
        />
        <p className="pp-staff-caption">{isOwner ? t('staff.announcements.notifyOwner') : t('staff.announcements.notifyBranch')}</p>
        <button type="submit" hidden />
      </form>
    </ResponsiveSheet>
  );
};
