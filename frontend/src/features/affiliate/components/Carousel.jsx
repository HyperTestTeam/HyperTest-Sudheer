import { useEffect, useRef, useState } from 'react';
import { ChevronLeft, ChevronRight, Pause, Play } from 'lucide-react';
export default function Carousel({ children, label, autoplay = false, suspended = false }) {
  const track = useRef(null);
  const [index, setIndex] = useState(0);
  const [end, setEnd] = useState(false);
  const [pages, setPages] = useState(1);
  const [paused, setPaused] = useState(false);
  const [hover, setHover] = useState(false);
  const count = Array.isArray(children) ? children.length : 1;
  const move = direction => { const el = track.current; const step = el.firstElementChild?.getBoundingClientRect().width + parseFloat(getComputedStyle(el).columnGap || 0); el.scrollBy({left: direction * step, behavior: window.matchMedia('(prefers-reduced-motion: reduce)').matches ? 'instant' : 'smooth'}); };
  useEffect(() => {
    const el = track.current;
    const update = () => { const step = el.firstElementChild?.getBoundingClientRect().width + parseFloat(getComputedStyle(el).columnGap || 0); setIndex(Math.round(el.scrollLeft / step)); setPages(Math.max(1, Math.min(count, Math.ceil((el.scrollWidth-el.clientWidth-3)/step)+1))); setEnd(el.scrollLeft + el.clientWidth >= el.scrollWidth - 3); };
    const observer = new ResizeObserver(update); observer.observe(el); update(); el.addEventListener('scroll', update);
    return () => { observer.disconnect(); el.removeEventListener('scroll', update); };
  }, [count]);
  useEffect(() => {
    if (!autoplay || suspended || paused || hover || window.matchMedia('(prefers-reduced-motion: reduce)').matches) return;
    const id = setInterval(() => { const el = track.current; if (el.scrollLeft + el.clientWidth >= el.scrollWidth - 3) el.scrollTo({left:0, behavior:'smooth'}); else move(1); }, 5000);
    return () => clearInterval(id);
  }, [autoplay, suspended, paused, hover]);
  return <div className="af-carousel" role="region" aria-label={label} onMouseEnter={() => setHover(true)} onMouseLeave={() => setHover(false)} onFocusCapture={() => setHover(true)} onBlurCapture={event => { if (!event.currentTarget.contains(event.relatedTarget)) setHover(false); }}><div className="af-track" ref={track}>{children}</div><div className="af-carousel-controls"><button aria-label={`Previous ${label}`} disabled={index === 0} onClick={() => move(-1)}><ChevronLeft size={17}/></button>{autoplay && <><div className="af-dots">{Array.from({length:pages}, (_, i) => <button key={i} aria-label={`Promotion ${i+1}`} aria-current={i === index ? 'true' : undefined} onClick={() => track.current.scrollTo({left:i*(track.current.firstElementChild.getBoundingClientRect().width+parseFloat(getComputedStyle(track.current).columnGap || 0)),behavior:window.matchMedia('(prefers-reduced-motion: reduce)').matches ? 'instant' : 'smooth'})}/>)}</div><button aria-label={paused ? 'Resume promotions' : 'Pause promotions'} onClick={() => setPaused(!paused)}>{paused ? <Play size={15}/> : <Pause size={15}/>}</button></>}<button aria-label={`Next ${label}`} disabled={end} onClick={() => move(1)}><ChevronRight size={17}/></button></div></div>;
}
