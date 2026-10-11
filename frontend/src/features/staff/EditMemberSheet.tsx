import { useNavigate, useParams } from 'react-router-dom';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { z } from 'zod';
import { App, Button } from 'antd';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { http, type Schemas } from '../../api/http';
import { ResponsiveSheet } from '../../components/ui/controls';
import { PageSkeleton } from '../../components/ui/Page';
import { applyServerErrors, DateField, SelectField, TextField } from '../../components/form/form';
import { isoToday } from '../../utils/format';
import { invalidateStaff, useMember, useStaff, type MemberDetail } from './api';
import './staff.css';

const makeSchema = (t: (key: string) => string) =>
  z.object({
    fullName: z.string().trim().min(2, t('staff.edit.nameLength')).max(120, t('staff.edit.nameLength')),
    phone: z.string().trim().regex(/^[6-9]\d{9}$/, t('form.invalidPhone')),
    gender: z.enum(['MALE', 'FEMALE', 'OTHER']).nullable().optional(),
    dateOfBirth: z.string().nullable().optional(),
    emergencyContact: z
      .string()
      .trim()
      .regex(/^(\+?\d{7,14})?$/, t('staff.edit.emergencyFormat'))
      .optional(),
  });
type EditValues = z.infer<ReturnType<typeof makeSchema>>;

/** .../members/:id/edit (Design.md 8.4): name, phone, gender, date of birth, emergency contact. */
export const EditMemberSheet = () => {
  const { t } = useTranslation();
  const { id = '' } = useParams();
  const navigate = useNavigate();
  const { base } = useStaff();
  const member = useMember(id);
  const close = () => navigate(`${base}/members/${id}`);
  return (
    <>{member.data ? <EditForm member={member.data} onClose={close} /> : <ResponsiveSheet title={t('staff.edit.title')} onClose={close}><PageSkeleton variant="form" /></ResponsiveSheet>}</>
  );
};

const EditForm = ({ member, onClose }: { member: MemberDetail; onClose: () => void }) => {
  const { t } = useTranslation();
  const { message } = App.useApp();
  const client = useQueryClient();
  const { control, handleSubmit, setError, formState } = useForm<EditValues>({
    resolver: zodResolver(makeSchema(t)),
    defaultValues: {
      fullName: member.fullName ?? '',
      phone: member.phone ?? '',
      gender: member.profile?.gender ?? null,
      dateOfBirth: member.profile?.dateOfBirth ?? null,
      emergencyContact: member.profile?.emergencyContact ?? '',
    },
  });
  const save = useMutation({
    mutationFn: (v: EditValues) =>
      http.put<MemberDetail>(`/manage/members/${member.id}`, {
        ...v,
        gender: v.gender ?? undefined,
        dateOfBirth: v.dateOfBirth ?? undefined,
        emergencyContact: v.emergencyContact || undefined,
      } satisfies Schemas['UpdateMemberRequest']),
    onSuccess: () => {
      void message.success(t('staff.edit.saved'), 2.5);
      invalidateStaff(client);
      onClose();
    },
    onError: (error) => applyServerErrors(error, setError),
  });
  const submit = handleSubmit((v) => save.mutate(v));

  return (
    <ResponsiveSheet
      title={t('staff.edit.title')}
      onClose={onClose}
      dirty={formState.isDirty && !save.isSuccess}
      footer={
        <Button type="primary" size="large" loading={save.isPending} onClick={submit}>
          {t('staff.edit.submit')}
        </Button>
      }
    >
      <form className="pp-form-stack" onSubmit={submit} noValidate>
        <p className="pp-muted">{t('staff.edit.emailFixed', { email: member.email })}</p>
        <TextField control={control} name="fullName" label={t('staff.edit.name')} autoComplete="off" maxLength={120} />
        <TextField control={control} name="phone" label={t('staff.members.phone')} type="tel" inputMode="numeric" autoComplete="off" spellCheck={false} maxLength={10} />
        <SelectField
          control={control}
          name="gender"
          label={t('staff.member.gender')}
          required={false}
          options={(['MALE', 'FEMALE', 'OTHER'] as const).map((g) => ({ value: g, label: t(`staff.gender.${g}`) }))}
        />
        <DateField control={control} name="dateOfBirth" label={t('staff.member.dob')} required={false} maxDate={isoToday()} />
        <TextField
          control={control}
          name="emergencyContact"
          label={t('staff.member.emergency')}
          required={false}
          type="tel"
          inputMode="tel"
          spellCheck={false}
          maxLength={15}
        />
      </form>
    </ResponsiveSheet>
  );
};
