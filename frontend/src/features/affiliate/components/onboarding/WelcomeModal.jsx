import { useState } from 'react';
import { ArrowLeft, ArrowRight } from 'lucide-react';
import Dialog from '../Dialog';
import '../../styles/onboarding.css';

const steps = [
  { title: 'Discover products you love', description: 'Explore Zaylo products and discover exciting collections worth sharing.', image: 'onboarding-discover', alt: 'A smartphone catalog with a curated collection of Zaylo shopping products' },
  { title: 'Create your affiliate link', description: 'Choose a product and create a shareable affiliate link in a few simple steps.', image: 'onboarding-create-link', alt: 'A product page connected to a link preview and a copy-link control' },
  { title: 'Share, track and earn', description: 'Share products with your audience and track your affiliate activity in one place.', image: 'onboarding-share-earn', alt: 'Product sharing channels alongside sample activity charts and a rupee commission card' },
];

export default function WelcomeModal({ onClose }) {
  const [step, setStep] = useState(0);
  const current = steps[step];
  return (
    <Dialog title={current.title} onClose={onClose} className="af-onboarding" hideTitle>
      {titleId => <>
        <div className="af-intro-scroll">
          <div className="af-intro-brand"><span aria-hidden="true">Z</span> ZayloPe <span className="af-intro-label">YOUR INTRODUCTION</span></div>
          <div key={step} className="af-intro-slide">
            <div className="af-intro-illustration"><img src={`/affiliate/onboarding/${current.image}.svg`} alt={current.alt} width="600" height="250" /></div>
            <div className="af-intro-copy">
              <p className="af-intro-step" role="status" aria-live="polite" aria-atomic="true">Step {step + 1} of 3</p>
              <h2 id={titleId}>{current.title}</h2>
              <p className="af-intro-description">{current.description}</p>
            </div>
          </div>
          <p className="af-intro-preview">Preview mode · Live affiliate tracking and earnings are not connected yet.</p>
        </div>
        <footer className="af-intro-footer">
          <ol className="af-intro-progress" aria-label="Introduction progress">
            {steps.map((item, index) => <li key={item.image} aria-current={step === index ? 'step' : undefined}><span className="af-intro-dot"/><span className="af-sr">Step {index + 1}: {item.title}{index < step ? ', visited' : ''}</span></li>)}
          </ol>
          <div className="af-intro-actions">
            {step === 0 ? <button type="button" onClick={onClose}>Skip for now</button> : <button type="button" onClick={() => setStep(step - 1)}><ArrowLeft size={16} aria-hidden="true"/> Previous</button>}
            <button type="button" className="af-primary" onClick={() => step === 2 ? onClose() : setStep(step + 1)}>{step === 2 ? 'Start exploring' : 'Continue'}<ArrowRight size={16} aria-hidden="true"/></button>
          </div>
        </footer>
      </>}
    </Dialog>
  );
}
