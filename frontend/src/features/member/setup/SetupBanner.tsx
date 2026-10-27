import { useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { Button } from 'antd';
import { CloseOutlined } from '@ant-design/icons';
import { useTranslation } from 'react-i18next';
import { readFlag, writeFlag } from '../storage';
import { SETUP_BANNER_KEY, setupDone, useSetupItems } from './permissionSetup';

/**
 * On member Home (D75): the first time on this device, opens the setup screen when something needs
 * allowing; afterwards, while something is still not allowed, a banner that can be closed.
 */
export const SetupBanner = () => {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const setup = useSetupItems();
  const [closed, setClosed] = useState(() => readFlag('local', SETUP_BANNER_KEY) === '1');
  const done = setupDone();

  useEffect(() => {
    if (!done && !setup.loading && setup.items.length) navigate('/app/setup');
  }, [done, setup.loading, setup.items.length, navigate]);

  if (!done || closed || !setup.pending) return null;
  const what = setup.items
    .filter((i) => i.state === 'notAllowed' || i.state === 'blocked')
    .map((i) => t(`member.setup.for.${i.key}`))
    .join(t('member.setup.and'));
  return (
    <div className="pp-setup-banner" role="status">
      <Link to="/app/setup" className="pp-setup-banner__link">
        {t('member.setup.banner', { what })}
      </Link>
      <Button
        type="text"
        size="small"
        icon={<CloseOutlined />}
        aria-label={t('member.setup.closeBanner')}
        onClick={() => {
          writeFlag('local', SETUP_BANNER_KEY, '1');
          setClosed(true);
        }}
      />
    </div>
  );
};
