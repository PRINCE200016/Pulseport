import { Suspense, useEffect, useState } from 'react';
import { Link, Outlet, useLocation, useNavigate } from 'react-router-dom';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { z } from 'zod';
import dayjs from 'dayjs';
import { App, Button } from 'antd';
import { DeleteOutlined, PlusOutlined } from '@ant-design/icons';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import type { TFunction } from 'i18next';
import { http, type Page } from '../../api/http';
import { toApiError } from '../../api/errors';
import { EmptyState, PageHeader, PageSkeleton } from '../../components/ui/Page';
import { QueryError, useIsCompact } from '../../components/ui/data';
import { ConfirmDangerModal, ResponsiveSheet, StickyActionBar } from '../../components/ui/controls';
import { Stagger } from '../../components/motion/motion';
import { applyServerErrors, DateField, SelectField, TextAreaField, TextField } from '../../components/form/form';
import { useUrlState } from '../../hooks/useUrlState';
import { formatDay, isoToday } from '../../utils/format';
import { addDays, staffKeys, useOwnerBranches, useStaff, type Announcement } from './api';
import { BranchScope } from './components';
import './staff.css';

const GYM_WIDE = 'ALL';

/** Announcements to members (13.2.14): newest first, expired ones muted. Create is a route-backed sheet. */
export const AnnouncementsPage = () => {
  const { t } = useTranslation();
  const { isOwner } = useStaff();
  const compact = useIsCompact();
  const { message } = App.useApp();
  const client = useQueryClient();
  const navigate = useNavigate();
  const { values } = useUrlState(['branchId'] as const);
  const branchId = isOwner ? values.branchId : '';
  const branches = useOwnerBranches(isOwner);
  const [deleting, setDeleting] = useState<Announcement | null>(null);

  const query = useQuery({
    queryKey: staffKeys.announcements(branchId),
    queryFn: () => http.get<Page<Announcement>>('/manage/announcements', { branchId, size: 100 }),
  });
  const items = query.data?.items ?? [];

  const remove = useMutation({
    mutationFn: (id: number) => http.delete(`/manage/announcements/${id}`),
    onSuccess: () => {
      void message.success(t('staff.announcements.deleted'), 2.5);
      setDeleting(null);
      void client.invalidateQueries({ queryKey: ['staff', 'announcements'] });
    },
    onError: (error) => {
      setDeleting(null);
      void message.error(toApiError(error).message ?? t('errors.generic'), 5);
      void client.invalidateQueries({ queryKey: ['staff', 'announcements'] });
    },
  });

  const target = (a: Announcement) =>
    a.branchId == null
      ? t('staff.announcements.gymWide')
      : isOwner
        ? branches.data?.items.find((b) => b.id === a.branchId)?.name ?? ''
        : t('staff.announcements.yourBranch');
  // Branch admins read gym-wide announcements but cannot delete them (403)
  const canDelete = (a: Announcement) => isOwner || a.branchId != null;
  const newButton = (
    <Button type="primary" size="large" icon={<PlusOutlined />} onClick={() => navigate('new')}>
      {t('staff.announcements.new')}
    </Button>
  );

  return (
    <div className="pp-page">
      <PageHeader title={t('staff.announcements.title')} actions={compact ? undefined : newButton} />
      <BranchScope />
      {query.isLoading ? (
        <PageSkeleton variant="list" />
      ) : query.error ? (
        <QueryError error={query.error} onRetry={() => void query.refetch()} />
      ) : !items.length ? (
        <EmptyState
          title={t('staff.announcements.empty')}
          description={t('staff.announcements.emptyHint')}
          action={
            <Link className="pp-button-link pp-pressable" to="new">
              {t('staff.announcements.new')}
            </Link>
          }
        />
      ) : (
        <Stagger as="ul" className="pp-staff-grid">
          {items.map((a) => (
            <article
              key={a.id}
              className={`pp-surface pp-staff-card${a.active ? '' : ' pp-staff-card--muted'}`}
              aria-labelledby={`pp-ann-${a.id}`}
            >
              <div className="pp-staff-card__top">
                <h2 id={`pp-ann-${a.id}`} className="pp-staff-card__title pp-announcement__title">
                  {a.title}
                </h2>
                {!a.active && <span className="pp-status-tag pp-status-tag--muted">{t('staff.announcements.expired')}</span>}
              </div>
              <p className="pp-announcement__message">{a.message}</p>
              <p className="pp-staff-card__meta">
                {[target(a), t('staff.announcements.posted', { date: formatDay(a.createdAt) })].filter(Boolean).join(' · ')}
              </p>
              <p className="pp-staff-card__meta">
                {t(a.active ? 'staff.announcements.expires' : 'staff.announcements.expiredOn', { date: formatDay(a.expiresAt) })}
              </p>
              {canDelete(a) && (
                <div className="pp-staff-card__actions">
                  <Button type="text" danger icon={<DeleteOutlined />} onClick={() => setDeleting(a)}>
                    {t('staff.announcements.delete')}
                  </Button>
                </div>
              )}
            </article>
          ))}
        </Stagger>
      )}
      {compact && <StickyActionBar>{newButton}</StickyActionBar>}
      <ConfirmDangerModal
        open={!!deleting}
        title={t('staff.announcements.deleteTitle', { title: deleting?.title })}
        consequences={[t('staff.announcements.deleteBody')]}
        confirmText={t('staff.announcements.delete')}
        loading={remove.isPending}
        onConfirm={() => deleting?.id && remove.mutate(deleting.id)}
        onCancel={() => setDeleting(null)}
      />
      <Suspense fallback={null}>
        <Outlet />
      </Suspense>
    </div>
  );
};

const schema = (t: TFunction) =>
  z.object({
    title: z.string().trim().min(1, t('staff.announcements.titleRequired')).max(120),
    message: z.string().trim().min(1, t('staff.announcements.messageRequired')).max(2000),
    target: z.string(),
    expiresOn: z.string().nullable().optional(),
  });
type AnnouncementForm = z.infer<ReturnType<typeof schema>>;

/** .../announcements/new: owners choose a branch or every branch; branch admins post to their own branch. */
export const AnnouncementSheet = () => {
  const { t } = useTranslation();
  const { isOwner, base } = useStaff();
  const { message } = App.useApp();
  const client = useQueryClient();
  const navigate = useNavigate();
  // A Pulsy draft (M6.5) arrives in the navigation state; staff review it here and post it themselves
  const draft = (useLocation().state as { draft?: { title?: string; text?: string } } | null)?.draft;
  const { values } = useUrlState(['branchId'] as const);
  const branches = useOwnerBranches(isOwner);
  const close = () => navigate(`${base}/announcements${values.branchId && isOwner ? `?branchId=${values.branchId}` : ''}`);
  const today = isoToday();
  const { control, handleSubmit, setError, formState } = useForm<AnnouncementForm>({
    resolver: zodResolver(schema(t)),
    defaultValues: {
      title: draft?.title?.slice(0, 120) ?? '',
      message: draft?.text?.slice(0, 2000) ?? '',
      target: (isOwner && values.branchId) || GYM_WIDE,
      expiresOn: null,
    },
  });

  const save = useMutation({
    mutationFn: (v: AnnouncementForm) =>
      http.post<Announcement>('/manage/announcements', {
        title: v.title.trim(),
        message: v.message.trim(),
        branchId: isOwner && v.target !== GYM_WIDE ? Number(v.target) : undefined,
        // shortcut: end of the chosen day in the browser's time zone; the gym's zone is the same for Indian gyms
        expiresAt: v.expiresOn ? dayjs(v.expiresOn).endOf('day').toISOString() : undefined,
      }),
    onSuccess: () => {
      void message.success(t('staff.announcements.postedToast'), 2.5);
      void client.invalidateQueries({ queryKey: ['staff', 'announcements'] });
    },
    onError: (error) => {
      const apiError = applyServerErrors(error, setError, { toastOther: false });
      if (!apiError.fieldErrors.length) void message.error(apiError.message ?? t('errors.generic'), 5);
    },
  });
  // After the render that turns `dirty` off, so the unsaved-changes guard lets the sheet go
  useEffect(() => {
    if (save.isSuccess) close();
  }, [save.isSuccess]);

  const submit = handleSubmit((v) => save.mutate(v));
  return (
    <ResponsiveSheet
      title={t('staff.announcements.new')}
      onClose={close}
      dirty={formState.isDirty && !save.isSuccess}
      footer={
        <Button type="primary" size="large" loading={save.isPending} onClick={submit}>
          {t('staff.announcements.post')}
        </Button>
      }
    >
      <form className="pp-form-stack" onSubmit={submit} noValidate>
        <TextField control={control} name="title" label={t('staff.announcements.titleLabel')} required maxLength={120} />
        <TextAreaField control={control} name="message" label={t('staff.announcements.messageLabel')} required maxLength={2000} />
        {isOwner && (
          <SelectField
            control={control}
            name="target"
            label={t('staff.announcements.target')}
            loading={branches.isLoading}
            options={[
              { value: GYM_WIDE, label: t('staff.announcements.gymWide') },
              ...(branches.data?.items ?? []).filter((b) => b.status === 'ACTIVE').map((b) => ({ value: String(b.id), label: b.name ?? '' })),
            ]}
          />
        )}
        <DateField
          control={control}
          name="expiresOn"
          label={t('staff.announcements.expiresLabel')}
          required={false}
          hint={t('staff.announcements.expiresHint')}
          minDate={today}
          maxDate={addDays(today, 89)}
        />
        <p className="pp-staff-caption">{t('staff.announcements.notifyHint')}</p>
      </form>
    </ResponsiveSheet>
  );
};
