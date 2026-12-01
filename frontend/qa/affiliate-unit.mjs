import test from 'node:test';
import assert from 'node:assert/strict';
import { validateStoreUrl } from '../src/features/affiliate/services/catalog.js';
import { campaignStatus, products, money } from '../src/features/affiliate/mocks/catalog.js';
import { buildWhatsAppMessage, buildWhatsAppShareUrl } from '../src/features/affiliate/utils/whatsappSharing.js';
import { resolvePostAuthRoute } from '../src/utils/authRedirect.js';
test('store conversion fails closed without approved domains', () => {
 assert.throws(() => validateStoreUrl('https://store.example/products/tote', ''), /not configured/);
});
test('store URL validation rejects credential, suffix, protocol and path confusion', () => {
 const domain = 'store.example';
 for (const value of ['https://store.example.evil.test/products/tote','http://store.example/products/tote','https://someone@store.example/products/tote','https://store.example:8443/products/tote','https://store.example/orders/tote','https://store.example/products/','javascript:alert(1)','garbage']) assert.throws(() => validateStoreUrl(value, domain), value);
 assert.equal(validateStoreUrl('https://store.example/products/tote?token=discard#discard', domain), 'https://store.example/products/tote');
});
test('campaign status includes both date boundaries', () => {
 const campaign={start:'2026-11-01',end:'2026-11-30'};
 assert.equal(campaignStatus(campaign,'2026-10-31'),'Upcoming');
 assert.equal(campaignStatus(campaign,'2026-11-01'),'Live');
 assert.equal(campaignStatus(campaign,'2026-11-30'),'Live');
 assert.equal(campaignStatus(campaign,'2026-12-01'),'Ended');
});
test('WhatsApp shares include sample product details without claiming a verified offer or live tracking', () => {
 const product = products[0];
 const link = 'https://zaylope.example/affiliate/store?product=tote&demo=1';
 const message = buildWhatsAppMessage(product, link);
 assert.match(message, new RegExp(product.name));
 assert.match(message, new RegExp(`Sample price: ${money(product.price)}`));
 assert.match(message, /illustrative; not a verified offer/);
 assert.match(message, /Demonstration link \(no live affiliate tracking\)/);
 assert.ok(message.includes(link));
});
test('verified prices are identified only when the catalog explicitly marks them verified', () => {
 const product = { ...products[0], priceVerified: true };
 assert.match(buildWhatsAppMessage(product, 'https://zaylope.example/demo'), new RegExp(`Offer price: ${money(product.price)}`));
});
test('WhatsApp sharing uses a URL-encoded wa.me text parameter', () => {
 const product = { ...products[0], name: 'A & B: everyday tote' };
 const link = 'https://zaylope.example/affiliate/store?product=tote&demo=1';
 const shareUrl = new URL(buildWhatsAppShareUrl(product, link));
 assert.equal(shareUrl.origin, 'https://wa.me');
 assert.equal(shareUrl.pathname, '/');
 assert.equal(shareUrl.searchParams.get('text'), buildWhatsAppMessage(product, link));
});
test('WhatsApp share generation rejects missing product names and links', () => {
 assert.throws(() => buildWhatsAppShareUrl({ price: 5 }, 'https://zaylope.example/demo'), /product name/);
 assert.throws(() => buildWhatsAppShareUrl(products[0], ' '), /product link/);
});
test('active sessions reach affiliate while membership overview stays available', () => {
 assert.equal(resolvePostAuthRoute('DASHBOARD'), '/affiliate');
 assert.equal(resolvePostAuthRoute('MEMBERSHIP_OVERVIEW'), '/welcome');
 assert.equal(resolvePostAuthRoute('STATUS'), '/register?step=4');
 assert.equal(resolvePostAuthRoute('unknown'), '/register');
});
