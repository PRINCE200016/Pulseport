import { useEffect, useState, type ReactNode } from 'react';
import { Button, Modal } from 'antd';
import {
  AppstoreOutlined,
  CalendarOutlined,
  CheckCircleOutlined,
  EditOutlined,
  LoginOutlined,
  SearchOutlined,
  TagsOutlined,
  TeamOutlined,
} from '@ant-design/icons';
import { useTranslation } from 'react-i18next';
import type { UserRole } from '../../store/authStore';
import './guide.css';

/** The roles with a first-use guide (D81). */
export type GuideRole = Extract<UserRole, 'GYM_OWNER' | 'BRANCH_ADMIN' | 'MEMBER'>;

const key = (role: GuideRole) => `pp-guide-seen-${role}`;
const RESET_EVENT = 'pp-guide-reset';

// Per device; storage can throw (private mode, blocked site data), and the app works without it
export const guideSeen = (role: GuideRole) => {
  try {
    return window.localStorage.getItem(key(role)) === '1';
  } catch {
    return true;
  }
};
const markSeen = (role: GuideRole) => {
  try {
    window.localStorage.setItem(key(role), '1');
  } catch {
    // not kept: the guide may show again
  }
};
/** "Show guide again" from the profile: the guide opens on the next visit to Home. */
export const resetGuide = (role: GuideRole) => {
  try {
    window.localStorage.removeItem(key(role));
  } catch {
    // nothing to reset
  }
  window.dispatchEvent(new Event(RESET_EVENT));
};

type Slide = { id: string; icon: ReactNode };

const SLIDES: Record<GuideRole, Slide[]> = {
  GYM_OWNER: [
    { id: 'today', icon: <CheckCircleOutlined /> },
    { id: 'desk', icon: <TeamOutlined /> },
    { id: 'plans', icon: <TagsOutlined /> },
    { id: 'more', icon: <AppstoreOutlined /> },
  ],
  BRANCH_ADMIN: [
    { id: 'today', icon: <CheckCircleOutlined /> },
    { id: 'desk', icon: <TeamOutlined /> },
    { id: 'find', icon: <SearchOutlined /> },
    { id: 'more', icon: <AppstoreOutlined /> },
  ],
  MEMBER: [
    { id: 'punch', icon: <LoginOutlined /> },
    { id: 'plan', icon: <CalendarOutlined /> },
    { id: 'renew', icon: <CheckCircleOutlined /> },
    { id: 'log', icon: <EditOutlined /> },
  ],
};

/**
 * First-use guide (D81): four short slides, once per role on this device, on the role's Home.
 * Skip and Done both close it for good; Profile › Show guide again brings it back.
 */
export const FirstUseGuide = ({ role, ready = true }: { role: GuideRole; ready?: boolean }) => {
  const { t } = useTranslation();
  const [open, setOpen] = useState(() => !guideSeen(role));
  const [index, setIndex] = useState(0);
  const slides = SLIDES[role];
  const area = role === 'MEMBER' ? 'member' : 'staff';
  const slide = slides[index]!;
  const last = index === slides.length - 1;
  const close = () => {
    markSeen(role);
    setOpen(false);
  };
  useEffect(() => {
    const reopen = () => {
      setIndex(0);
      setOpen(true);
    };
    window.addEventListener(RESET_EVENT, reopen);
    return () => window.removeEventListener(RESET_EVENT, reopen);
  }, []);

  return (
    <Modal
      open={open && ready}
      onCancel={close}
      centered
      width={360}
      title={t('guide.title')}
      className="pp-guide"
      footer={
        <div className="pp-guide__footer">
          <Button type="text" onClick={close}>
            {t('guide.skip')}
          </Button>
          <span className="pp-guide__dots" aria-label={t('guide.step', { n: index + 1, total: slides.length })}>
            {slides.map((s, i) => (
              <span key={s.id} className={`pp-guide__dot${i === index ? ' pp-guide__dot--on' : ''}`} aria-hidden="true" />
            ))}
          </span>
          {index > 0 && <Button onClick={() => setIndex(index - 1)}>{t('guide.back')}</Button>}
          <Button type="primary" onClick={() => (last ? close() : setIndex(index + 1))}>
            {last ? t('guide.done') : t('guide.next')}
          </Button>
        </div>
      }
    >
      <div className="pp-guide__slide" aria-live="polite">
        <span className="pp-guide__icon" aria-hidden="true">
          {slide.icon}
        </span>
        <h3 className="pp-guide__title">{t(`guide.${area}.${slide.id}.title`)}</h3>
        <p className="pp-guide__body">{t(`guide.${area}.${slide.id}.body`)}</p>
      </div>
    </Modal>
  );
};
