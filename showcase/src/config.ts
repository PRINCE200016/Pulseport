/**
 * Everything to fill in before sharing the link. Placeholders are marked TODO; the page works
 * with them. Optional blocks (pricing, testimonials, logos, founder note) stay hidden while empty:
 * add only real, permitted content there.
 */
export const config = {
  /** The deployed address (no trailing slash). Used for og:url and absolute social image links. */
  SITE_URL: 'https://syno-showcase.example.com', // TODO: the Vercel link once deployed
  brand: 'SYNO',
  contact: {
    /** WhatsApp number with country code, digits only, e.g. 919876543210 */
    whatsapp: '910000000000', // TODO
    /** Shown and dialled as is */
    phone: '+91 00000 00000', // TODO
    email: 'hello@example.com', // TODO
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
