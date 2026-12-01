import { money } from '../mocks/catalog.js';

export function buildWhatsAppMessage(product, affiliateUrl) {
  if (!product || typeof product.name !== 'string' || !product.name.trim()) {
    throw new TypeError('A product name is required to create a WhatsApp message.');
  }
  if (typeof affiliateUrl !== 'string' || !affiliateUrl.trim()) {
    throw new TypeError('A product link is required to create a WhatsApp message.');
  }

  const hasPrice = Number.isFinite(product.price) && product.price >= 0;
  const price = hasPrice
    ? product.priceVerified === true
      ? `Offer price: ${money(product.price)}.`
      : `Sample price: ${money(product.price)} (illustrative; not a verified offer).`
    : '';
  return [
    product.name.trim(),
    price,
    `Demonstration link (no live affiliate tracking): ${affiliateUrl}`,
  ].filter(Boolean).join('\n');
}

export function buildWhatsAppShareUrl(product, affiliateUrl) {
  return `https://wa.me/?text=${encodeURIComponent(buildWhatsAppMessage(product, affiliateUrl))}`;
}
