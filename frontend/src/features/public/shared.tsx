import { useEffect, type ReactNode } from 'react';
import { z } from 'zod';
import type { TFunction } from 'i18next';
import { useTranslation } from 'react-i18next';
import { HeroBanner } from '../../components/brand/HeroBanner';
import './public-screens.css';

/** Retry-After is in seconds; copy speaks in whole minutes, never 0. */
export const retryMinutes = (seconds: number | undefined) => Math.max(1, Math.ceil((seconds ?? 60) / 60));

export const INDIAN_MOBILE = /^[6-9]\d{9}$/;

/** New password + confirmation, 8-72 characters (backend rule). */
export const newPasswordShape = (t: TFunction) => ({
  newPassword: z.string().min(8, t('form.passwordLength')).max(72, t('form.passwordLength')),
  confirm: z.string().min(1, t('form.required')),
});

export const passwordsMatch = (t: TFunction): [(v: { newPassword: string; confirm: string }) => boolean, { message: string; path: string[] }] => [
  (v) => v.newPassword === v.confirm,
  { message: t('form.passwordsDiffer'), path: ['confirm'] },
];

export const useDocumentTitle = (title: string) => {
  useEffect(() => {
    document.title = `${title} · PulsePort`;
  }, [title]);
};

/** The one h1 of a public page plus an optional intro line. */
export const AuthHeading = ({ title, children }: { title: string; children?: ReactNode }) => {
  const { t } = useTranslation();
  useDocumentTitle(title);
  return (
    <header className="pp-auth__head">
      <HeroBanner photo="signIn" className="pp-auth-hero">
        <p className="pp-auth-hero__tagline">{t('public.heroTagline')}</p>
      </HeroBanner>
      <h1 className="pp-auth__title">{title}</h1>
      {children && <p className="pp-auth__intro">{children}</p>}
    </header>
  );
};
