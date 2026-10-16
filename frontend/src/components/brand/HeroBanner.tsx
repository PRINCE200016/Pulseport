import { useState, type ReactNode } from 'react';
import './hero.css';

/**
 * Free-licence gym photos from Unsplash (D46), served by the Unsplash image CDN at the width the
 * screen needs. If a photo does not load, the brand gradient under it stays.
 */
const PHOTOS = {
  signIn: '1517836357463-d25dfeac3438',
  gym: '1534438327276-14e5300c3a48',
  platform: '1593079831268-3381b0db4a77',
  member: '1583454110551-21f2fa2afe61',
} as const;

export type HeroPhoto = keyof typeof PHOTOS;

const WIDTHS = [640, 1080, 1600];
const photoUrl = (id: string, width: number) =>
  `https://images.unsplash.com/photo-${id}?auto=format&fit=crop&q=60&w=${width}`;

/** Data Saver on: keep the gradient and skip the photo. */
const saveData = () =>
  typeof navigator !== 'undefined' && !!(navigator as Navigator & { connection?: { saveData?: boolean } }).connection?.saveData;

/** A decorative photo behind a dark brand overlay; lazy, fades in when loaded. */
export const HeroPhotoLayer = ({ photo, sizes = '100vw' }: { photo: HeroPhoto; sizes?: string }) => {
  const [state, setState] = useState<'loading' | 'loaded' | 'failed'>(() => (saveData() ? 'failed' : 'loading'));
  const id = PHOTOS[photo];
  return (
    <>
      {state !== 'failed' && (
        <img
          className="pp-hero-photo"
          data-loaded={state === 'loaded' || undefined}
          src={photoUrl(id, 1080)}
          srcSet={WIDTHS.map((w) => `${photoUrl(id, w)} ${w}w`).join(', ')}
          sizes={sizes}
          alt=""
          loading="lazy"
          decoding="async"
          referrerPolicy="no-referrer"
          onLoad={() => setState('loaded')}
          onError={() => setState('failed')}
        />
      )}
      <span className="pp-hero-overlay" aria-hidden="true" />
    </>
  );
};

interface HeroBannerProps {
  photo: HeroPhoto;
  children: ReactNode;
  className?: string;
}

/** Dashboard and sign-in header: photo, overlay and white text on top (D46). */
export const HeroBanner = ({ photo, children, className }: HeroBannerProps) => (
  <div className={['pp-hero-banner', className].filter(Boolean).join(' ')}>
    <HeroPhotoLayer photo={photo} sizes="(min-width: 992px) 1100px, 100vw" />
    <div className="pp-hero-banner__content">{children}</div>
  </div>
);
