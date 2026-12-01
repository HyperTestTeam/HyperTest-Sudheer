import { useCallback, useEffect, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import { ChevronLeft, ChevronRight } from 'lucide-react';
import { promotions as defaultPromotions } from '../../mocks/promotions';

const wrap = (index, count) => (index + count) % count;

export default function PromotionCarousel({ suspended = false, promotions = defaultPromotions, single = false, interval = 1800, titleId, onNavigate }) {
  const viewport = useRef(null);
  const moving = useRef(false);
  const directionRef = useRef(0);
  const pointer = useRef(null);
  const suppressClick = useRef(false);
  const [width, setWidth] = useState(0);
  const [index, setIndex] = useState(0);
  const [direction, setDirection] = useState(0);
  const [drag, setDrag] = useState(0);
  const [keyboardPaused, setKeyboardPaused] = useState(false);
  const [hovered, setHovered] = useState(false);
  const [focused, setFocused] = useState(false);
  const [touching, setTouching] = useState(false);
  const [hidden, setHidden] = useState(document.hidden);
  const [reduced, setReduced] = useState(() => matchMedia('(prefers-reduced-motion: reduce)').matches);
  const count = promotions.length;
  const isDesktop = width >= 960;
  const isTablet = width >= 620 && width < 960;
  const gap = 12;
  const cardWidth = isDesktop
    ? (width - 36) / 3.5
    : isTablet
      ? (width - 24) / 2.5
      : width < 480
        ? width
        : (width - 12) / 1.1;
  const step = cardWidth + gap;
  const canMove = single ? count > 1 : count > 4;
  const autoplayPaused = suspended || keyboardPaused || hovered || focused || touching || hidden || reduced || !canMove;

  const handleCarouselKeyDown = event => {
    if (event.target === event.currentTarget && event.key === ' ') {
      event.preventDefault();
      setKeyboardPaused(current => !current);
      return;
    }
    if (event.key === 'ArrowLeft' || event.key === 'ArrowRight') {
      event.preventDefault();
      advance(event.key === 'ArrowLeft' ? -1 : 1);
    }
  };

  const finish = useCallback(() => {
    if (!moving.current) return;
    moving.current = false;
    setIndex(current => wrap(current + directionRef.current, count));
    setDirection(0);
  }, [count]);

  const advance = useCallback(amount => {
    if (moving.current || !canMove) return;
    if (reduced || single) { setIndex(current => wrap(current + amount, count)); return; }
    moving.current = true;
    directionRef.current = amount;
    setDirection(amount);
  }, [canMove, count, reduced, single]);

  useEffect(() => {
    const observer = new ResizeObserver(entries => setWidth(entries[0].contentRect.width));
    if (viewport.current) observer.observe(viewport.current);
    const media = matchMedia('(prefers-reduced-motion: reduce)');
    const motion = () => { finish(); setReduced(media.matches); };
    const visibility = () => setHidden(document.hidden);
    media.addEventListener('change', motion);
    document.addEventListener('visibilitychange', visibility);
    return () => { observer.disconnect(); media.removeEventListener('change', motion); document.removeEventListener('visibilitychange', visibility); };
  }, [finish]);

  useEffect(() => {
    if (autoplayPaused) return;
    const timer = setInterval(() => advance(1), interval);
    return () => clearInterval(timer);
  }, [advance, autoplayPaused, interval]);

  useEffect(() => {
    if (!direction) return;
    // Recover if resize or a browser interruption suppresses transitionend.
    const fallback = setTimeout(finish, 550);
    return () => clearTimeout(fallback);
  }, [direction, finish]);

  const release = event => {
    if (!pointer.current || pointer.current.id !== event.pointerId) return;
    const distance = event.clientX - pointer.current.x;
    pointer.current = null;
    setDrag(0);
    setTouching(false);
    if (event.currentTarget.hasPointerCapture(event.pointerId)) event.currentTarget.releasePointerCapture(event.pointerId);
    if (Math.abs(distance) > 40) {
      suppressClick.current = true;
      advance(distance < 0 ? 1 : -1);
    }
  };
  // Six unique positions form a rotating buffer so 3.5 visible + incoming slide are always ready.
  const offsets = canMove ? [-1, 0, 1, 2, 3, 4] : promotions.map((_, i) => i);
  const controls = <div className="af-promotion-navigation">
    <div className="af-promotion-controls">
      <button type="button" disabled={!canMove} aria-label="Previous Promotions" onClick={() => advance(-1)}><ChevronLeft size={18}/></button>
      <div className="af-promotion-dots" role="group" aria-label="Choose a promotion">{promotions.map((campaign, i) => <button type="button" key={campaign.id} aria-label={`Promotion ${i + 1}: ${campaign.title}`} aria-current={index === i ? 'true' : undefined} onClick={() => { if (moving.current) finish(); setIndex(i); }}/>)}</div>
      <button type="button" disabled={!canMove} aria-label="Next Promotions" onClick={() => advance(1)}><ChevronRight size={18}/></button>
    </div>
  </div>;
  if (single) {
    const campaign = promotions[index];
    return <section className="af-daily-carousel" role="region" aria-roledescription="carousel" aria-label="Daily promotions" aria-describedby="af-daily-rotation-help" aria-keyshortcuts="Space ArrowLeft ArrowRight" tabIndex={0} data-index={index} data-paused={autoplayPaused}
      onMouseEnter={() => setHovered(true)} onMouseLeave={() => setHovered(false)}
      onFocusCapture={() => setFocused(true)} onBlurCapture={event => { if (!event.currentTarget.contains(event.relatedTarget)) setFocused(false); }}
      onKeyDown={handleCarouselKeyDown}>
      <article className="af-daily-slide" key={campaign.id} aria-roledescription="slide" aria-label={`${index + 1} of ${count}`}>
        <div className="af-daily-copy"><span className="af-daily-kicker">YOUR DAILY DOSE OF DISCOVERY</span><h2 id={titleId}>{campaign.title}</h2><p>{campaign.description}</p><Link className="af-daily-cta" to={`/affiliate/${campaign.to}`} onClick={onNavigate}>{campaign.cta}<span aria-hidden="true"> →</span></Link></div>
        <div className="af-daily-art"><img src={campaign.image} alt={campaign.alt} width="600" height="250"/></div>
      </article>
      <footer className="af-daily-footer">{controls}<button type="button" className="af-daily-later" onClick={onNavigate}>Maybe later</button></footer>
      <span id="af-daily-rotation-help" className="af-sr">Focus or hover over this carousel to pause automatic rotation. Press Space to toggle autoplay while this region is focused. Use the arrow keys to navigate.</span>
      <span className="af-sr" aria-live={focused ? 'polite' : 'off'}>Promotion {index + 1} of {count}{keyboardPaused ? '. Automatic rotation paused.' : ''}</span>
    </section>;
  }
  return <section className="af-promotion-carousel" role="region" aria-roledescription="carousel" aria-label="Promotions" aria-describedby="af-promotion-rotation-help" aria-keyshortcuts="Space ArrowLeft ArrowRight" tabIndex={0} data-index={index} data-paused={autoplayPaused}
    onMouseEnter={() => setHovered(true)} onMouseLeave={() => setHovered(false)}
    onFocusCapture={() => setFocused(true)} onBlurCapture={event => { if (!event.currentTarget.contains(event.relatedTarget)) setFocused(false); }}
    onKeyDown={handleCarouselKeyDown}>
    <h1 className="af-sr">Discover and share with ZayloPe</h1>
    <div className="af-promotion-viewport" ref={viewport}
      onPointerDown={event => {
        if (moving.current || event.button !== 0 || event.target.closest('button')) return;
        suppressClick.current = false;
        pointer.current = { x: event.clientX, id: event.pointerId };
        setTouching(true);
        event.currentTarget.setPointerCapture(event.pointerId);
      }}
      onPointerMove={event => { if (pointer.current?.id === event.pointerId) setDrag(Math.max(-step * .8, Math.min(step * .8, event.clientX - pointer.current.x))); }}
      onPointerUp={release} onPointerCancel={() => { pointer.current = null; setDrag(0); setTouching(false); suppressClick.current = false; }}
      onDragStart={event => event.preventDefault()}
      onClickCapture={event => {
        if (!suppressClick.current) return;
        if (event.detail === 0) { suppressClick.current = false; return; }
        event.preventDefault();
        event.stopPropagation();
        suppressClick.current = false;
      }}>
      <div className="af-promotion-track" style={{ transform: `translate3d(${canMove ? -step - direction * step + drag : 0}px,0,0)`, transition: direction && !reduced ? 'transform 500ms ease-in-out' : 'none', visibility: width ? 'visible' : 'hidden' }}
        onTransitionEnd={event => { if (event.target === event.currentTarget && event.propertyName === 'transform') finish(); }}>
        {offsets.map(offset => {
          const campaign = promotions[wrap(index + offset, count)];
          const visible = !canMove || offset === 0 || (isTablet && offset === 1) || (isDesktop && (offset === 1 || offset === 2));
          return <article key={campaign.id} className={`af-campaign af-campaign-${campaign.tone}`} style={{ width: cardWidth, minWidth: cardWidth, maxWidth: cardWidth }} aria-hidden={!visible} aria-roledescription="slide" aria-label={`${wrap(index + offset, count) + 1} of ${count}`}>
            <Link tabIndex={visible ? 0 : -1} to={`/affiliate/${campaign.to}`} className="af-campaign-link" aria-label={`${campaign.title} — ${campaign.cta}`} draggable={false}>
              <img src={`/affiliate/banners/${campaign.id}.webp`} alt={campaign.alt} width="1356" height="750" loading={offset === 0 ? 'eager' : 'lazy'} draggable="false"/>
            </Link>
          </article>;
        })}
      </div>
    </div>
    {controls}
    <span id="af-promotion-rotation-help" className="af-sr">Focus or hover over this carousel to pause automatic rotation. Press Space to toggle autoplay while this region is focused. Use the arrow keys to navigate.</span>
    <span className="af-sr" aria-live={focused ? 'polite' : 'off'}>Promotion {index + 1} of {count}{keyboardPaused ? '. Automatic rotation paused.' : ''}</span>
  </section>;
}
