import { useEffect, useMemo } from 'react';
import { useNavigate, useParams, useSearchParams } from 'react-router-dom';
import { Input, Skeleton } from 'antd';
import { Controller, useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { z } from 'zod';
import { useMutation, useQuery } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import type { TFunction } from 'i18next';
import { http, type Schemas } from '../../../api/http';
import { toApiError } from '../../../api/errors';
import { PulseTrace } from '../../../components/brand/PulseTrace';
import { StickyActionBar } from '../../../components/ui/controls';
import { QueryError } from '../../../components/ui/state';
import {
  applyServerErrors,
  CheckboxField,
  FieldShell,
  FormAlert,
  PasswordField,
  SegmentedField,
  TextField,
} from '../../../components/form/form';
import { isoToday } from '../../../utils/format';
import { SaveButton } from '../components/SaveButton';
import { GymWelcome } from '../../../components/welcome/GymWelcome';
import { JoinEnquiry } from '../components/JoinEnquiry';
import '../member.css';
import '../../../i18n/strings/member';

const schema = (t: TFunction) =>
  z.object({
    fullName: z.string().trim().min(2, t('member.edit.nameLength')).max(120, t('member.edit.nameLength')),
    phone: z.string().regex(/^[6-9]\d{9}$/, t('form.invalidPhone')),
    email: z.string().trim().max(160, t('form.invalidEmail')).email(t('form.invalidEmail')),
    password: z.string().min(8, t('form.passwordLength')).max(72, t('form.passwordLength')),
    gender: z.enum(['', 'MALE', 'FEMALE', 'OTHER']),
    dateOfBirth: z.string(),
    healthDataConsent: z.boolean().refine((v) => v, t('member.join.consentRequired')),
  });
type Values = z.infer<ReturnType<typeof schema>>;

/** The sticky button names the gym, cut at 24 characters (Design.md 8.1). */
export const joinLabel = (gym: string, t: TFunction) =>
  t('member.join.submit', { gym: gym.length > 24 ? `${gym.slice(0, 24).trimEnd()}…` : gym });

const Message = ({ title }: { title: string }) => (
  <section className="pp-join-message" role="status">
    <PulseTrace flat width={120} />
    <h1 className="pp-join-message__title">{title}</h1>
  </section>
);

/**
 * Member join from a branch QR (Design.md 8.1, 8.9): first the gym's welcome page (W1), then on
 * "Join" the short form with consent required. The step is in the URL (?step=form), so Back returns
 * to the welcome page.
 */
export const JoinPage = () => {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const { branchQrToken = '' } = useParams();
  const [params, setParams] = useSearchParams();
  const showForm = params.get('step') === 'form';
  const info = useQuery({
    queryKey: ['public', 'join', branchQrToken],
    queryFn: () => http.get<Schemas['JoinInfoResponse']>(`/public/join/${encodeURIComponent(branchQrToken)}`),
  });
  const resolver = useMemo(() => zodResolver(schema(t)), [t]);
  const form = useForm<Values>({
    resolver,
    defaultValues: { fullName: '', phone: '', email: '', password: '', gender: '', dateOfBirth: '', healthDataConsent: false },
  });

  const focusConsent = () => document.querySelector<HTMLInputElement>('#pp-join-consent input')?.focus();

  const join = useMutation({
    mutationFn: (v: Values) =>
      http.post<Schemas['MemberJoinResponse']>(`/public/join/${encodeURIComponent(branchQrToken)}`, {
        fullName: v.fullName.trim(),
        email: v.email.trim(),
        phone: v.phone,
        password: v.password,
        gender: v.gender || undefined,
        dateOfBirth: v.dateOfBirth || undefined,
        healthDataConsent: v.healthDataConsent,
        ref: params.get('ref')?.trim() || undefined,
      }),
    onSuccess: (data) =>
      navigate('/pending?from=join', { state: { gym: data?.gymName ?? info.data?.gymName, branch: data?.branchName ?? info.data?.branchName } }),
    onError: (error) => {
      const apiError = toApiError(error);
      if (apiError.code === 'CONSENT_REQUIRED') {
        form.setError('healthDataConsent', { type: 'server', message: t('member.join.consentRequired') });
        return focusConsent();
      }
      if (apiError.code === 'DUPLICATE') {
        return form.setError('email', { type: 'server', message: t('member.join.duplicate') }, { shouldFocus: true });
      }
      if (apiError.code === 'NOT_FOUND') return void info.refetch();
      if (apiError.code === 'RATE_LIMITED') return; // shown inline above the button
      applyServerErrors(error, form.setError);
    },
  });

  const gym = info.data?.gymName ?? '';
  useEffect(() => {
    document.title = `${gym || t('member.join.title')} · SYNO`;
  }, [gym, t]);

  if (info.isLoading) {
    return (
      <div className="pp-join" aria-busy="true">
        <Skeleton active title={{ width: '70%' }} paragraph={{ rows: 2 }} />
        <span className="pp-visually-hidden" role="status">
          {t('common.loading')}
        </span>
      </div>
    );
  }
  if (info.error) {
    return toApiError(info.error).code === 'NOT_FOUND' ? (
      <Message title={t('member.join.invalid')} />
    ) : (
      <QueryError error={info.error} onRetry={() => void info.refetch()} />
    );
  }
  if (!info.data?.acceptingRegistrations) {
    return <Message title={info.data?.unavailableReason === 'BRANCH_INACTIVE' ? t('member.join.branchInactive') : t('member.join.gymUnavailable')} />;
  }

  const rateLimited = join.error && toApiError(join.error).code === 'RATE_LIMITED' ? toApiError(join.error).message : null;

  if (!showForm && info.data.page) {
    return (
      <GymWelcome
        gymName={gym}
        branchName={[info.data.branchName, info.data.branchCity].filter(Boolean).join(', ')}
        page={info.data.page}
        // acceptingEnquiries (D79) is newer than the generated API types
        enquiry={(info.data as { acceptingEnquiries?: boolean }).acceptingEnquiries ? <JoinEnquiry branchQrToken={branchQrToken} /> : undefined}
        joinAction={
          <StickyActionBar>
            <SaveButton
              pulse
              label={joinLabel(gym, t)}
              loading={false}
              saved={false}
              onClick={() => {
                setParams((current) => {
                  current.set('step', 'form');
                  return current;
                });
                window.scrollTo({ top: 0 });
              }}
            />
          </StickyActionBar>
        }
      />
    );
  }

  return (
    <div className="pp-join">
      <header className="pp-join__branch">
        <h1 className="pp-join__gym">{gym}</h1>
        <p className="pp-join__where">{[info.data.branchName, info.data.branchCity].filter(Boolean).join(', ')}</p>
        <p className="pp-join__warn">{t('member.join.notYourBranch')}</p>
      </header>

      <form className="pp-form-stack" noValidate onSubmit={form.handleSubmit((v) => join.mutate(v))}>
        <p className="pp-muted">{t('form.allRequired')}</p>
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
        <TextField control={form.control} name="email" label={t('member.join.email')} type="email" inputMode="email" autoComplete="email" spellCheck={false} />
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
        <Controller
          control={form.control}
          name="dateOfBirth"
          render={({ field }) => (
            <FieldShell label={t('member.edit.dob')} required={false}>
              {({ inputId }) => <Input {...field} id={inputId} type="date" max={isoToday()} autoComplete="bday" />}
            </FieldShell>
          )}
        />
        <PasswordField control={form.control} name="password" label={t('member.join.password')} hint={t('form.passwordLength')} />
        <div id="pp-join-consent">
          <CheckboxField control={form.control} name="healthDataConsent" label={t('member.join.consent')}>
            {/* shortcut: no privacy page exists yet; the link appears once VITE_PRIVACY_URL is set */}
            {import.meta.env.VITE_PRIVACY_URL && (
              <a href={import.meta.env.VITE_PRIVACY_URL} target="_blank" rel="noreferrer" className="pp-join__privacy">
                {t('member.join.privacy')}
              </a>
            )}
          </CheckboxField>
        </div>
        <FormAlert>{rateLimited}</FormAlert>
        <StickyActionBar>
          <SaveButton htmlType="submit" pulse label={joinLabel(gym, t)} loading={join.isPending} saved={false} />
        </StickyActionBar>
      </form>
    </div>
  );
};

export default JoinPage;
