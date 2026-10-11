import { useState, type ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { Sheet } from '../../../components/Sheet';
import { isIos, useInstallPrompt } from '../install';
import '../member.css';

/**
 * Runs the browser's install prompt when it offers one, otherwise opens a sheet with the steps for
 * this platform. Renders nothing once the app runs installed.
 */
export const InstallApp = ({ children }: { children: (start: () => void) => ReactNode }) => {
  const { t } = useTranslation();
  const install = useInstallPrompt();
  const [open, setOpen] = useState(false);
  if (install.installed) return null;
  const start = () => {
    if (install.native) void install.prompt();
    else setOpen(true);
  };
  return (
    <>
      {children(start)}
      <Sheet open={open} onClose={() => setOpen(false)} title={t('member.install.title')}>
        <ol className="pp-install-steps">
          {(isIos() ? ['ios1', 'ios2', 'ios3'] : ['android1', 'android2']).map((key) => (
            <li key={key}>{t(`member.install.${key}`)}</li>
          ))}
        </ol>
      </Sheet>
    </>
  );
};
