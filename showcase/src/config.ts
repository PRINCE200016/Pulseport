/**
 * Everything to fill in before sharing the link. Placeholders are marked TODO; the page works
 * with them. Optional blocks (pricing, testimonials, logos, founder note) stay hidden while empty:
 * add only real, permitted content there.
 */
export const config = {
  /**
   * This showcase's own address (no trailing slash), for the canonical link, og:url and the absolute
   * social image. TODO: set it to the showcase's Vercel URL once that project exists. While empty, a
   * Vercel build uses the project's production domain automatically; a local build leaves out
   * canonical/og:url and uses a relative og:image. Never the app's domain: og-image.png is not there.
   */
  SITE_URL: '',
  /** The live SYNO app, for "Open the app" links. */
  APP_URL: 'https://pulseport-rho.vercel.app',
  brand: 'SYNO',
  contact: {
    /** WhatsApp number with country code, digits only, e.g. 919876543210; empty hides WhatsApp */
    whatsapp: '',
    /** Shown and dialled as is; empty hides the call button */
    phone: '',
    /** Demo requests go here (mailto) unless a WhatsApp number is set */
    email: 'arjunrajawat69@gmail.com',
  },
  /** Footer links; empty hides the link */
  privacyUrl: '', // TODO
  termsUrl: '', // TODO
  /** Price cards; empty hides the pricing section. */
  pricing: [] as { name: string; price: string; per?: string; points: string[]; highlight?: boolean }[],
  /** Real quotes from real gyms, with their permission; empty hides the block. */
  testimonials: [] as { quote: string; name: string; gym: string; city?: string }[],
  /** Real customer gym names (and optional logo files in /public/logos); empty hides the strip. */
  logos: [] as { name: string; src?: string }[],
  /** A short note from the founder; empty hides it. */
  founderNote: null as null | { text: string; name: string; role: string },
};

/** wa.me link with the demo request text. */
export const whatsappLink = (text: string) => `https://wa.me/${config.contact.whatsapp}?text=${encodeURIComponent(text)}`;

export const mailLink = (subject: string, body: string) =>
  `mailto:${config.contact.email}?subject=${encodeURIComponent(subject)}&body=${encodeURIComponent(body)}`;

/** Where "Book a free demo" goes: WhatsApp when a number is set, otherwise a prefilled email. */
export const demoLink = (m: { whatsapp: string; subject: string; body: string }) =>
  config.contact.whatsapp
    ? { href: whatsappLink(m.whatsapp), external: true }
    : { href: mailLink(m.subject, m.body), external: false };
