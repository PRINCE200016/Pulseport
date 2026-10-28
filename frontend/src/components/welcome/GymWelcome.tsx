import type { MouseEvent, ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import {
  AppleOutlined,
  CarOutlined,
  ClockCircleOutlined,
  CoffeeOutlined,
  EnvironmentOutlined,
  FireOutlined,
  GiftOutlined,
  GlobalOutlined,
  HeartOutlined,
  InstagramOutlined,
  LockOutlined,
  PhoneOutlined,
  SafetyOutlined,
  SkinOutlined,
  SmileOutlined,
  TeamOutlined,
  ThunderboltOutlined,
  TrophyOutlined,
  UserOutlined,
  WhatsAppOutlined,
} from '@ant-design/icons';
import type { Schemas } from '../../api/http';
import { formatCurrency, formatDay } from '../../utils/format';
import { Logo } from '../brand/PulseTrace';
import { BenefitList } from '../plans/PlanBenefits';
import './welcome.css';

export type PublicGymPage = Schemas['PublicGymPageDto'];
type OpeningDay = Schemas['OpeningDay'];

export const FACILITY_ICONS: Record<string, ReactNode> = {
  CARDIO: <HeartOutlined />,
  STRENGTH: <ThunderboltOutlined />,
  FUNCTIONAL: <FireOutlined />,
  PERSONAL_TRAINING: <UserOutlined />,
  GROUP_CLASSES: <TeamOutlined />,
  YOGA: <SmileOutlined />,
  ZUMBA: <TrophyOutlined />,
  NUTRITION: <AppleOutlined />,
  STEAM_SAUNA: <CoffeeOutlined />,
  AIR_CONDITIONED: <SkinOutlined />,
  LOCKERS: <LockOutlined />,
  SHOWERS: <SkinOutlined />,
  PARKING: <CarOutlined />,
  WOMEN_FRIENDLY: <SafetyOutlined />,
};

const DAYS = ['MON', 'TUE', 'WED', 'THU', 'FRI', 'SAT', 'SUN'] as const;

/** Today's opening row and whether the gym is open at this moment (phone clock, gym time zone assumed, G19). */
export const openNow = (hours: OpeningDay[] | undefined, now = new Date()) => {
  if (!hours || hours.length !== 7) return null;
  const day = DAYS[(now.getDay() + 6) % 7];
  const today = hours.find((h) => h.day === day);
  if (!today) return null;
  if (today.closed || !today.opens || !today.closes) return { today, open: false };
  const minutes = now.getHours() * 60 + now.getMinutes();
  const toMinutes = (hhmm: string) => Number(hhmm.slice(0, 2)) * 60 + Number(hhmm.slice(3, 5));
  return { today, open: minutes >= toMinutes(today.opens) && minutes < toMinutes(today.closes) };
};

export const mapsUrl = (gymName: string, address?: string) =>
  `https://www.google.com/maps/search/?api=1&query=${encodeURIComponent([gymName, address].filter(Boolean).join(', '))}`;

export interface BranchPlace {
  gymName: string;
  address?: string | null;
  latitude?: number | null;
  longitude?: number | null;
  mapUrl?: string | null;
}

/**
 * Where the Directions button goes (D52): turn-by-turn navigation to the branch's exact location
 * when the owner set one, else the Google Maps link the owner pasted, else a search for the gym
 * and its address. Without any of these there is nothing reliable to show: undefined.
 */
export const directionsUrl = ({ gymName, address, latitude, longitude, mapUrl }: BranchPlace) => {
  if (latitude != null && longitude != null) {
    return `https://www.google.com/maps/dir/?api=1&destination=${latitude},${longitude}`;
  }
  if (mapUrl) return mapUrl;
  return address ? mapsUrl(gymName, address) : undefined;
};

export const whatsappUrl = (number: string, gymName: string, text: string) =>
  `https://wa.me/91${number}?text=${encodeURIComponent(text.replace('{gym}', gymName))}`;

interface GymWelcomeProps {
  gymName: string;
  branchName?: string;
  page: PublicGymPage;
  /** The sticky Join button; omitted in the owner's preview. */
  joinAction?: ReactNode;
  /** "Want to join?" enquiry form (#18), on the public page while the branch accepts enquiries. */
  enquiry?: ReactNode;
  /** Owner preview: links are shown but the SYNO footer link does not navigate away. */
  preview?: boolean;
}

/**
 * The gym welcome page a branch QR opens (Design.md 8.9, add-on W1): only what the owner published,
 * phone-first, premium but calm. Shared by the public join route and the owner's live preview.
 */
export const GymWelcome = ({ gymName, branchName, page, joinAction, enquiry, preview = false }: GymWelcomeProps) => {
  const { t } = useTranslation();
  const photos = page.photos ?? [];
  const [cover, ...gallery] = photos;
  const status = openNow(page.openingHours);
  const external = { target: '_blank', rel: 'noopener noreferrer nofollow' } as const;
  const directions = directionsUrl({
    gymName,
    address: page.branchAddress,
    latitude: page.branchLatitude,
    longitude: page.branchLongitude,
    mapUrl: page.branchMapUrl,
  });
  const contacts: { key: string; href: string; icon: ReactNode; label: string }[] = [
    ...(page.branchPhone ? [{ key: 'call', href: `tel:+91${page.branchPhone}`, icon: <PhoneOutlined />, label: t('welcome.call') }] : []),
    ...(page.whatsapp
      ? [{ key: 'wa', href: whatsappUrl(page.whatsapp, gymName, t('welcome.whatsappText')), icon: <WhatsAppOutlined />, label: t('welcome.whatsapp') }]
      : []),
    ...(directions ? [{ key: 'map', href: directions, icon: <EnvironmentOutlined />, label: t('welcome.directions') }] : []),
    ...(page.instagram
      ? [{ key: 'ig', href: `https://instagram.com/${encodeURIComponent(page.instagram)}`, icon: <InstagramOutlined />, label: t('welcome.instagram') }]
      : []),
    ...(page.website ? [{ key: 'web', href: page.website, icon: <GlobalOutlined />, label: t('welcome.website') }] : []),
  ];

  return (
    <article className="pp-welcome" aria-label={t('welcome.label', { gym: gymName })}>
      <header className={`pp-welcome__hero${cover ? ' pp-welcome__hero--photo' : ''}`}>
        {cover && <img className="pp-welcome__cover" src={cover.url} alt={cover.caption || t('welcome.photoAlt', { gym: gymName, n: 1 })} />}
        <div className="pp-welcome__identity">
          <span className="pp-welcome__logo">
            {page.logoUrl ? <img src={page.logoUrl} alt="" /> : <Logo wordmark={false} size={36} />}
          </span>
          <div className="pp-welcome__names">
            <h1 className="pp-welcome__gym">{gymName}</h1>
            {branchName && <p className="pp-welcome__branch">{branchName}</p>}
          </div>
        </div>
      </header>

      {page.tagline && <p className="pp-welcome__tagline">{page.tagline}</p>}

      {status && (
        <p className={`pp-welcome__now pp-welcome__now--${status.open ? 'open' : 'closed'}`}>
          <ClockCircleOutlined aria-hidden="true" />
          {status.open
            ? t('welcome.openNow', { closes: status.today.closes })
            : status.today.closed
              ? t('welcome.closedToday')
              : t('welcome.closedNow', { opens: status.today.opens })}
        </p>
      )}

      {page.offer && (
        <section className="pp-welcome__offer" aria-label={t('welcome.offer')}>
          <GiftOutlined aria-hidden="true" className="pp-welcome__offer-icon" />
          <div>
            <p className="pp-welcome__offer-title">{page.offer.title}</p>
            {page.offer.details && <p className="pp-welcome__offer-details">{page.offer.details}</p>}
            {page.offer.endsOn && <p className="pp-welcome__offer-ends">{t('welcome.offerEnds', { date: formatDay(page.offer.endsOn) })}</p>}
          </div>
        </section>
      )}

      <nav className="pp-welcome__contacts" aria-label={t('welcome.contact')}>
        {contacts.map((c) => (
          <a key={c.key} className="pp-welcome__contact pp-pressable" href={c.href} {...(c.key === 'call' ? {} : external)}>
            <span className="pp-welcome__contact-icon" aria-hidden="true">
              {c.icon}
            </span>
            <span>{c.label}</span>
          </a>
        ))}
      </nav>

      {page.welcomeMessage && (
        <section className="pp-welcome__section">
          <h2 className="pp-welcome__h2">{t('welcome.messageFrom', { gym: gymName })}</h2>
          <blockquote className="pp-welcome__quote">{page.welcomeMessage}</blockquote>
        </section>
      )}

      {page.about && (
        <section className="pp-welcome__section">
          <h2 className="pp-welcome__h2">{t('welcome.about')}</h2>
          <p className="pp-welcome__about">{page.about}</p>
        </section>
      )}

      {!!page.facilities?.length && (
        <section className="pp-welcome__section">
          <h2 className="pp-welcome__h2">{t('welcome.facilities')}</h2>
          <ul className="pp-welcome__chips">
            {page.facilities.map((f) => (
              <li key={f} className="pp-welcome__chip">
                <span aria-hidden="true">{FACILITY_ICONS[f]}</span>
                {t(`welcome.facility.${f}`)}
              </li>
            ))}
          </ul>
        </section>
      )}

      {!!page.plans?.length && (
        <section className="pp-welcome__section">
          <h2 className="pp-welcome__h2">{t('welcome.plans')}</h2>
          <ul className="pp-welcome__plans">
            {page.plans.map((p) => (
              <li key={`${p.name}-${p.durationDays}`} className="pp-welcome__plan">
                <span className="pp-welcome__plan-name">{p.name}</span>
                <span className="pp-welcome__plan-days">{t('welcome.days', { count: p.durationDays })}</span>
                <span className="pp-welcome__plan-price">{p.price != null ? formatCurrency(p.price) : t('welcome.askPrice')}</span>
                {p.description && <p className="pp-welcome__plan-text pp-plan-description">{p.description}</p>}
                {!!p.benefits?.length && <BenefitList benefits={p.benefits} className="pp-welcome__plan-text" />}
              </li>
            ))}
          </ul>
        </section>
      )}

      {page.openingHours?.length === 7 && (
        <section className="pp-welcome__section">
          <h2 className="pp-welcome__h2">{t('welcome.hours')}</h2>
          <dl className="pp-welcome__hours">
            {page.openingHours.map((d) => (
              <div key={d.day} className={`pp-welcome__hour${status?.today.day === d.day ? ' pp-welcome__hour--today' : ''}`}>
                <dt>{t(`welcome.day.${d.day}`)}</dt>
                <dd>{d.closed ? t('welcome.closed') : `${d.opens} – ${d.closes}`}</dd>
              </div>
            ))}
          </dl>
        </section>
      )}

      {page.branchAddress && (
        <section className="pp-welcome__section">
          <h2 className="pp-welcome__h2">{t('welcome.address')}</h2>
          <p className="pp-welcome__about">{page.branchAddress}</p>
          {directions && (
            <a className="pp-welcome__directions" href={directions} {...external}>
              <EnvironmentOutlined aria-hidden="true" /> {t('welcome.getDirections')}
            </a>
          )}
        </section>
      )}

      {gallery.length > 0 && (
        <section className="pp-welcome__section">
          <h2 className="pp-welcome__h2">{t('welcome.gallery')}</h2>
          <ul className="pp-welcome__gallery">
            {gallery.map((p, i) => (
              <li key={p.url}>
                <figure>
                  <img src={p.url} alt={p.caption || t('welcome.photoAlt', { gym: gymName, n: i + 2 })} loading="lazy" />
                  {p.caption && <figcaption>{p.caption}</figcaption>}
                </figure>
              </li>
            ))}
          </ul>
        </section>
      )}

      {enquiry}

      <aside className="pp-welcome__powered" aria-label={t('welcome.poweredLabel')}>
        <Logo size={22} />
        <p>{t('welcome.poweredBody')}</p>
        <a
          href={`/?ref=${encodeURIComponent(page.gymCode ?? '')}`}
          className="pp-welcome__powered-link"
          {...(preview ? { onClick: (e: MouseEvent) => e.preventDefault() } : {})}
        >
          {t('welcome.poweredLink')}
        </a>
      </aside>

      {joinAction}
    </article>
  );
};
