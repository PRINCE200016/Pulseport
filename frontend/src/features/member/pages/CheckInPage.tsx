import { useEffect, useRef } from 'react';
import { Link, useParams } from 'react-router-dom';
import { useMutation } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { CheckCircleFilled, CloseCircleFilled } from '@ant-design/icons';
import { http, type Schemas } from '../../../api/http';
import { toApiError } from '../../../api/errors';
import { PageSkeleton } from '../../../components/ui/Page';
import { UpgradeCard } from '../../../components/plans/features';
import i18n from '../../../i18n/i18n';
import { toDate } from '../../../utils/format';
import '../member.css';

type Result = Schemas['SelfCheckInDto'];

const time = (iso?: string) =>
  iso ? new Intl.DateTimeFormat(i18n.resolvedLanguage === 'hi' ? 'hi-IN' : 'en-IN', { hour: 'numeric', minute: '2-digit' }).format(toDate(iso)) : '';

/**
 * /app/check-in/:token (M7.3): opened by scanning the branch check-in QR. Checks in once on open;
 * signing in first (RoleGuard) brings the member back here.
 */
const CheckInPage = () => {
  const { t } = useTranslation();
  const { token = '' } = useParams();
  const checkIn = useMutation({ mutationFn: () => http.post<Result>('/me/check-in', { token }) });
  const started = useRef(false);
  useEffect(() => {
    if (started.current) return;
    started.current = true;
    checkIn.mutate();
  }, []);

  if (checkIn.isIdle || checkIn.isPending) return <PageSkeleton variant="detail" />;
  if (checkIn.error) {
    const error = toApiError(checkIn.error);
    if (error.code === 'FEATURE_NOT_IN_PLAN') return <UpgradeCard feature="SELF_CHECK_IN" />;
    return (
      <section className="pp-member-page pp-checkin pp-checkin--failed" role="alert">
        <CloseCircleFilled className="pp-checkin__icon" aria-hidden="true" />
        <h1 className="pp-checkin__title">{t('member.checkIn.failed')}</h1>
        <p className="pp-checkin__text">{error.message ?? t('errors.generic')}</p>
        <Link className="pp-button-link pp-pressable" to="/app">
          {t('member.checkIn.home')}
        </Link>
      </section>
    );
  }
  const r = checkIn.data;
  return (
    <section className="pp-member-page pp-checkin" role="status">
      <CheckCircleFilled className="pp-checkin__icon" aria-hidden="true" />
      <h1 className="pp-checkin__title">{r?.alreadyCheckedIn ? t('member.checkIn.already') : t('member.checkIn.done')}</h1>
      <p className="pp-checkin__text">{[r?.gymName, r?.branchName].filter(Boolean).join(' · ')}</p>
      <p className="pp-checkin__time pp-stat">{time(r?.checkInAt)}</p>
      <p className="pp-checkin__text">{t('member.checkIn.enjoy')}</p>
      <Link className="pp-button-link pp-pressable" to="/app/log">
        {t('member.checkIn.log')}
      </Link>
    </section>
  );
};

export default CheckInPage;
