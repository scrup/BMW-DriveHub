import { useAuth } from '@/src/app/providers/AuthProvider';
import { Link } from 'react-router-dom';
import { BmwLogo } from '@/src/components/atoms/BmwLogo';

export function Footer() {
  const technician = useAuth().user?.role === 'TECHNICIEN';
  return (
    <footer className="border-t border-white/10 bg-[#07090E] text-white">
      <div className="h-0.5 w-full bg-gradient-to-r from-[#1C69D4] via-[#002D72] to-[#DC2626]" />
      <div className="mx-auto max-w-[1320px] px-6 py-12">
        <div className="grid grid-cols-1 gap-10 md:grid-cols-4">
          <div className="space-y-3 md:col-span-2">
            <div className="flex items-center gap-2.5">
              <BmwLogo size={28} />
              <span className="text-base font-bold tracking-tight">BMW Digital Showroom</span>
            </div>
            <p className="max-w-sm text-sm leading-relaxed text-white/65">
              Bespoke vehicle discovery, virtual garage curation, test-drive reservations,
              simulated order invoicing, BMW events, and after-sales care.
            </p>
          </div>

          <div className="space-y-3">
            <h3 className="text-xs font-semibold tracking-wide text-white/85">Customer Portal</h3>
            <ul className="space-y-2 text-sm text-white/65">
              <li>
                <Link to="/vehicles" className="hover:text-white transition-colors">
                  BMW Catalog & Compare
                </Link>
              </li>
              {!technician && (<li>
                <Link to="/events" className="hover:text-white transition-colors">
                  Events & Exhibitions
                </Link>
              </li>)}
              {!technician && (<li>
                <Link to="/reservations" className="hover:text-white transition-colors">
                  Reservations & Orders
                </Link>
              </li>)}
              <li>
                <Link to="/maintenance" className="hover:text-white transition-colors">
                  Maintenance
                </Link>
              </li>
              {!technician && (<li>
                <Link to="/claims" className="hover:text-white transition-colors">
                  Claims & Satisfaction
                </Link>
              </li>)}
            </ul>
          </div>

          <div className="space-y-3">
            <h3 className="text-xs font-semibold tracking-wide text-white/85">Account & Fleet</h3>
            <ul className="space-y-2 text-sm text-white/65">
              <li>
                <Link to="/profile" className="hover:text-white transition-colors">
                  Virtual Garage & Profile
                </Link>
              </li>
              <li>
                <Link to="/admin" className="hover:text-white transition-colors">
                  Back Office Console
                </Link>
              </li>
              <li>
                <Link to="/login" className="hover:text-white transition-colors">
                  Gateway Sign In
                </Link>
              </li>
            </ul>
          </div>
        </div>

        <div className="mt-10 flex flex-wrap items-center justify-between gap-4 border-t border-white/10 pt-6 text-xs text-white/50">
          <span>Munich · Frankfurt · Berlin · Stuttgart · Zurich</span>
          <span>© {new Date().getFullYear()} BMW Vehicle Management Platform</span>
        </div>
      </div>
    </footer>
  );
}
