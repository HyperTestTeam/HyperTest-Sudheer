import { Link } from 'react-router-dom';
import { ArrowUpRight } from 'lucide-react';
export default function SectionHeader({ title, to }) {
  return <div className="af-section-heading"><h2>{title}</h2>{to && <Link to={`/affiliate/${to}`} className="af-view">View all <ArrowUpRight size={16}/></Link>}</div>;
}
