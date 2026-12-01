import { useEffect, useRef, useState } from 'react';
import API from '../../../../Services/api';
import Dialog from '../Dialog';
import PromotionCarousel from './PromotionCarousel';
import { dailyPromotions } from '../../data/dailyPromotions';
import '../../styles/dailyPromotion.css';

const endpoint = '/applicants/me/promotions/daily';

export default function DailyPromotion({ ready, memberId, onOpenChange }) {
  const [delivery, setDelivery] = useState(null);
  const [closing, setClosing] = useState(false);
  const [hidden, setHidden] = useState(document.hidden);
  const attempted = useRef(false);
  const visible = useRef(false);
  const closeTimer = useRef(null);
  const acknowledge = useRef(false);

  useEffect(() => {
    const update = () => setHidden(document.hidden);
    document.addEventListener('visibilitychange', update);
    return () => document.removeEventListener('visibilitychange', update);
  }, []);

  useEffect(() => {
    if (!ready || hidden || attempted.current) return;
    let alive = true;
    let timer;
    const controller = new AbortController();
    const usable = () => alive && !document.hidden && !document.querySelector('dialog[open]');
    async function prepare() {
      try {
        await Promise.all(dailyPromotions.map(p => new Promise((resolve, reject) => {
          const image = new Image(); image.src = p.image;
          image.decode().then(resolve, reject);
        })));
        if (!alive) return;
        timer = setTimeout(async () => {
          if (!usable()) return;
          attempted.current = true;
          try {
            const { data: claim } = await API.post(`${endpoint}/claim`, {}, { signal: controller.signal, timeout: 5000 });
            if (!claim.eligible || !usable()) return;
            const token = { token: claim.token, day: claim.day };
            const started = performance.now();
            const { data: authorization } = await API.post(`${endpoint}/authorize`, token, { signal: controller.signal, timeout: 5000 });
            const remaining = authorization.remainingDayMs - (performance.now() - started);
            if (!authorization.authorized || remaining <= 0 || !usable()) return;
            visible.current = true;
            setDelivery({ ...token, expires: performance.now() + remaining });
            onOpenChange(true);
          } catch { /* Optional promotion failure must never block the dashboard. */ }
        }, 1300);
      } catch { /* Artwork unavailable: skip this visit without claiming a display. */ }
    }
    prepare();
    return () => { alive = false; clearTimeout(timer); controller.abort(); };
  }, [ready, hidden, memberId, onOpenChange]);

  useEffect(() => {
    if (!delivery) return;
    // Dialog's layout effect has opened the native dialog before this passive effect.
    if (!acknowledge.current) {
      acknowledge.current = true;
      API.post(`${endpoint}/displayed`, { token: delivery.token, day: delivery.day }, { timeout: 5000 }).catch(() => {});
    }
    const expire = () => {
      if (performance.now() >= delivery.expires) { setDelivery(null); visible.current = false; onOpenChange(false); }
    };
    const timer = setTimeout(expire, Math.max(0, delivery.expires - performance.now()));
    document.addEventListener('visibilitychange', expire);
    window.addEventListener('pageshow', expire);
    return () => { clearTimeout(timer); document.removeEventListener('visibilitychange', expire); window.removeEventListener('pageshow', expire); };
  }, [delivery, onOpenChange]);

  useEffect(() => () => {
    clearTimeout(closeTimer.current);
    if (visible.current) onOpenChange(false);
  }, [onOpenChange]);

  const close = () => {
    if (closing) return;
    setClosing(true);
    closeTimer.current = setTimeout(() => { setDelivery(null); visible.current = false; onOpenChange(false); },
      matchMedia('(prefers-reduced-motion: reduce)').matches ? 0 : 350);
  };
  if (!delivery) return null;
  return <Dialog title="Daily promotions" hideTitle onClose={close} className={`af-daily-dialog${closing ? ' af-daily-closing' : ''}`}>
    {titleId => <PromotionCarousel promotions={dailyPromotions} single titleId={titleId} interval={5000} suspended={closing} onNavigate={close}/>}
  </Dialog>;
}
