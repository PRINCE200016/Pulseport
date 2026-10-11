import { useEffect, useState } from 'react';
import { Button } from 'antd';
import { CheckOutlined } from '@ant-design/icons';
import { useTranslation } from 'react-i18next';
import { AnimatePresence, m, motionTokens } from '../../../components/motion/motion';
import '../member.css';

/** After `flash()` the save label shows a check for 1.6 s. */
export const useSavedFlash = () => {
  const [stamp, setStamp] = useState(0);
  const [saved, setSaved] = useState(false);
  useEffect(() => {
    if (!stamp) return;
    setSaved(true);
    const timer = window.setTimeout(() => setSaved(false), 1600);
    return () => window.clearTimeout(timer);
  }, [stamp]);
  return { saved, flash: () => setStamp(Date.now()) };
};

interface SaveButtonProps {
  label: string;
  loading: boolean;
  saved: boolean;
  disabled?: boolean;
  pulse?: boolean;
  onClick?: () => void;
  htmlType?: 'submit' | 'button';
}

/** Primary save: keeps its label with an inline spinner, then shows a check on success (Design.md 5 "Log saved", 160 ms). */
export const SaveButton = ({ label, loading, saved, disabled, pulse, onClick, htmlType = 'button' }: SaveButtonProps) => {
  const { t } = useTranslation();
  return (
    <Button
      type="primary"
      size="large"
      htmlType={htmlType}
      className={pulse ? 'pp-pulse-fill' : undefined}
      loading={loading}
      disabled={disabled}
      onClick={onClick}
    >
      <AnimatePresence mode="wait" initial={false}>
        <m.span
          key={saved ? 'saved' : 'label'}
          className="pp-save-label"
          initial={{ opacity: 0, y: 4 }}
          animate={{ opacity: 1, y: 0 }}
          exit={{ opacity: 0, y: -4 }}
          transition={motionTokens.fast}
        >
          {saved ? (
            <>
              <CheckOutlined aria-hidden="true" /> {t('member.log.saved')}
            </>
          ) : (
            label
          )}
        </m.span>
      </AnimatePresence>
    </Button>
  );
};
