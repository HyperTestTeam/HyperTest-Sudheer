export const products = [
  { id: 'tote', name: 'Everyday canvas tote', category: 'Lifestyle', price: 699, original: 999, rate: 8, color: '#e9eddf', shape: 'bag', shares: 128 },
  { id: 'headphones', name: 'Studio wireless headphones', category: 'Electronics', price: 2499, original: 3299, rate: 6, color: '#eee7f5', shape: 'headphones', shares: 96 },
  { id: 'bottle', name: 'Insulated everyday bottle', category: 'Lifestyle', price: 899, original: 1199, rate: 8, color: '#e1efec', shape: 'bottle', shares: 84 },
  { id: 'lamp', name: 'Soft glow desk lamp', category: 'Home', price: 1599, original: 1999, rate: 7, color: '#f6ecda', shape: 'lamp', shares: 72 },
  { id: 'speaker', name: 'Pocket portable speaker', category: 'Electronics', price: 1299, original: 1799, rate: 6, color: '#e6e9f3', shape: 'speaker', shares: 63 },
  { id: 'planter', name: 'Little green ceramic planter', category: 'Home', price: 549, original: 799, rate: 8, color: '#f0e4dc', shape: 'plant', shares: 51 },
];
export const tutorials = [
  ['What is ZayloPe?', 'Discover products from Zaylo, share them with your audience, and follow eligible purchases. An active membership gives you access to the affiliate platform.'],
  ['Create your first link', 'Open Link Converter and paste an approved Zaylo product URL. Current links are demonstrations; live tracking will require catalog and affiliate APIs.'],
  ['Share something you love', 'Choose a product, review its preview and share through WhatsApp, Telegram or your device share menu. Always disclose affiliate relationships.'],
  ['Understand your earnings', 'Pending commissions await validation. Approved commissions meet the applicable purchase conditions. Redemption will require the future payout service.'],
  ['How commissions work', 'Commission depends on qualifying orders, cancellations, returns and the applicable campaign terms. Sample rates are illustrative and earnings are not guaranteed.'],
];
export const initialNotifications = [
  { id: 1, title: 'Your discovery space is ready', text: 'Explore the demonstration product collection and try sharing.', read: false },
  { id: 2, title: 'Learn before your first share', text: 'Visit the Learning Centre for links, disclosures and commission guidance.', read: false },
  { id: 3, title: 'Sample earnings update', text: 'This is a demonstration notification, not an actual commission.', read: true },
];
export const campaigns = [
  { id: 'everyday', name: 'Everyday favourites', category: 'Lifestyle', start: '2026-11-01', end: '2026-11-30', product: 'tote' },
  { id: 'sound', name: 'A little more sound', category: 'Electronics', start: '2026-12-01', end: '2026-12-15', product: 'headphones' },
  { id: 'home', name: 'Make room for comfort', category: 'Home', start: '2026-10-01', end: '2026-10-31', product: 'lamp' },
];
export const money = value => new Intl.NumberFormat('en-IN', { style: 'currency', currency: 'INR', maximumFractionDigits: 0 }).format(value);
export function campaignStatus(campaign, today = new Date().toLocaleDateString('en-CA', { timeZone: 'Asia/Kolkata' })) {
  return today < campaign.start ? 'Upcoming' : today > campaign.end ? 'Ended' : 'Live';
}
