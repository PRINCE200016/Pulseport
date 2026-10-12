import { useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { App, Select, type TableColumnsType } from 'antd';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { http, type Page } from '../../api/http';
import { toApiError } from '../../api/errors';
import { ListCard, PageHeader } from '../../components/ui/Page';
import { DataTable, useIsCompact, usePagedQuery } from '../../components/ui/data';
import { ReasonModal } from '../../components/ui/controls';
import { FieldShell } from '../../components/form/form';
import { useUrlState } from '../../hooks/useUrlState';
import { formatDateTime } from '../../utils/format';
import { invalidateStaff, staffKeys, useOwnerBranches, type MemberDetail, type Transfer, type TransferResult } from './api';
import { BranchScope } from './components';
import './staff.css';

/**
 * Owner-only move of a member to another branch (Design.md 7.1 ReasonModal, 13.2.15). Memberships
 * never move: when the current plan covers only the old branch, the owner is asked to assign a new
 * plan right away (newPlanRequired).
 */
export const TransferDialog = ({ member, open, onClose }: { member: MemberDetail; open: boolean; onClose: () => void }) => {
  const { t } = useTranslation();
  const { message, modal } = App.useApp();
  const navigate = useNavigate();
  const client = useQueryClient();
  const branches = useOwnerBranches(open);
  const [toBranchId, setToBranchId] = useState<number | undefined>();
  const [fieldError, setFieldError] = useState<string | undefined>();
  useEffect(() => {
    setToBranchId(undefined);
    setFieldError(undefined);
  }, [open]);

  const targets = (branches.data?.items ?? []).filter((b) => b.status === 'ACTIVE' && b.id !== member.branchId);

  const transfer = useMutation({
    mutationFn: (reason: string) => http.post<TransferResult>(`/owner/members/${member.id}/transfer`, { toBranchId, reason }),
    onSuccess: (result) => {
      const to = result.transfer?.toBranchName;
      invalidateStaff(client);
      onClose();
      if (!result.newPlanRequired) return void message.success(t('staff.transfer.done', { name: member.fullName, branch: to }), 2.5);
      modal.confirm({
        title: t('staff.transfer.newPlanTitle'),
        content: t('staff.transfer.newPlanBody', { name: member.fullName, plan: result.currentPlanName ?? '', branch: to }),
        okText: t('staff.transfer.assignPlan'),
        cancelText: t('staff.transfer.later'),
        onOk: () => navigate('renew'),
      });
    },
    onError: (error) => {
      const apiError = toApiError(error);
      const branchError = apiError.fieldErrors.find((f) => f.field === 'toBranchId');
      if (branchError) return setFieldError(branchError.message);
      void message.error(apiError.message ?? t('errors.generic'), 5);
    },
  });

  return (
    <ReasonModal
      open={open}
      title={t('staff.transfer.title', { name: member.fullName })}
      description={t('staff.transfer.description', { branch: member.branchName })}
      actionLabel={t('staff.transfer.submit')}
      minLength={1}
      maxLength={500}
      danger={false}
      ready={!!toBranchId}
      loading={transfer.isPending}
      onSubmit={(reason) => transfer.mutate(reason)}
      onCancel={onClose}
    >
      <FieldShell label={t('staff.transfer.toBranch')} error={fieldError} hint={targets.length || branches.isLoading ? undefined : t('staff.transfer.noTargets')}>
        {({ inputId, describedBy, invalid }) => (
          <Select
            id={inputId}
            value={toBranchId}
            onChange={(v: number) => {
              setToBranchId(v);
              setFieldError(undefined);
            }}
            loading={branches.isLoading}
            placeholder={t('staff.transfer.choose')}
            options={targets.map((b) => ({ value: b.id!, label: b.name }))}
            status={invalid ? 'error' : undefined}
            aria-invalid={invalid}
            aria-describedby={describedBy}
          />
        )}
      </FieldShell>
    </ReasonModal>
  );
};

/** Owner transfer history (Design.md 13.2.15): ?branchId= matches either side, ?memberId= one member. */
export const TransfersPage = () => {
  const { t } = useTranslation();
  const compact = useIsCompact();
  const { values, page, set } = useUrlState(['branchId', 'memberId'] as const);
  const query = usePagedQuery({
    queryKey: staffKeys.transfers(values),
    fetchPage: (p) => http.get<Page<Transfer>>('/owner/transfers', { ...values, page: p, sort: 'transferredAt,desc' }),
    page,
    accumulate: compact,
  });
  const route = (r: Transfer) => t('staff.transfers.route', { from: r.fromBranchName, to: r.toBranchName });
  const member = (r: Transfer) => (
    <Link to={`/owner/members/${r.memberId}`} title={r.memberName}>
      {r.memberName}
    </Link>
  );

  const columns: TableColumnsType<Transfer> = [
    { title: t('staff.transfers.date'), dataIndex: 'transferredAt', render: (v: string) => formatDateTime(v) },
    { title: t('staff.members.name'), key: 'member', render: (_, r) => <span className="pp-staff-inline">{member(r)} <span className="pp-muted">{r.memberCode}</span></span> },
    { title: t('staff.transfers.branches'), key: 'route', render: (_, r) => route(r) },
    { title: t('staff.transfers.reason'), dataIndex: 'reason', ellipsis: true },
    { title: t('staff.transfers.by'), dataIndex: 'transferredByName' },
  ];

  return (
    <div className="pp-page">
      <PageHeader title={t('staff.transfers.title')} subtitle={values.memberId ? t('staff.transfers.oneMember') : undefined} />
      <BranchScope />
      <DataTable<Transfer>
        columns={columns}
        rowKey="id"
        query={query}
        page={page}
        onPageChange={(p) => set({ page: p })}
        caption={t('staff.transfers.title')}
        empty={{ title: t('staff.transfers.empty'), description: t('staff.transfers.emptyHint') }}
        mobileRender={(r) => (
          <ListCard
            to={`/owner/members/${r.memberId}`}
            title={<span title={r.memberName}>{r.memberName}</span>}
            meta={route(r)}
            keyValue={`${formatDateTime(r.transferredAt)} · ${r.reason}`}
          />
        )}
      />
    </div>
  );
};
