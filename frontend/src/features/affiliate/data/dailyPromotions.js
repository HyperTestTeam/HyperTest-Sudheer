import { promotions } from '../mocks/promotions';

export const dailyPromotions = [
  { ...promotions.find(p => p.id === 'trending-collections'), title: 'Discover Trending Products.',
    description: 'Explore original sample collections and find something worth sharing with your community.',
    cta: 'Browse sample products', image: '/affiliate/onboarding/onboarding-discover.svg' },
  { ...promotions.find(p => p.id === 'share-shop-earn'), title: 'Share Smart. Earn More.',
    description: 'Build your sharing confidence with practical guides. Live affiliate links and commission tracking are not connected yet.',
    cta: 'Explore sharing guides', to: 'learning', image: '/affiliate/onboarding/onboarding-create-link.svg' },
  { ...promotions.find(p => p.id === 'links-earnings'), title: 'Track Your Affiliate Earnings.',
    description: 'Learn how pending, approved and redeemed commissions work. The current earnings screen contains demonstration data.',
    cta: 'Preview sample earnings', to: 'earnings', image: '/affiliate/onboarding/onboarding-share-earn.svg' },
];
