import { Play } from 'lucide-react';
export default function TutorialCard({ title, text, index, onSelect }) {
  return <button className={`af-tutorial af-tutorial-${index % 3}`} onClick={() => onSelect({ title, text })}><div className="af-tutorial-art"><span>{['₹','↗','♡','◷','✓'][index]}</span><span className="af-play"><Play size={19}/></span></div><strong>{title}</strong><small>READ THE GUIDE · {index + 2} MIN</small></button>;
}
