import { Link } from 'react-router-dom';
import { ArrowUpRight, BellRing } from 'lucide-react';
export default function DealAlert() { return <section className="af-alert"><div className="af-alert-art"><BellRing size={48}/></div><div><small>YOUR NEXT OPPORTUNITY · DEMONSTRATION</small><h2>Good finds. Fresh inspiration.</h2><p>Discover everyday favourites to share with your community.</p><time dateTime="2026-11-27">Sample announcement · 27 Nov 2026</time></div><Link className="af-primary" to="/affiliate/notifications">See what’s new <ArrowUpRight size={17}/></Link></section>; }
