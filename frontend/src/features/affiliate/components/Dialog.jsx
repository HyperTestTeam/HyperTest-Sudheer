import { useLayoutEffect, useId, useRef } from 'react';

export default function Dialog({ title, children, onClose, className = '', hideTitle = false }) {
  const ref = useRef(null);
  const titleId = useId();

  useLayoutEffect(() => {
    const previous = document.activeElement;
    const dialog = ref.current;
    const root = document.documentElement;
    const body = document.body;
    const saved = { rootOverflow: root.style.overflow, bodyOverflow: body.style.overflow, bodyPadding: body.style.paddingRight };
    const scrollbarWidth = window.innerWidth - root.clientWidth;
    if (scrollbarWidth) body.style.paddingRight = `${parseFloat(getComputedStyle(body).paddingRight) + scrollbarWidth}px`;
    root.style.overflow = 'hidden';
    body.style.overflow = 'hidden';
    dialog.showModal();
    return () => {
      dialog.close();
      root.style.overflow = saved.rootOverflow;
      body.style.paddingRight = saved.bodyPadding;
      body.style.overflow = saved.bodyOverflow;
      if (previous?.isConnected) previous.focus({ preventScroll: true });
    };
  }, []);

  return (
    <dialog ref={ref} className={`af-dialog ${className}`} aria-modal="true" aria-labelledby={titleId}
      onCancel={event => { event.preventDefault(); onClose(); }}
      onClick={event => {
        if (event.target !== event.currentTarget) return;
        const bounds = event.currentTarget.getBoundingClientRect();
        if (event.clientX < bounds.left || event.clientX > bounds.right || event.clientY < bounds.top || event.clientY > bounds.bottom) onClose();
      }}>
      <button type="button" className="af-close" aria-label="Close dialog" onClick={onClose}>×</button>
      {!hideTitle && <h2 id={titleId}>{title}</h2>}
      {typeof children === 'function' ? children(titleId) : children}
    </dialog>
  );
}
