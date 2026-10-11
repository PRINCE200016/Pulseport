import { useEffect, useMemo } from 'react';
import { useNavigate } from 'react-router-dom';
import { Input } from 'antd';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { z } from 'zod';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import type { TFunction } from 'i18next';
import { http } from '../../../api/http';
import { toast } from '../../../app/navigation';
import { PageHeader, PageSkeleton } from '../../../components/ui/Page';
import { QueryError } from '../../../components/ui/state';
import { StickyActionBar } from '../../../components/ui/controls';
import { applyServerErrors, DateField, FieldShell, NumberField, SegmentedField, SelectField, TextField } from '../../../components/form/form';
import { isoToday } from '../../../utils/format';
import { meKeys, useProfile, type MeProfileDto } from '../api';
import { SaveButton } from '../components/SaveButton';
import { useLeaveGuard } from '../hooks';
import '../member.css';

const schema = (t: TFunction) =>
  z.object({
    fullName: z.string().trim().min(2, t('member.edit.nameLength')).max(120, t('member.edit.nameLength')),
    phone: z.string().regex(/^[6-9]\d{9}$/, t('form.invalidPhone')),
    gender: z.enum(['', 'MALE', 'FEMALE', 'OTHER']),
    dateOfBirth: z.string().nullable(),
    heightCm: z.number().min(50, t('member.edit.heightRange')).max(260, t('member.edit.heightRange')).nullable(),
    fitnessGoal: z.enum(['', 'WEIGHT_LOSS', 'MUSCLE_GAIN', 'FITNESS']),
    emergencyContact: z.string().regex(/^(\+?\d{7,14})?$/, t('member.edit.emergencyFormat')),
  });
type Values = z.infer<ReturnType<typeof schema>>;

const EditForm = ({ profile }: { profile: MeProfileDto }) => {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const client = useQueryClient();
  const resolver = useMemo(() => zodResolver(schema(t)), [t]);
  const form = useForm<Values>({
    resolver,
    defaultValues: {
      fullName: profile.fullName ?? '',
      phone: profile.phone ?? '',
      gender: profile.gender ?? '',
      dateOfBirth: profile.dateOfBirth ?? null,
      heightCm: profile.heightCm ?? null,
      fitnessGoal: profile.fitnessGoal ?? '',
      emergencyContact: profile.emergencyContact ?? '',
    },
  });
  const save = useMutation({
    mutationFn: (v: Values) =>
      http.put<MeProfileDto>('/me/profile', {
        fullName: v.fullName.trim(),
        phone: v.phone,
        gender: v.gender || null,
        dateOfBirth: v.dateOfBirth || null,
        heightCm: v.heightCm,
        fitnessGoal: v.fitnessGoal || null,
        emergencyContact: v.emergencyContact || null,
      }),
    onSuccess: (data, v) => {
      client.setQueryData(meKeys.profile, data);
      void client.invalidateQueries({ queryKey: meKeys.home });
      form.reset(v);
      toast.success(t('member.edit.saved'));
    },
    onError: (error) => applyServerErrors(error, form.setError),
  });
  useLeaveGuard(form.formState.isDirty && !save.isPending && !save.isSuccess);
  // after the render that clears the leave guard
  useEffect(() => {
    if (save.isSuccess) navigate('/app/me');
  }, [save.isSuccess, navigate]);

  return (
    <form className="pp-form-stack" noValidate onSubmit={form.handleSubmit((v) => save.mutate(v))}>
      <TextField control={form.control} name="fullName" label={t('member.edit.fullName')} autoComplete="name" />
      <TextField
        control={form.control}
        name="phone"
        label={t('member.edit.phone')}
        type="tel"
        inputMode="tel"
        autoComplete="tel-national"
        maxLength={10}
        spellCheck={false}
        prefix={<span className="pp-phone-prefix">+91</span>}
      />
      <FieldShell label={t('member.edit.email')} hint={t('member.edit.emailHint')}>
        {({ inputId, describedBy }) => <Input id={inputId} value={profile.email} readOnly aria-describedby={describedBy} spellCheck={false} />}
      </FieldShell>
      <SegmentedField
        control={form.control}
        name="gender"
        label={t('member.gender.label')}
        required={false}
        options={[
          { value: 'MALE', label: t('member.gender.MALE') },
          { value: 'FEMALE', label: t('member.gender.FEMALE') },
          { value: 'OTHER', label: t('member.gender.OTHER') },
        ]}
      />
      <DateField control={form.control} name="dateOfBirth" label={t('member.edit.dob')} required={false} maxDate={isoToday()} />
      <NumberField control={form.control} name="heightCm" label={t('member.edit.height')} required={false} min={50} max={260} step={0.5} decimal suffix="cm" />
      <SelectField
        control={form.control}
        name="fitnessGoal"
        label={t('member.edit.fitnessGoal')}
        required={false}
        options={[
          { value: 'WEIGHT_LOSS', label: t('member.fitnessGoal.WEIGHT_LOSS') },
          { value: 'MUSCLE_GAIN', label: t('member.fitnessGoal.MUSCLE_GAIN') },
          { value: 'FITNESS', label: t('member.fitnessGoal.FITNESS') },
        ]}
      />
      <TextField
        control={form.control}
        name="emergencyContact"
        label={t('member.edit.emergency')}
        hint={t('member.edit.emergencyHint')}
        required={false}
        type="tel"
        inputMode="tel"
        maxLength={15}
        spellCheck={false}
      />
      <StickyActionBar>
        <SaveButton htmlType="submit" label={t('member.edit.save')} loading={save.isPending} saved={false} />
      </StickyActionBar>
    </form>
  );
};

/** Personal details (Design.md 8.5): the sign-in email is shown but cannot change. */
export const EditProfilePage = () => {
  const { t } = useTranslation();
  const profile = useProfile();
  return (
    <div className="pp-member-page">
      <PageHeader title={t('member.edit.title')} back="/app/me" />
      {profile.isLoading ? (
        <PageSkeleton variant="form" />
      ) : profile.error || !profile.data ? (
        <QueryError error={profile.error} onRetry={() => void profile.refetch()} />
      ) : (
        <EditForm profile={profile.data} />
      )}
    </div>
  );
};

export default EditProfilePage;
