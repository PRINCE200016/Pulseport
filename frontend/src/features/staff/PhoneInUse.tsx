import { Link } from 'react-router-dom';
import { Button } from 'antd';
import { useTranslation } from 'react-i18next';
import { toApiError } from '../../api/errors';
import { useStaff } from './api';
import './staff.css';

/**
 * Members of the gym already using a phone (#7, D68): the 409 PHONE_IN_USE data, the approvals'
 * phoneMatch and the import check's matches. A Branch Admin gets only their branch's members;
 * the others show as inOtherBranch.
 */
export interface PhoneMatch {
  members: { id: number; memberCode?: string | null; fullName?: string | null; branchId?: number | null; status?: string | null }[];
  inOtherBranch: boolean;
}

/** The match of a save refused with 409 PHONE_IN_USE, else null. Families share phones, so it is a warning. */
export const phoneConflict = (error: unknown): PhoneMatch | null => {
  const apiError = toApiError(error);
  const data = apiError.data as Partial<PhoneMatch> | null | undefined;
  if (apiError.code !== 'PHONE_IN_USE') return null;
  return { members: data?.members ?? [], inOtherBranch: data?.inOtherBranch ?? false };
};

/** "Already used by Rahul Sharma (GYM0007-M0042)" per member, linked, and the other-branch line. */
export const PhoneMatchList = ({ match, prefix = 'usedBy' }: { match: PhoneMatch; prefix?: 'usedBy' | 'alsoUsedBy' }) => {
  const { t } = useTranslation();
  const { base } = useStaff();
  return (
    <ul className="pp-phone-match">
      {match.members.map((m) => (
        <li key={m.id}>
          {t(`staff.phoneInUse.${prefix}`)}{' '}
          <Link to={`${base}/members/${m.id}`}>{m.fullName}</Link>
          {m.memberCode && <span className="pp-muted"> ({m.memberCode})</span>}
        </li>
      ))}
      {match.inOtherBranch && <li>{t('staff.phoneInUse.otherBranch')}</li>}
    </ul>
  );
};

/** Under the phone field after a PHONE_IN_USE: who uses it, and "Save anyway" to confirm. */
export const PhoneInUseNotice = ({ match, onConfirm, loading }: { match: PhoneMatch; onConfirm: () => void; loading: boolean }) => {
  const { t } = useTranslation();
  return (
    <div className="pp-phone-in-use" role="alert">
      <p className="pp-phone-in-use__title">{t('staff.phoneInUse.title')}</p>
      <PhoneMatchList match={match} />
      <p className="pp-muted">{t('staff.phoneInUse.body')}</p>
      <Button onClick={onConfirm} loading={loading}>
        {t('staff.phoneInUse.saveAnyway')}
      </Button>
    </div>
  );
};
