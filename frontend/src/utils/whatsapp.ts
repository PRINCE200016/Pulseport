/**
 * A wa.me link that opens WhatsApp with the message ready to send (D50). Indian mobile numbers are
 * stored as 10 digits; WhatsApp needs the country code.
 */
export const whatsappLink = (phone: string | null | undefined, text: string) => {
  const digits = (phone ?? '').replace(/\D/g, '');
  const international = digits.length === 10 ? `91${digits}` : digits;
  return `https://wa.me/${international}?text=${encodeURIComponent(text)}`;
};
