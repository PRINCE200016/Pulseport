import { useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { z } from 'zod';
import { App, Button } from 'antd';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import type { TFunction } from 'i18next';
import { http } from '../../api/http';
import { ResponsiveSheet } from '../../components/ui/controls';
import { PageSkeleton } from '../../components/ui/Page';
import { QueryError } from '../../components/ui/data';
import { applyServerErrors, SelectField, TextAreaField } from '../../components/form/form';
import { invalidateStaff, useMember, useOwnerBranches, type TransferResult } from './api';
import './staff.css';

const schema = (t: TFunction) =>
  z.object({
    toBranchId: z.number({ required_error: t('staff.transfer.branchRequired'), invalid_type_error: t('staff.transfer.branchRequired') }),
    reason: z.string().trim().min(1, t('staff.transfer.reasonRequired')).max(500),
  });
type TransferForm = z.infer<ReturnType<typeof schema>>;

/**
 * /owner/members/:id/transfer (13.2.15): move a member to another active branch. Memberships do not
 * move; when the plan covers only the old branch the owner is sent to record a new one.
 */
export const TransferSheet = () => {
  const { t } = useTranslation();
  const { id = '' } = useParams();
  const navigate = useNavigate();
  const { message } = App.useApp();
  const client = useQueryClient();
  const member = useMember(id);
  const branches = useOwnerBranches(true);
  const [result, setResult] = useState<TransferResult | null>(null);
  const close = () => navigate(`/owner/members/${id}`);
  const { control, handleSubmit, setError, formState } = useForm<TransferForm>({
    resolver: zodResolver(schema(t)),
    defaultValues: { reason: '' },
  });

  const targets = (branches.data?.items ?? []).filter((b) => b.status === 'ACTIVE' && b.id !== member.data?.branchId);

  const save = useMutation({
    mutationFn: (v: TransferForm) => http.post<TransferResult>(`/owner/members/${id}/transfer`, { toBranchId: v.toBranchId, reason: v.reason.trim() }),
    onSuccess: (r) => {
      invalidateStaff(client);
      void client.invalidateQueries({ queryKey: ['owner', 'transfers'] });
      const done = t('staff.transfer.done', { name: r.transfer?.memberName, branch: r.transfer?.toBranchName });
      if (r.newPlanRequired) setResult(r);
      else {
        void message.success(done, 2.5);
        close();
      }
    },
    onError: (error) => {
      const apiError = applyServerErrors(error, setError, { toastOther: false });
      if (!apiError.fieldErrors.length) void message.error(apiError.message ?? t('errors.generic'), 5);
    },
  });

  const submit = handleSubmit((v) => save.mutate(v));
  const m = member.data;

  if (result) {
    const tr = result.transfer;
    return (
      <ResponsiveSheet
        title={t('staff.transfer.doneTitle')}
        onClose={close}
        footer={
          <>
            <Button size="large" onClick={close}>
              {t('common.close')}
            </Button>
            <Link className="pp-button-link pp-pressable" to={`/owner/members/${id}/renew`} replace>
              {t('staff.renew.submit')}
            </Link>
          </>
        }
      >
        <div className="pp-form-stack">
          <p role="status">{t('staff.transfer.done', { name: tr?.memberName, branch: tr?.toBranchName })}</p>
          <p className="pp-transfer-plan" role="alert">
            {t('staff.transfer.newPlan', { plan: result.currentPlanName, branch: tr?.fromBranchName, newBranch: tr?.toBranchName })}
          </p>
          <p className="pp-staff-caption">{t('staff.transfer.signedOut')}</p>
        </div>
      </ResponsiveSheet>
    );
  }

  return (
    <ResponsiveSheet
      title={m ? t('staff.transfer.titleFor', { name: m.fullName }) : t('staff.transfer.title')}
      onClose={close}
      dirty={formState.isDirty && !save.isSuccess}
      footer={
        <Button type="primary" size="large" loading={save.isPending} disabled={!m || !targets.length} onClick={submit}>
          {t('staff.transfer.submit')}
        </Button>
      }
    >
      {member.isLoading ? (
        <PageSkeleton variant="form" />
      ) : member.error || !m ? (
        <QueryError error={member.error} onRetry={() => void member.refetch()} />
      ) : (
        <form className="pp-form-stack" onSubmit={submit} noValidate>
          <p className="pp-muted">{t('staff.transfer.from', { branch: m.branchName })}</p>
          <SelectField
            control={control}
            name="toBranchId"
            label={t('staff.transfer.to')}
            required
            loading={branches.isLoading}
            placeholder={t('staff.transfer.toPlaceholder')}
            hint={branches.isSuccess && !targets.length ? t('staff.transfer.noTargets') : undefined}
            options={targets.map((b) => ({ value: b.id!, label: b.name ?? '' }))}
          />
          <TextAreaField control={control} name="reason" label={t('confirm.reason')} required maxLength={500} />
          <p className="pp-staff-caption">{t('staff.transfer.hint')}</p>
        </form>
      )}
    </ResponsiveSheet>
  );
};
