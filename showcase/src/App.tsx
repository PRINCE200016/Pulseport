import { createContext, useCallback, useContext, useEffect, useLayoutEffect, useRef, useState, type ReactNode } from 'react';
import { config, demoLink, whatsappLink } from './config';
import { faq, features, fit, hero, india, nav, steps, tour, trust, ui, type Device, type Feature, type L, type Shot } from './content';

type Lang = 'en' | 'hi';
const LangContext = createContext<Lang>('en');
const useT = () => {
  const lang = useContext(LangContext);
  return (l: L) => l[lang];
};

/** Pixel size of the captured files (scripts/capture.mjs), so the browser reserves the space. */
const SIZE: Record<Device, { w: number; h: number }> = { desktop: { w: 1440, h: 900 }, mobile: { w: 780, h: 1688 } };
/** Smaller copies (scripts/variants.mjs) for phones and small frames. */
const SMALL: Record<Device, number> = { desktop: 720, mobile: 390 };
const SIZES: Record<Device, string> = { desktop: '(min-width: 960px) 720px, 100vw', mobile: '(min-width: 960px) 280px, 60vw' };
export const shotSrc = (key: string, device: Device, width?: number) => `/shots/${key}-${device}${width ? `-${width}` : ''}.webp`;

const read = (k: string) => {
  try {
    return localStorage.getItem(k);
  } catch {
    return null;
  }
};
const write = (k: string, v: string) => {
  try {
    localStorage.setItem(k, v);
  } catch {
    /* private mode: the choice just is not remembered */
  }
};

type Open = (shot: Shot, device: Device) => void;
/** useLayoutEffect in the browser, nothing during the build-time prerender. */
const useIsoLayoutEffect = typeof window === 'undefined' ? () => undefined : useLayoutEffect;

/** True on phone-width screens; the prerendered HTML is the wide layout. */
function useNarrow() {
  const query = '(max-width: 720px)';
  // Starts wide like the prerendered HTML (so hydration matches), then follows the screen
  const [narrow, setNarrow] = useState(false);
  useEffect(() => {
    if (typeof matchMedia !== 'function') return;
    const mq = matchMedia(query);
    const on = () => setNarrow(mq.matches);
    on();
    mq.addEventListener?.('change', on);
    return () => mq.removeEventListener?.('change', on);
  }, []);
  return narrow;
}
const LightboxContext = createContext<Open>(() => undefined);

/** Fades a block in once when it scrolls into view. Reduced motion is handled in CSS. */
function Reveal({ as = 'div', className = '', id, children }: { as?: 'div' | 'article' | 'li'; className?: string; id?: string; children: ReactNode }) {
  const ref = useRef<HTMLElement | null>(null);
  useIsoLayoutEffect(() => {
    const el = ref.current;
    if (!el) return;
    // Already on screen (or no observer): show at once, before the first paint, so nothing is ever cut mid-fade
    if (typeof IntersectionObserver === 'undefined' || el.getBoundingClientRect().top < window.innerHeight) {
      el.classList.add('is-in', 'is-instant');
      return;
    }
    el.classList.add('is-armed');
    const io = new IntersectionObserver(
      (entries) => {
        if (entries.some((e) => e.isIntersecting)) {
          el.classList.add('is-in');
          io.disconnect();
        }
      },
      { rootMargin: '0px 0px -8% 0px' },
    );
    io.observe(el);
    return () => io.disconnect();
  }, []);
  const props = { ref: (el: HTMLElement | null) => void (ref.current = el), className: `reveal ${className}`.trim(), id };
  if (as === 'article') return <article {...props}>{children}</article>;
  if (as === 'li') return <li {...props}>{children}</li>;
  return <div {...props}>{children}</div>;
}

function Logo() {
  return (
    <span className="logo">
      <svg width="28" height="28" viewBox="0 0 32 32" aria-hidden="true">
        <circle cx="16" cy="16" r="12" fill="none" stroke="currentColor" strokeWidth="4" opacity=".2" />
        <path d="M16 4a12 12 0 0 1 12 12" fill="none" stroke="var(--brand)" strokeWidth="4" strokeLinecap="round" />
        <circle cx="16" cy="16" r="4" fill="var(--brand)" />
      </svg>
      <span className="logo__word">{config.brand}</span>
    </span>
  );
}

function ShotImage({ shot, device, eager = false }: { shot: Shot; device: Device; eager?: boolean }) {
  const t = useT();
  const [failed, setFailed] = useState(false);
  const { w, h } = SIZE[device];
  useEffect(() => setFailed(false), [shot.key, device]);
  if (failed)
    return (
      <span className="shot-missing" style={{ aspectRatio: `${w} / ${h}` }} role="img" aria-label={t(shot.label)}>
        <span>{t(ui.comingSoon)}</span>
      </span>
    );
  return (
    <img
      src={shotSrc(shot.key, device)}
      srcSet={`${shotSrc(shot.key, device, SMALL[device])} ${SMALL[device]}w, ${shotSrc(shot.key, device)} ${w}w`}
      sizes={SIZES[device]}
      width={w}
      height={h}
      alt={t(shot.label)}
      loading={eager ? 'eager' : 'lazy'}
      decoding="async"
      onError={() => setFailed(true)}
    />
  );
}

/** A laptop or phone frame around a screenshot; a click opens it larger. */
function Frame({ shot, device, eager, tabIndex }: { shot: Shot; device: Device; eager?: boolean; tabIndex?: number }) {
  const t = useT();
  const open = useContext(LightboxContext);
  return (
    <button type="button" tabIndex={tabIndex} className={`device device--${device}`} onClick={() => open(shot, device)} aria-label={`${t(shot.label)}. ${t(ui.enlarge)}`}>
      <span className="device__screen">
        <ShotImage shot={shot} device={device} eager={eager} />
      </span>
    </button>
  );
}

function Lightbox({ item, onClose }: { item: { shot: Shot; device: Device } | null; onClose: () => void }) {
  const t = useT();
  const closeRef = useRef<HTMLButtonElement>(null);
  useEffect(() => {
    if (!item) return;
    const prev = document.activeElement as HTMLElement | null;
    closeRef.current?.focus();
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') onClose();
      if (e.key === 'Tab') {
        e.preventDefault();
        closeRef.current?.focus();
      }
    };
    document.addEventListener('keydown', onKey);
    document.body.style.overflow = 'hidden';
    return () => {
      document.removeEventListener('keydown', onKey);
      document.body.style.overflow = '';
      prev?.focus();
    };
  }, [item, onClose]);
  if (!item) return null;
  return (
    <div className="lightbox" role="dialog" aria-modal="true" aria-label={t(item.shot.label)} onClick={onClose}>
      <figure className={`lightbox__fig lightbox__fig--${item.device}`} onClick={(e) => e.stopPropagation()}>
        <ShotImage shot={item.shot} device={item.device} eager />
        <figcaption>{t(item.shot.label)}</figcaption>
      </figure>
      <button ref={closeRef} type="button" className="lightbox__close" onClick={onClose}>
        {t(ui.close)}
      </button>
    </div>
  );
}

/** "Book a free demo": WhatsApp when configured, otherwise a prefilled email. */
function DemoButton({ className, label }: { className: string; label?: L }) {
  const t = useT();
  const link = demoLink({ whatsapp: t(hero.whatsappText), subject: t(hero.mailSubject), body: t(hero.mailBody) });
  return (
    <a className={className} href={link.href} {...(link.external ? { target: '_blank', rel: 'noopener noreferrer' } : {})}>
      {t(label ?? nav.demo)}
    </a>
  );
}

const SunMoon = ({ dark }: { dark: boolean }) => (
  <svg width="18" height="18" viewBox="0 0 24 24" aria-hidden="true">
    {dark ? (
      <g fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round">
        <circle cx="12" cy="12" r="4" />
        <path d="M12 2v2M12 20v2M4.9 4.9l1.4 1.4M17.7 17.7l1.4 1.4M2 12h2M20 12h2M4.9 19.1l1.4-1.4M17.7 6.3l1.4-1.4" />
      </g>
    ) : (
      <path d="M21 12.8A9 9 0 1 1 11.2 3a7 7 0 0 0 9.8 9.8z" fill="none" stroke="currentColor" strokeWidth="2" strokeLinejoin="round" />
    )}
  </svg>
);

function Header({ lang, setLang, dark, setDark }: { lang: Lang; setLang: (l: Lang) => void; dark: boolean; setDark: (d: boolean) => void }) {
  const t = useT();
  return (
    <header className="header">
      <div className="wrap header__row">
        <a href="#top" className="header__brand" aria-label={config.brand}>
          <Logo />
        </a>
        <nav className="header__nav" aria-label="Main">
          <a href="#tour">{t(nav.tour)}</a>
          <a href="#features">{t(nav.features)}</a>
          <a href="#trust">{t(nav.trust)}</a>
          <a href="#faq">{t(nav.faq)}</a>
          <a href={config.APP_URL}>{t(nav.app)}</a>
        </nav>
        <div className="header__tools">
          <button type="button" className="chip" lang={lang === 'en' ? 'hi' : 'en'} aria-label={t(ui.languageLabel)} onClick={() => setLang(lang === 'en' ? 'hi' : 'en')}>
            {t(ui.language)}
          </button>
          <button type="button" className="icon-btn" aria-label={t(ui.theme)} aria-pressed={dark} onClick={() => setDark(!dark)}>
            <SunMoon dark={dark} />
          </button>
          <DemoButton className="btn btn--primary btn--sm header__cta" />
        </div>
      </div>
    </header>
  );
}

function Hero() {
  const t = useT();
  return (
    <section className="hero" id="top">
      <div className="wrap hero__grid">
        <div className="hero__copy">
          <p className="eyebrow">{t(hero.kicker)}</p>
          <h1>{t(hero.title)}</h1>
          <p className="lead">{t(hero.sub)}</p>
          <div className="ctas">
            <DemoButton className="btn btn--primary" label={hero.cta} />
            <a className="btn btn--ghost" href="#tour">
              {t(hero.secondary)} <span aria-hidden="true">→</span>
            </a>
          </div>
          <ul className="hero__facts">
            {hero.facts.map((f) => (
              <li key={f.en}>{t(f)}</li>
            ))}
          </ul>
        </div>
        <div className="hero__devices">
          <Frame shot={{ key: 'owner-dashboard', label: { en: 'Owner dashboard', hi: 'मालिक डैशबोर्ड' }, devices: ['desktop'] }} device="desktop" eager />
          <Frame shot={{ key: 'member-today', label: { en: 'Member app', hi: 'मेंबर ऐप' }, devices: ['mobile'] }} device="mobile" eager />
        </div>
      </div>
    </section>
  );
}

function Logos() {
  if (!config.logos.length) return null;
  return (
    <section className="logos" aria-label="Gyms">
      <div className="wrap logos__row">
        {config.logos.map((l) => (l.src ? <img key={l.name} src={l.src} alt={l.name} height={32} loading="lazy" /> : <span key={l.name}>{l.name}</span>))}
      </div>
    </section>
  );
}

/** The centre of the page: steps scroll on the left while the matching screen stays in view. */
function Tour() {
  const t = useT();
  const [active, setActive] = useState(0);
  const refs = useRef<(HTMLLIElement | null)[]>([]);
  useEffect(() => {
    if (typeof IntersectionObserver === 'undefined') return;
    const io = new IntersectionObserver(
      (entries) => {
        for (const e of entries) if (e.isIntersecting) setActive(Number((e.target as HTMLElement).dataset.step));
      },
      { rootMargin: '-45% 0px -45% 0px' },
    );
    refs.current.forEach((el) => el && io.observe(el));
    return () => io.disconnect();
  }, []);
  return (
    <section className="section tour" id="tour" aria-labelledby="tour-title">
      <div className="wrap">
        <Reveal className="section__head">
          <h2 id="tour-title">{t(tour.title)}</h2>
          <p className="lead">{t(tour.sub)}</p>
        </Reveal>
        <div className="tour__grid">
          <ol className="tour__steps">
            {tour.steps.map((st, i) => (
              <li
                key={st.shot.key}
                ref={(el) => void (refs.current[i] = el)}
                data-step={i}
                className={`tour__step${i === active ? ' is-active' : ''}`}
              >
                <p className="tour__time">{t(st.time)}</p>
                <h3>{t(st.title)}</h3>
                <p>{t(st.text)}</p>
                <div className="tour__inline">
                  <Frame shot={st.shot} device={st.device} />
                </div>
              </li>
            ))}
          </ol>
          <div className="tour__stage" aria-hidden="true">
            <div className="tour__sticky">
              {tour.steps.map((st, i) => (
                <div key={st.shot.key} className={`tour__frame tour__frame--${st.device}${i === active ? ' is-active' : ''}`}>
                  <Frame shot={st.shot} device={st.device} tabIndex={-1} />
                </div>
              ))}
            </div>
          </div>
        </div>
      </div>
    </section>
  );
}

function FeatureBlock({ f, flip }: { f: Feature; flip: boolean }) {
  const t = useT();
  const [idx, setIdx] = useState(0);
  const [pref, setPref] = useState<Device>('desktop');
  const shot = f.shots[idx];
  const device: Device = shot.devices.includes(pref) ? pref : shot.devices[0];
  return (
    <Reveal as="article" className={`feature${flip ? ' feature--flip' : ''}`} id={`f-${f.id}`}>
      <div className="feature__copy">
        <p className="eyebrow">{t(f.eyebrow)}</p>
        <h3>{t(f.title)}</h3>
        <dl className="pwo">
          <div>
            <dt>{t(ui.problem)}</dt>
            <dd>{t(f.problem)}</dd>
          </div>
          <div>
            <dt>{t(ui.what)}</dt>
            <dd>{t(f.what)}</dd>
          </div>
          <div className="pwo__outcome">
            <dt>{t(ui.outcome)}</dt>
            <dd>{t(f.outcome)}</dd>
          </div>
        </dl>
      </div>
      <div className="feature__media">
        <div className="feature__controls">
          {f.shots.length > 1 && (
            <div className="tabs" role="group" aria-label={t(f.eyebrow)}>
              {f.shots.map((s, i) => (
                <button key={s.key} type="button" className="tab" aria-pressed={i === idx} onClick={() => setIdx(i)}>
                  {t(s.label)}
                </button>
              ))}
            </div>
          )}
          {shot.devices.length > 1 && (
            <div className="seg" role="group" aria-label={`${t(ui.desktop)} / ${t(ui.mobile)}`}>
              {(['desktop', 'mobile'] as Device[]).map((d) => (
                <button key={d} type="button" aria-pressed={device === d} onClick={() => setPref(d)}>
                  {t(d === 'desktop' ? ui.desktop : ui.mobile)}
                </button>
              ))}
            </div>
          )}
        </div>
        <div className={`feature__stage feature__stage--${device}`}>
          <Frame shot={shot} device={device} />
        </div>
      </div>
    </Reveal>
  );
}

/** Phone layout: one row per feature; the open one shows its outcome, the copy and one screenshot. */
function FeatureRow({ f, open, onToggle }: { f: Feature; open: boolean; onToggle: () => void }) {
  const t = useT();
  const shot = f.shots[0];
  const device: Device = shot.devices.includes('mobile') ? 'mobile' : 'desktop';
  const panel = `fp-${f.id}`;
  return (
    <article className={`frow${open ? ' is-open' : ''}`} id={`f-${f.id}`}>
      <h3>
        <button type="button" className="frow__head" aria-expanded={open} aria-controls={panel} onClick={onToggle}>
          <span className="eyebrow">{t(f.eyebrow)}</span>
          <span className="frow__title">{t(f.title)}</span>
          <span className="frow__icon" aria-hidden="true" />
        </button>
      </h3>
      <div id={panel} className="frow__panel" hidden={!open}>
        <p className="frow__what">{t(f.what)}</p>
        <p className="frow__outcome">{t(f.outcome)}</p>
        <div className={`feature__stage feature__stage--${device}`}>
          <Frame shot={shot} device={device} />
        </div>
      </div>
    </article>
  );
}

/**
 * True after the reader's first scroll, touch or key press, or once the element is on screen (a link to
 * #features). Lets below-the-fold work wait until someone is actually reading.
 */
function useEngaged(ref: { current: HTMLElement | null }) {
  const [engaged, setEngaged] = useState(false);
  useEffect(() => {
    if (engaged) return;
    const on = () => setEngaged(true);
    const events = ['scroll', 'touchstart', 'keydown', 'pointerdown'] as const;
    for (const e of events) window.addEventListener(e, on, { passive: true, once: true });
    const el = ref.current;
    const io = typeof IntersectionObserver === 'undefined' || !el ? null : new IntersectionObserver((en) => en.some((x) => x.isIntersecting) && on());
    if (io && el) io.observe(el);
    if (!io) on();
    return () => {
      for (const e of events) window.removeEventListener(e, on);
      io?.disconnect();
    };
  }, [engaged, ref]);
  return engaged;
}

function Features() {
  const t = useT();
  const ref = useRef<HTMLElement | null>(null);
  // The phone layout is swapped in once the reader starts scrolling: no extra work while the page loads
  const isNarrow = useNarrow();
  const engaged = useEngaged(ref);
  const narrow = isNarrow && engaged;
  const [open, setOpen] = useState<string | null>(features[0].id);
  return (
    <section ref={ref} className="section" id="features" aria-labelledby="features-title">
      <div className="wrap">
        <Reveal className="section__head">
          <h2 id="features-title">{t(ui.featuresTitle)}</h2>
          <p className="lead">{t(ui.featuresSub)}</p>
        </Reveal>
        {narrow ? (
          <div className="frows">
            {features.map((f) => (
              <FeatureRow key={f.id} f={f} open={open === f.id} onToggle={() => setOpen(open === f.id ? null : f.id)} />
            ))}
          </div>
        ) : (
          <div className="features">
            {features.map((f, i) => (
              <FeatureBlock key={f.id} f={f} flip={i % 2 === 1} />
            ))}
          </div>
        )}
      </div>
    </section>
  );
}

const Check = () => (
  <svg className="check" width="20" height="20" viewBox="0 0 20 20" aria-hidden="true">
    <circle cx="10" cy="10" r="10" fill="var(--brand-soft)" />
    <path d="M6 10.5l2.5 2.5L14 7.5" fill="none" stroke="var(--brand)" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" />
  </svg>
);

const Checklist = ({ items }: { items: string[] }) => (
  <ul className="checklist">
    {items.map((it) => (
      <li key={it}>
        <Check />
        <span>{it}</span>
      </li>
    ))}
  </ul>
);

function India() {
  const t = useT();
  return (
    <section className="section section--tint" id="india" aria-labelledby="india-title">
      <div className="wrap">
        <Reveal className="section__head">
          <h2 id="india-title">{t(india.title)}</h2>
        </Reveal>
        <ul className="grid3">
          {india.items.map((it) => (
            <Reveal as="li" key={it.title.en} className="card">
              <h3>{t(it.title)}</h3>
              <p>{t(it.text)}</p>
            </Reveal>
          ))}
        </ul>
      </div>
    </section>
  );
}

function TrustAndFit() {
  const t = useT();
  return (
    <section className="section" id="trust" aria-labelledby="trust-title">
      <div className="wrap split">
        <Reveal>
          <h2 id="trust-title">{t(trust.title)}</h2>
          <p className="lead">{t(trust.sub)}</p>
          <Checklist items={trust.items.map(t)} />
        </Reveal>
        <Reveal className="panel" id="fit">
          <h2>{t(fit.title)}</h2>
          <p className="lead">{t(fit.sub)}</p>
          <Checklist items={fit.items.map(t)} />
        </Reveal>
      </div>
    </section>
  );
}

function Steps() {
  const t = useT();
  return (
    <section className="section section--tint" aria-labelledby="steps-title">
      <div className="wrap">
        <Reveal className="section__head">
          <h2 id="steps-title">{t(steps.title)}</h2>
        </Reveal>
        <ol className="grid3 steps">
          {steps.items.map((it, i) => (
            <Reveal as="li" key={it.title.en} className="card">
              <span className="steps__n" aria-hidden="true">
                {i + 1}
              </span>
              <h3>{t(it.title)}</h3>
              <p>{t(it.text)}</p>
            </Reveal>
          ))}
        </ol>
      </div>
    </section>
  );
}

function Testimonials() {
  const t = useT();
  if (!config.testimonials.length) return null;
  return (
    <section className="section" id="testimonials" aria-labelledby="quotes-title">
      <div className="wrap">
        <h2 id="quotes-title" className="section__head">
          {t(ui.testimonialsTitle)}
        </h2>
        <div className="grid3">
          {config.testimonials.map((q) => (
            <figure key={q.name} className="card quote">
              <blockquote>{q.quote}</blockquote>
              <figcaption>
                <strong>{q.name}</strong>, {q.gym}
                {q.city ? `, ${q.city}` : ''}
              </figcaption>
            </figure>
          ))}
        </div>
      </div>
    </section>
  );
}

function Pricing() {
  const t = useT();
  if (!config.pricing.length) return null;
  return (
    <section className="section" id="pricing" aria-labelledby="pricing-title">
      <div className="wrap">
        <h2 id="pricing-title" className="section__head">
          {t(ui.pricingTitle)}
        </h2>
        <div className="grid3">
          {config.pricing.map((p) => (
            <div key={p.name} className={`card price${p.highlight ? ' price--hi' : ''}`}>
              <h3>{p.name}</h3>
              <p className="price__amount">
                {p.price}
                {p.per && <small> / {p.per}</small>}
              </p>
              <Checklist items={p.points} />
            </div>
          ))}
        </div>
      </div>
    </section>
  );
}

function Faq() {
  const t = useT();
  return (
    <section className="section" id="faq" aria-labelledby="faq-title">
      <div className="wrap wrap--narrow">
        <h2 id="faq-title" className="section__head">
          {t(ui.faqTitle)}
        </h2>
        <div className="faq">
          {faq.map((f) => (
            <details key={f.q.en}>
              <summary>{t(f.q)}</summary>
              <p>{t(f.a)}</p>
            </details>
          ))}
        </div>
      </div>
    </section>
  );
}

function Contact() {
  const t = useT();
  const { contact, founderNote } = config;
  return (
    <section className="section" id="contact" aria-labelledby="contact-title">
      <div className="wrap">
        <Reveal className="cta">
          <h2 id="contact-title">{t(ui.contactTitle)}</h2>
          <p className="lead">{t(ui.contactSub)}</p>
          <div className="ctas ctas--center">
            <DemoButton className="btn btn--primary" />
            {contact.phone && (
              <a className="btn btn--ghost" href={`tel:${contact.phone.replace(/\s/g, '')}`}>
                {t(ui.call)} {contact.phone}
              </a>
            )}
            {contact.whatsapp && (
              <a className="btn btn--ghost" href={whatsappLink(t(hero.whatsappText))} target="_blank" rel="noopener noreferrer">
                {t(ui.whatsapp)}
              </a>
            )}
            <a className="btn btn--ghost" href={`mailto:${contact.email}`}>
              {contact.email}
            </a>
          </div>
          {founderNote && (
            <figure className="founder">
              <blockquote>{founderNote.text}</blockquote>
              <figcaption>
                {founderNote.name}, {founderNote.role}
              </figcaption>
            </figure>
          )}
        </Reveal>
      </div>
    </section>
  );
}

function Footer() {
  const t = useT();
  return (
    <footer className="footer">
      <div className="wrap footer__row">
        <div>
          <Logo />
          <p className="muted">{t(ui.footer)}</p>
        </div>
        <nav className="footer__links" aria-label="Footer">
          <a href="#contact">{t(nav.demo)}</a>
          {config.contact.whatsapp && (
            <a href={whatsappLink(t(hero.whatsappText))} target="_blank" rel="noopener noreferrer">
              {t(ui.whatsapp)}
            </a>
          )}
          <a href={config.APP_URL}>{t(nav.app)}</a>
          <a href={`mailto:${config.contact.email}`}>{config.contact.email}</a>
          {config.privacyUrl && <a href={config.privacyUrl}>{t(ui.privacy)}</a>}
          {config.termsUrl && <a href={config.termsUrl}>{t(ui.terms)}</a>}
        </nav>
        <p className="muted footer__copy">
          © {new Date().getFullYear()} {config.brand}
        </p>
      </div>
    </footer>
  );
}

export default function App() {
  // The first render matches the prerendered HTML (English, light icon); the saved choices are applied
  // right after hydration. The colours themselves are already set by the inline script in index.html.
  const [lang, setLangState] = useState<Lang>('en');
  const [dark, setDarkState] = useState(false);
  const [ready, setReady] = useState(false);
  const [box, setBox] = useState<{ shot: Shot; device: Device } | null>(null);
  useEffect(() => {
    if (read('syno-lang') === 'hi') setLangState('hi');
    const saved = read('syno-theme');
    setDarkState(saved ? saved === 'dark' : typeof matchMedia === 'function' && matchMedia('(prefers-color-scheme: dark)').matches);
    setReady(true);
  }, []);
  const setLang = (l: Lang) => {
    setLangState(l);
    write('syno-lang', l);
  };
  const setDark = (d: boolean) => {
    setDarkState(d);
    write('syno-theme', d ? 'dark' : 'light');
  };
  useEffect(() => {
    if (ready) document.documentElement.lang = lang;
  }, [lang, ready]);
  useEffect(() => {
    if (ready) document.documentElement.dataset.theme = dark ? 'dark' : 'light';
  }, [dark, ready]);
  const open = useCallback<Open>((shot, device) => setBox({ shot, device }), []);
  const close = useCallback(() => setBox(null), []);
  return (
    <LangContext.Provider value={lang}>
      <LightboxContext.Provider value={open}>
        <a className="skip" href="#main">
          {ui.skip[lang]}
        </a>
        <Header lang={lang} setLang={setLang} dark={dark} setDark={setDark} />
        <main id="main">
          <Hero />
          <Logos />
          <Tour />
          <Features />
          <India />
          <TrustAndFit />
          <Steps />
          <Testimonials />
          <Pricing />
          <Faq />
          <Contact />
        </main>
        <Footer />
        <Lightbox item={box} onClose={close} />
      </LightboxContext.Provider>
    </LangContext.Provider>
  );
}
