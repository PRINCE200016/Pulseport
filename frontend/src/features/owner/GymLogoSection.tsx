import { useId, useRef, useState } from 'react';
import { App, Button, Popconfirm } from 'antd';
import { DeleteOutlined, UploadOutlined } from '@ant-design/icons';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { http } from '../../api/http';
import { toApiError } from '../../api/errors';
import { Section } from '../../components/ui/Page';
import { initials } from '../../components/AccountSheet';
import { ownerKeys, type GymProfile } from './api';

/** Same limits as the server (13.2.20); the server re-checks the file's content. */
export const LOGO_MAX_BYTES = 1024 * 1024;
export const LOGO_TYPES = ['image/png', 'image/jpeg', 'image/webp'];

/** Why a chosen file cannot be a logo, as an i18n key, or null when it is fine. */
export const logoIssue = (file: File): string | null => {
  if (!LOGO_TYPES.includes(file.type)) return 'owner.logo.wrongType';
  if (file.size > LOGO_MAX_BYTES) return 'owner.logo.tooBig';
  return null;
};

/** Owner › Gym profile › Logo (Design.md 8.8): preview, upload or replace, remove. */
export const GymLogoSection = ({ gym }: { gym: GymProfile }) => {
  const { t } = useTranslation();
  const { message } = App.useApp();
  const client = useQueryClient();
  const input = useRef<HTMLInputElement>(null);
  const errorId = useId();
  const [error, setError] = useState<string | null>(null);

  const saved = (profile: GymProfile, text: string) => {
    client.setQueryData(ownerKeys.gym, profile);
    // the member header reads the logo from /auth/me
    void client.invalidateQueries({ queryKey: ['auth', 'me'] });
    setError(null);
    void message.success(text);
  };
  const failed = (e: unknown) => {
    const apiError = toApiError(e);
    if (apiError.code === 'OFFLINE') return;
    setError(
      apiError.code === 'STORAGE_UNAVAILABLE'
        ? t('owner.logo.unavailable')
        : apiError.fieldErrors.find((f) => f.field === 'file')?.message ?? apiError.message ?? t('errors.generic'),
    );
  };

  const upload = useMutation({
    mutationFn: (file: File) => {
      const body = new FormData();
      body.append('file', file);
      return http.put<GymProfile>('/owner/gym/logo', body, { headers: { 'Content-Type': 'multipart/form-data' } });
    },
    onSuccess: (profile) => saved(profile, t('owner.logo.uploaded')),
    onError: failed,
  });
  const remove = useMutation({
    mutationFn: () => http.delete<GymProfile>('/owner/gym/logo'),
    onSuccess: (profile) => saved(profile, t('owner.logo.removed')),
    onError: failed,
  });

  const choose = (file?: File) => {
    if (!file) return;
    const issue = logoIssue(file);
    if (issue) {
      setError(t(issue));
      return;
    }
    upload.mutate(file);
  };

  return (
    <Section title={t('owner.logo.title')}>
      <div className="pp-logo-field">
        <div className="pp-logo-field__preview" aria-hidden={!gym.logoUrl}>
          {gym.logoUrl ? <img src={gym.logoUrl} alt={t('owner.logo.alt', { name: gym.name })} /> : <span>{initials(gym.name)}</span>}
        </div>
        <div className="pp-logo-field__body">
          <p className="pp-muted pp-flush">{t('owner.logo.hint')}</p>
          <div className="pp-logo-field__actions">
            <input
              ref={input}
              type="file"
              accept={LOGO_TYPES.join(',')}
              className="pp-visually-hidden"
              tabIndex={-1}
              aria-hidden="true"
              onChange={(e) => {
                choose(e.target.files?.[0]);
                e.target.value = '';
              }}
            />
            <Button
              icon={<UploadOutlined />}
              loading={upload.isPending}
              onClick={() => input.current?.click()}
              aria-describedby={error ? errorId : undefined}
            >
              {gym.logoUrl ? t('owner.logo.replace') : t('owner.logo.upload')}
            </Button>
            {gym.logoUrl && (
              <Popconfirm
                title={t('owner.logo.removeConfirm')}
                okText={t('owner.logo.remove')}
                cancelText={t('common.cancel')}
                okButtonProps={{ danger: true }}
                onConfirm={() => remove.mutate()}
              >
                <Button type="text" danger icon={<DeleteOutlined />} loading={remove.isPending}>
                  {t('owner.logo.remove')}
                </Button>
              </Popconfirm>
            )}
          </div>
          {error && (
            <p id={errorId} className="pp-field__error" role="alert">
              {error}
            </p>
          )}
        </div>
      </div>
    </Section>
  );
};
