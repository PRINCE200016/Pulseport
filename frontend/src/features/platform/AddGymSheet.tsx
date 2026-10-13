import { useEffect, useMemo } from 'react';
import { useLocation, useNavigate } from 'react-router-dom';
import { Button } from 'antd';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { useTranslation } from 'react-i18next';
import { http, type Schemas } from '../../api/http';
import { toast } from '../../app/navigation';
import { ResponsiveSheet } from '../../components/ui/controls';
import { applyServerErrors } from '../../components/form/form';
import {
  GymRegistrationFields,
  gymRegistrationDefaults,
  gymRegistrationSchema,
  registrationBody,
  useSameAsGym,
  type GymRegistrationValues,
} from '../public/RegisterGymPage';
import { invalidatePlatform } from './api';
import './platform.css';

/**
 * /platform/gyms/new: the Platform Admin registers a gym for its owner. Same groups and rules as the
 * QR registration without the password; the gym waits for the usual approval and the owner gets a
 * set-password email.
 */
export const AddGymSheet = () => {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const { search } = useLocation();
  const client = useQueryClient();
  const close = () => navigate(`/platform/gyms${search}`);
  const schema = useMemo(() => gymRegistrationSchema(t, false), [t]);
  const { control, handleSubmit, setError, setValue, formState } = useForm<GymRegistrationValues>({
    resolver: zodResolver(schema),
    defaultValues: gymRegistrationDefaults,
  });
  const sameAsGym = useSameAsGym(control, setValue, formState.isSubmitted);

  const save = useMutation({
    mutationFn: (values: GymRegistrationValues) => http.post<Schemas['GymDetailDto']>('/platform/gyms', registrationBody(values)),
    onSuccess: (gym) => {
      toast.success(t('platform.addGym.done', { name: gym.name }));
      invalidatePlatform(client);
    },
    onError: (error) => void applyServerErrors(error, setError),
  });
  // After the render that turns `dirty` off, so the unsaved-changes guard lets the sheet go
  useEffect(() => {
    if (save.data) navigate(`/platform/gym-requests/${save.data.id}`);
  }, [save.data]);
  const submit = handleSubmit((values) => save.mutate(values));

  return (
    <ResponsiveSheet
      title={t('platform.addGym.title')}
      onClose={close}
      dirty={formState.isDirty && !save.isSuccess}
      footer={
        <Button type="primary" size="large" loading={save.isPending} onClick={submit}>
          {t('platform.addGym.submit')}
        </Button>
      }
    >
      <form className="pp-form-stack" onSubmit={submit} noValidate>
        <p className="pp-muted pp-flush">{t('platform.addGym.intro')}</p>
        <GymRegistrationFields control={control} sameAsGym={sameAsGym} />
      </form>
    </ResponsiveSheet>
  );
};
