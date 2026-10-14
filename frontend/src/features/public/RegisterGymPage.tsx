import { useEffect, useMemo, useState } from 'react';
import { useLocation, useNavigate, useParams, useSearchParams } from 'react-router-dom';
import { Button } from 'antd';
import { useQuery } from '@tanstack/react-query';
import { useForm, useWatch, type Control, type UseFormSetValue } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { z } from 'zod';
import type { TFunction } from 'i18next';
import { useTranslation } from 'react-i18next';
import { http, type Schemas } from '../../api/http';
import { toApiError } from '../../api/errors';
import { applyServerErrors, CheckboxField, FormAlert, PasswordField, TextField } from '../../components/form/form';
import { StickyActionBar } from '../../components/ui/controls';
import { PageSkeleton } from '../../components/ui/Page';
import { QueryError } from '../../components/ui/state';
import { PulseTrace } from '../../components/brand/PulseTrace';
import { AuthHeading, INDIAN_MOBILE, retryMinutes } from './shared';
import { REFERRAL_CODE, referralCode } from './referral';
import { RegisterWelcome } from './RegisterWelcome';
import './public-screens.css';

export type GymRegistrationValues = {
  gym: { name: string; city: string; state: string; address: string };
  firstBranch: { name: string; city: string; address: string; phone: string; sameAsGym: boolean };
  owner: { fullName: string; email: string; phone: string; password?: string };
  /** Optional code of the gym that recommended PulsePort (W2). */
  referralCode: string;
};

export const gymRegistrationDefaults: GymRegistrationValues = {
  gym: { name: '', city: '', state: '', address: '' },
  firstBranch: { name: '', city: '', address: '', phone: '', sameAsGym: false },
  owner: { fullName: '', email: '', phone: '', password: '' },
  referralCode: '',
};

const blankToUndefined = (value: string) => value.trim() || undefined;

/** Registration rules, shared with the Platform Admin's Add gym sheet (which has no owner password). */
export const gymRegistrationSchema = (t: TFunction, withPassword: boolean) => {
  const required = (max: number) => z.string().trim().min(1, t('form.required')).max(max, t('public.register.tooLong', { max }));
  const optional = (max: number) => z.string().max(max, t('public.register.tooLong', { max }));
  return z.object({
    gym: z.object({ name: required(120), city: required(100), state: required(100), address: optional(255) }),
    firstBranch: z.object({
      name: required(120),
      city: required(100),
      address: optional(255),
      phone: z.string().refine((v) => !v || INDIAN_MOBILE.test(v), t('form.invalidPhone')),
      sameAsGym: z.boolean(),
    }),
    owner: z.object({
      fullName: z.string().trim().min(2, t('public.register.nameLength')).max(120, t('public.register.nameLength')),
      email: z.string().trim().min(1, t('form.required')).email(t('form.invalidEmail')).max(160, t('public.register.tooLong', { max: 160 })),
      phone: z.string().regex(INDIAN_MOBILE, t('form.invalidPhone')),
      password: withPassword ? z.string().min(8, t('form.passwordLength')).max(72, t('form.passwordLength')) : z.string().optional(),
    }),
    referralCode: z.string().trim().refine((v) => !v || REFERRAL_CODE.test(v), t('public.register.referralInvalid')),
  });
};

/** Copies the gym's address and city into the branch while "same as gym" is ticked. */
export const useSameAsGym = (control: Control<GymRegistrationValues>, setValue: UseFormSetValue<GymRegistrationValues>, submitted: boolean) => {
  const [sameAsGym, gymAddress, gymCity] = useWatch({ control, name: ['firstBranch.sameAsGym', 'gym.address', 'gym.city'] });
  useEffect(() => {
    if (!sameAsGym) return;
    setValue('firstBranch.address', gymAddress, { shouldValidate: submitted });
    setValue('firstBranch.city', gymCity, { shouldValidate: submitted });
  }, [sameAsGym, gymAddress, gymCity, setValue, submitted]);
  return sameAsGym;
};

/** Request body without the owner password: trimmed, blanks left out. */
export const registrationBody = ({ gym, firstBranch, owner, referralCode }: GymRegistrationValues): Schemas['CreateGymRequest'] => ({
  referralCode: blankToUndefined(referralCode ?? '')?.toUpperCase(),
  gym: { name: gym.name.trim(), city: gym.city.trim(), state: gym.state.trim(), address: blankToUndefined(gym.address) },
  firstBranch: {
    name: firstBranch.name.trim(),
    city: firstBranch.city.trim(),
    address: blankToUndefined(firstBranch.address),
    phone: blankToUndefined(firstBranch.phone),
  },
  owner: { fullName: owner.fullName.trim(), email: owner.email.trim(), phone: owner.phone },
});

const phoneProps = { type: 'tel', inputMode: 'numeric', maxLength: 10, prefix: '+91' } as const;

/** The gym, first branch and owner groups (Design.md 8.1); the password only for self-registration. */
export const GymRegistrationFields = ({
  control,
  sameAsGym,
  withPassword = false,
}: {
  control: Control<GymRegistrationValues>;
  sameAsGym: boolean;
  withPassword?: boolean;
}) => {
  const { t } = useTranslation();
  return (
    <>
      <fieldset className="pp-form-group" id="pp-reg-gym">
        <legend className="pp-form-group__title">{t('public.register.gymGroup')}</legend>
        <TextField control={control} name="gym.name" label={t('public.register.gymName')} autoComplete="organization" />
        <TextField control={control} name="gym.city" label={t('public.register.gymCity')} autoComplete="address-level2" />
        <TextField control={control} name="gym.state" label={t('public.register.gymState')} autoComplete="address-level1" />
        <TextField control={control} name="gym.address" label={t('public.register.gymAddress')} required={false} autoComplete="street-address" />
      </fieldset>

      <fieldset className="pp-form-group" id="pp-reg-branch">
        <legend className="pp-form-group__title">{t('public.register.branchGroup')}</legend>
        <TextField control={control} name="firstBranch.name" label={t('public.register.branchName')} hint={t('public.register.branchNameHint')} autoComplete="off" />
        <CheckboxField control={control} name="firstBranch.sameAsGym" label={t('public.register.sameAsGym')} />
        <TextField control={control} name="firstBranch.city" label={t('public.register.branchCity')} disabled={sameAsGym} autoComplete="off" />
        <TextField control={control} name="firstBranch.address" label={t('public.register.branchAddress')} required={false} disabled={sameAsGym} autoComplete="off" />
        <TextField
          control={control}
          name="firstBranch.phone"
          label={t('public.register.branchPhone')}
          hint={t('public.register.branchPhoneHint')}
          required={false}
          autoComplete="off"
          {...phoneProps}
        />
      </fieldset>

      <fieldset className="pp-form-group" id="pp-reg-account">
        <legend className="pp-form-group__title">{t('public.register.accountGroup')}</legend>
        <TextField control={control} name="owner.fullName" label={t('public.register.ownerName')} autoComplete="name" />
        <TextField
          control={control}
          name="owner.email"
          label={t('public.register.ownerEmail')}
          hint={t('public.register.ownerEmailHint')}
          type="email"
          inputMode="email"
          autoComplete="email"
          spellCheck={false}
        />
        <TextField
          control={control}
          name="owner.phone"
          label={t('public.register.ownerPhone')}
          hint={t('public.register.gymContactHint')}
          autoComplete="tel-national"
          {...phoneProps}
        />
        {withPassword && (
          <PasswordField control={control} name="owner.password" label={t('public.register.ownerPassword')} hint={t('public.changePassword.hint')} />
        )}
      </fieldset>

      <fieldset className="pp-form-group" id="pp-reg-referral">
        <legend className="pp-form-group__title">{t('public.register.referralGroup')}</legend>
        <TextField
          control={control}
          name="referralCode"
          label={t('public.register.referralCode')}
          hint={t('public.register.referralHint')}
          required={false}
          autoComplete="off"
          spellCheck={false}
          maxLength={12}
        />
      </fieldset>
    </>
  );
};

/** /register-gym/:token, from the platform registration QR (Design.md 8.1). */
export const RegisterGymPage = () => {
  const { t } = useTranslation();
  const { token = '' } = useParams();
  const { search } = useLocation();
  const [params, setParams] = useSearchParams();
  // Welcome first (W2); ?step=form opens the form, so Back returns to the welcome page
  const showForm = params.get('step') === 'form';
  const referral = useMemo(() => referralCode(search), [search]);
  const link = useQuery({
    queryKey: ['public', 'gym-registration', token],
    queryFn: () => http.get<{ valid: boolean }>(`/public/gym-registration/${encodeURIComponent(token)}`),
    retry: false,
  });

  if (link.isLoading) return <PageSkeleton variant="form" />;
  if (link.error) {
    if (toApiError(link.error).code === 'NOT_FOUND') {
      return (
        <div className="pp-auth pp-auth--center">
          <PulseTrace flat width={120} />
          <AuthHeading title={t('public.register.invalidTitle')}>{t('public.register.invalidBody')}</AuthHeading>
        </div>
      );
    }
    return <QueryError error={link.error} onRetry={() => void link.refetch()} />;
  }
  if (!showForm) {
    return (
      <RegisterWelcome
        referredBy={referral || undefined}
        onStart={() => {
          setParams((p) => {
            const next = new URLSearchParams(p);
            next.set('step', 'form');
            return next;
          });
          window.scrollTo({ top: 0 });
        }}
      />
    );
  }
  return <RegisterGymForm token={token} referral={referral} />;
};

const RegisterGymForm = ({ token, referral }: { token: string; referral: string }) => {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const [alert, setAlert] = useState<string | null>(null);
  const schema = useMemo(() => gymRegistrationSchema(t, true), [t]);

  const { control, handleSubmit, setError, setValue, formState } = useForm<GymRegistrationValues>({
    resolver: zodResolver(schema),
    defaultValues: { ...gymRegistrationDefaults, referralCode: referral },
  });
  const sameAsGym = useSameAsGym(control, setValue, formState.isSubmitted);

  // A long form: closing the tab by accident asks first (Design.md 1.5)
  const guard = formState.isDirty && !formState.isSubmitSuccessful;
  useEffect(() => {
    if (!guard) return;
    const warn = (event: BeforeUnloadEvent) => event.preventDefault();
    window.addEventListener('beforeunload', warn);
    return () => window.removeEventListener('beforeunload', warn);
  }, [guard]);

  const onSubmit = async (values: GymRegistrationValues) => {
    setAlert(null);
    const base = registrationBody(values);
    const body: Schemas['GymRegistrationRequest'] = { ...base, owner: { ...base.owner, password: values.owner.password ?? '' } };
    try {
      await http.post<Schemas['GymRegistrationResponse']>(`/public/gym-registration/${encodeURIComponent(token)}`, body);
      navigate('/pending?from=registration', { replace: true, state: { email: body.owner.email } });
    } catch (error) {
      const apiError = toApiError(error);
      if (apiError.code === 'RATE_LIMITED') setAlert(t('public.register.tooMany', { count: retryMinutes(apiError.retryAfter) }));
      else if (apiError.code === 'OFFLINE' || apiError.code === 'NETWORK_ERROR') setAlert(t('errors.network'));
      else applyServerErrors(error, setError);
    }
  };

  return (
    <div className="pp-auth">
      <AuthHeading title={t('public.register.title')}>{t('public.register.intro')}</AuthHeading>
      <nav className="pp-jump" aria-label={t('public.register.jumpLabel')}>
        <a href="#pp-reg-gym">{t('public.register.jumpGym')}</a>
        <a href="#pp-reg-branch">{t('public.register.jumpBranch')}</a>
        <a href="#pp-reg-account">{t('public.register.jumpAccount')}</a>
      </nav>
      <p className="pp-muted pp-auth__note">{t('public.allRequired')}</p>
      <form className="pp-auth__form" onSubmit={handleSubmit(onSubmit)} noValidate>
        <GymRegistrationFields control={control} sameAsGym={sameAsGym} withPassword />
        <FormAlert>{alert}</FormAlert>
        <StickyActionBar>
          <Button type="primary" htmlType="submit" size="large" loading={formState.isSubmitting}>
            {t('public.register.submit')}
          </Button>
        </StickyActionBar>
      </form>
    </div>
  );
};
