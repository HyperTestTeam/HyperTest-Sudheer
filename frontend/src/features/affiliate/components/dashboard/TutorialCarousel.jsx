import { useEffect, useRef, useState } from 'react';
import { Clock, Play, X } from 'lucide-react';
import { tutorialsConfig } from '../../data/tutorialsConfig';

export default function TutorialCarousel() {
  const trackRef = useRef(null);
  const triggerRef = useRef(null);
  const closeBtnRef = useRef(null);
  const pointerRef = useRef(null);

  const [activeTutorial, setActiveTutorial] = useState(null);

  const handlePointerDown = (e) => {
    if (e.button !== 0 || e.target.closest('button, a')) return;
    const el = trackRef.current;
    if (!el) return;
    pointerRef.current = { x: e.clientX, scrollLeft: el.scrollLeft, id: e.pointerId };
    el.setPointerCapture(e.pointerId);
  };

  const handlePointerMove = (e) => {
    if (!pointerRef.current || pointerRef.current.id !== e.pointerId) return;
    const el = trackRef.current;
    if (!el) return;
    const dx = e.clientX - pointerRef.current.x;
    el.scrollLeft = pointerRef.current.scrollLeft - dx;
  };

  const handlePointerUp = (e) => {
    if (!pointerRef.current || pointerRef.current.id !== e.pointerId) return;
    const el = trackRef.current;
    if (el?.hasPointerCapture(e.pointerId)) el.releasePointerCapture(e.pointerId);
    pointerRef.current = null;
  };

  // Modal focus, Escape, and body scroll lock
  useEffect(() => {
    if (!activeTutorial) return;
    const prevOverflow = document.body.style.overflow;
    document.body.style.overflow = 'hidden';
    closeBtnRef.current?.focus();

    const onKeyDown = (e) => {
      if (e.key === 'Escape') {
        setActiveTutorial(null);
      }
    };
    document.addEventListener('keydown', onKeyDown);
    return () => {
      document.body.style.overflow = prevOverflow;
      document.removeEventListener('keydown', onKeyDown);
      triggerRef.current?.focus();
    };
  }, [activeTutorial]);

  const openTutorial = (tutorial, event) => {
    triggerRef.current = event.currentTarget;
    setActiveTutorial(tutorial);
  };

  const hasValidVideo = Boolean(activeTutorial?.available && activeTutorial?.youtubeVideoId);

  return (
    <section
      className="af-tutorial-carousel-section"
      role="region"
      aria-roledescription="carousel"
      aria-label="ZayloPe video tutorials"
    >
      <div className="af-tutorial-carousel-header">
        <h2>Learn how to earn</h2>
      </div>

      <div
        className="af-tutorial-track"
        ref={trackRef}
        onPointerDown={handlePointerDown}
        onPointerMove={handlePointerMove}
        onPointerUp={handlePointerUp}
        onPointerCancel={handlePointerUp}
      >
        {tutorialsConfig.map((tutorial) => (
          <button
            key={tutorial.id}
            type="button"
            className="af-yt-card"
            onClick={(e) => openTutorial(tutorial, e)}
            aria-label={`${tutorial.title}${tutorial.available && tutorial.youtubeVideoId ? ' — Play video' : ' — Coming soon'}`}
          >
            <div className="af-yt-thumb-wrap">
              <img
                src={tutorial.thumbnail}
                alt={tutorial.title}
                width="1280"
                height="720"
                loading="lazy"
                draggable="false"
              />
              <span className="af-yt-play-badge" aria-hidden="true">
                <Play size={20} fill="currentColor" strokeWidth={0} />
              </span>
            </div>
            <span className="af-yt-title" title={tutorial.title}>
              {tutorial.title}
            </span>
          </button>
        ))}
      </div>

      {activeTutorial && (
        <div
          className="af-yt-modal-backdrop"
          role="dialog"
          aria-modal="true"
          aria-labelledby="af-yt-modal-title"
          onClick={(e) => {
            if (e.target === e.currentTarget) setActiveTutorial(null);
          }}
        >
          <div className="af-yt-modal">
            <div className="af-yt-modal-header">
              <h3 id="af-yt-modal-title">{activeTutorial.title}</h3>
              <button
                ref={closeBtnRef}
                type="button"
                className="af-yt-modal-close"
                aria-label="Close tutorial modal"
                onClick={() => setActiveTutorial(null)}
              >
                <X size={20} aria-hidden="true" />
              </button>
            </div>

            {hasValidVideo ? (
              <div className="af-yt-player-wrap">
                <iframe
                  src={`https://www.youtube-nocookie.com/embed/${encodeURIComponent(activeTutorial.youtubeVideoId)}?rel=0&autoplay=1`}
                  title={activeTutorial.title}
                  loading="lazy"
                  allow="accelerometer; autoplay; clipboard-write; encrypted-media; gyroscope; picture-in-picture"
                  allowFullScreen
                />
              </div>
            ) : (
              <div className="af-yt-coming-soon">
                <div className="af-yt-coming-soon-badge">
                  <Clock size={16} aria-hidden="true" />
                  <span>Coming Soon</span>
                </div>
                <p>{activeTutorial.description}</p>
                {activeTutorial.duration && (
                  <small>Planned duration: {activeTutorial.duration}</small>
                )}
              </div>
            )}
          </div>
        </div>
      )}
    </section>
  );
}
