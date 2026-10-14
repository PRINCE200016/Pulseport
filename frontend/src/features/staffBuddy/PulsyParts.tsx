import type { ReactNode } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { Button, Skeleton } from 'antd';
import { CommentOutlined, CopyOutlined } from '@ant-design/icons';
import { useTranslation } from 'react-i18next';
import { toast } from '../../app/navigation';
import { useAuthStore } from '../../store/authStore';
import { formatNumber } from '../../utils/format';
import { actionRoute, useStaffBrief, type StaffActionItem, type StaffDraft } from './api';
import './staffBuddy.css';

type StaffRole = 'PLATFORM_ADMIN' | 'GYM_OWNER' | 'BRANCH_ADMIN';

export const useStaffRole = () => useAuthStore((s) => s.user?.role) as StaffRole;

/** Where the Pulsy page lives for the signed-in role. */
export const pulsyPath = (role: StaffRole) => (role === 'PLATFORM_ADMIN' ? '/platform/pulsy' : role === 'GYM_OWNER' ? '/owner/pulsy' : '/branch/pulsy');

export const PulsyMark = () => (
  <span className="pp-pulsy-mark" aria-hidden="true">
    <CommentOutlined />
  </span>
);

/** Buttons that open the screens Pulsy pointed to; counts show how many records wait there. */
export const PulsyActions = ({ actions }: { actions?: StaffActionItem[] }) => {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const role = useStaffRole();
  if (!actions?.length) return null;
  return (
    <div className="pp-pulsy-actions">
      {actions.map(({ action, count }) =>
        action ? (
          <Button key={action} onClick={() => navigate(actionRoute(action, role))}>
            {t(`pulsy.actions.${action}`)}
            {count != null && count > 0 && <span className="pp-pulsy-count">{formatNumber(count)}</span>}
          </Button>
        ) : null,
      )}
    </div>
  );
};

/** One chat message; Pulsy's side can carry action buttons and a draft. */
export const PulsyBubble = ({ from, children }: { from: 'STAFF' | 'BUDDY'; children: ReactNode }) => (
  <div className={`pp-pulsy-row pp-pulsy-row--${from === 'STAFF' ? 'staff' : 'buddy'}`}>
    {from === 'BUDDY' && <PulsyMark />}
    <div className="pp-pulsy-bubble">{children}</div>
  </div>
);

/** A draft Pulsy wrote: staff copy it, or open the New announcement form with it filled in. Pulsy never posts. */
export const PulsyDraft = ({ draft }: { draft: StaffDraft }) => {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const role = useStaffRole();
  const copy = async () => {
    try {
      await navigator.clipboard.writeText([draft.title, draft.text].filter(Boolean).join('\n\n'));
      toast.success(t('pulsy.draft.copied'));
    } catch {
      toast.error(t('pulsy.draft.copyFailed'));
    }
  };
  const announcement = draft.kind === 'ANNOUNCEMENT';
  return (
    <section className="pp-pulsy-draft" aria-label={t(announcement ? 'pulsy.draft.announcement' : 'pulsy.draft.reminder')}>
      <p className="pp-pulsy-draft__label">{t(announcement ? 'pulsy.draft.announcement' : 'pulsy.draft.reminder')}</p>
      {draft.title && <p className="pp-pulsy-draft__title">{draft.title}</p>}
      <p className="pp-pulsy-draft__text">{draft.text}</p>
      <div className="pp-pulsy-actions">
        {announcement && role !== 'PLATFORM_ADMIN' && (
          <Button type="primary" onClick={() => navigate(actionRoute('NEW_ANNOUNCEMENT', role), { state: { draft } })}>
            {t('pulsy.draft.use')}
          </Button>
        )}
        <Button icon={<CopyOutlined />} onClick={() => void copy()}>
          {t('pulsy.draft.copy')}
        </Button>
      </div>
    </section>
  );
};

/** Pulsy's brief on the staff dashboards: what needs attention today, from templates (no AI). */
export const PulsyBriefCard = ({ branchId }: { branchId?: string }) => {
  const { t } = useTranslation();
  const role = useStaffRole();
  const brief = useStaffBrief(branchId);
  if (brief.error) return null; // the dashboard below still has every figure
  return (
    <section className="pp-pulsy-brief" aria-labelledby="pp-pulsy-brief-title">
      <div className="pp-pulsy-brief__head">
        <PulsyMark />
        <h2 id="pp-pulsy-brief-title" className="pp-pulsy-brief__title">
          {t('pulsy.brief.title')}
        </h2>
      </div>
      {brief.isLoading || !brief.data ? (
        <Skeleton active title={false} paragraph={{ rows: 2 }} />
      ) : (
        <>
          <p className="pp-pulsy-brief__text">{brief.data.text}</p>
          <PulsyActions actions={brief.data.actions} />
        </>
      )}
      <Link to={pulsyPath(role)} className="pp-pulsy-brief__ask">
        {t('pulsy.brief.ask')}
      </Link>
    </section>
  );
};
