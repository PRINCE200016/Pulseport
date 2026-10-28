import { useNavigate } from 'react-router-dom';
import { Button } from 'antd';
import { BellOutlined, EnvironmentOutlined, HeartOutlined } from '@ant-design/icons';
import { Capacitor } from '@capacitor/core';
import { useMutation } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { PageHeader, PageSkeleton } from '../../../components/ui/Page';
import { PulseHealth } from '../../../native/pulseHealth';
import { currentLocation } from '../components/PunchCard';
import { markSetupDone, useSetupItems, type PermissionState, type SetupItem } from './permissionSetup';
import type { usePush } from '../../../push/push';
import '../member.css';

const ICONS = { health: <HeartOutlined />, location: <EnvironmentOutlined />, push: <BellOutlined /> };
const TONE: Record<PermissionState, string> = { allowed: 'success', notAllowed: 'warning', blocked: 'danger', oldApp: 'muted' };

/**
 * /app/setup (D75): once per device after the first login, and from Me › App permissions. One card
 * per permission this device needs, each with why and a real Allow; nothing blocks the app.
 */
const SetupPage = () => {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const setup = useSetupItems();
  const leave = () => {
    markSetupDone();
    navigate('/app');
  };

  return (
    <div className="pp-member-page">
      <PageHeader title={t('member.setup.title')} subtitle={t('member.setup.intro')} back="/app/me" />
      {setup.loading ? (
        <PageSkeleton variant="form" />
      ) : !setup.items.length ? (
        <p className="pp-muted">{t('member.setup.nothing')}</p>
      ) : (
        <ul className="pp-setup-list">
          {setup.items.map((item) => (
            <SetupCard key={item.key} item={item} push={setup.push} onChange={() => void setup.refresh()} />
          ))}
        </ul>
      )}
      <div className="pp-setup-actions">
        <Button size="large" onClick={leave}>
          {t('member.setup.notNow')}
        </Button>
        <Button type="primary" size="large" onClick={leave}>
          {t('member.setup.continue')}
        </Button>
      </div>
    </div>
  );
};

const SetupCard = ({ item, push, onChange }: { item: SetupItem; push: ReturnType<typeof usePush>; onChange: () => void }) => {
  const { t } = useTranslation();
  // The real permission prompt; a location fix taken only to ask is dropped at once
  const allow = useMutation({
    mutationFn: async () => {
      if (item.key === 'health') await PulseHealth.requestPermissions();
      else if (item.key === 'push') await push.turnOn.mutateAsync();
      else await currentLocation();
    },
    onSettled: onChange,
  });
  const where = Capacitor.isNativePlatform() ? 'phone' : 'browser';
  return (
    <li className="pp-member-card pp-setup-card">
      <div className="pp-setup-card__head">
        <span className="pp-setup-card__icon" aria-hidden="true">
          {ICONS[item.key]}
        </span>
        <h2 className="pp-setup-card__title">{t(`member.setup.${item.key}.title`)}</h2>
        <span className={`pp-status-tag pp-status-tag--${TONE[item.state]}`}>
          <span className="pp-status-tag__dot" aria-hidden="true" />
          {t(`member.setup.state.${item.state}`)}
        </span>
      </div>
      <p className="pp-muted">{t(`member.setup.${item.key}.why`)}</p>
      {item.state === 'notAllowed' && (
        <Button type="primary" loading={allow.isPending} onClick={() => allow.mutate()}>
          {item.key === 'push' ? t('member.setup.push.turnOn') : t('member.setup.allow')}
        </Button>
      )}
      {item.state === 'blocked' && (
        <p className="pp-setup-card__steps">{t(item.key === 'push' ? `member.setup.push.blocked.${where}` : `member.setup.blocked.${where}`)}</p>
      )}
      {item.state === 'oldApp' && <p className="pp-setup-card__steps">{t(item.key === 'push' ? 'member.setup.push.oldApp' : 'member.setup.oldApp')}</p>}
    </li>
  );
};

export default SetupPage;
