import { Button } from 'antd';
import { BellOutlined } from '@ant-design/icons';
import { Capacitor } from '@capacitor/core';
import { useTranslation } from 'react-i18next';
import { usePush } from '../push/push';

/**
 * Notifications on this device for staff (#16, D85), in the account menu: a "Turn on" button, or
 * what to do when they are blocked or the app is too old. Nothing when this device cannot get them.
 */
export const PushRow = () => {
  const { t } = useTranslation();
  const push = usePush();
  if (!push.state || push.state === 'hidden') return null;
  const where = Capacitor.isNativePlatform() ? 'phone' : 'browser';
  return (
    <div className="pp-account__push">
      <div className="pp-account__pref">
        <span className="pp-account__push-label">
          <BellOutlined aria-hidden="true" />
          {t('account.push.title')}
        </span>
        {push.state === 'allowed' ? (
          <span className="pp-account__meta">{t('account.push.on')}</span>
        ) : push.state === 'notAllowed' ? (
          <Button type="primary" loading={push.turnOn.isPending} onClick={() => push.turnOn.mutate()}>
            {t('account.push.turnOn')}
          </Button>
        ) : null}
      </div>
      {push.state === 'notAllowed' && <p className="pp-account__push-note">{t('account.push.why')}</p>}
      {push.state === 'blocked' && <p className="pp-account__push-note">{t(`account.push.blocked.${where}`)}</p>}
      {push.state === 'oldApp' && <p className="pp-account__push-note">{t('account.push.oldApp')}</p>}
    </div>
  );
};
