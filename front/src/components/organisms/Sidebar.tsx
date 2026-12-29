import { Link, NavLink, useNavigate } from 'react-router-dom';
import {
  CalendarCheck,
  CalendarDays,
  CarFront,
  LayoutDashboard,
  Activity,
  LogOut,
  MessageSquareWarning,
  Megaphone,
  Store,
  Users,
  Wrench,
  X,
  Award,
} from 'lucide-react';
import { useAuth } from '@/src/app/providers/AuthProvider';
import { BmwLogo } from '@/src/components/atoms/BmwLogo';
import { cn } from '@/src/utils/cn';

const ADMIN_NAV_ITEMS = [
  { to: '/admin', label: 'Dashboard', icon: LayoutDashboard, end: true },
  { to: '/admin/supervision', label: 'Supervision', icon: Activity, end: false },
  { to: '/admin/users', label: 'Users', icon: Users, end: false },
  { to: '/admin/vehicles', label: 'Vehicle Service', icon: CarFront, end: false },
  { to: '/admin/orders', label: 'Reservations & Orders', icon: CalendarCheck, end: false },
  { to: '/admin/events', label: 'Event Service', icon: CalendarDays, end: false },
  { to: '/admin/reclamations', label: 'Reclamation Service', icon: MessageSquareWarning, end: false },
  { to: '/admin/maintenance', label: 'Maintenance Service', icon: Wrench, end: false },
  { to: '/admin/campaigns', label: 'Campaign Management', icon: Megaphone, end: false },
  { to: '/admin/loyalty', label: 'Offers & Loyalty', icon: Award, end: false },
];

interface SidebarProps {
  open: boolean;
  onClose: () => void;
}

export function Sidebar({ open, onClose }: SidebarProps) {
  const { logout } = useAuth();
  const navigate = useNavigate();

  const handleLogout = async () => {
    await logout();
    navigate('/login');
  };

  return (
    <>
      {open ? (
        <div
          className="fixed inset-0 z-40 bg-black/50 lg:hidden"
          onClick={onClose}
          aria-hidden="true"
        />
      ) : null}

      <aside
        className={cn(
          'fixed inset-y-0 left-0 z-50 flex w-[264px] flex-col border-r border-border bg-[#0B0D12] text-white transition-transform duration-200 lg:static lg:translate-x-0',
          open ? 'translate-x-0' : '-translate-x-full'
        )}
      >
        <div className="flex h-16 items-center justify-between border-b border-white/10 px-5">
          <Link to="/admin" className="flex items-center gap-2.5 text-sm font-bold tracking-tight text-white whitespace-nowrap">
            <BmwLogo size={26} />
            <span>BMW Operations</span>
          </Link>
          <button
            type="button"
            onClick={onClose}
            aria-label="Close sidebar"
            className="rounded p-1.5 text-white/70 hover:bg-white/10 hover:text-white lg:hidden"
          >
            <X className="h-4 w-4" />
          </button>
        </div>

        <nav className="flex-1 space-y-1 overflow-y-auto px-3 py-5" aria-label="Admin navigation">
          {ADMIN_NAV_ITEMS.map((item) => {
            const IconComponent = item.icon;
            return (
              <NavLink
                key={item.to}
                to={item.to}
                end={item.end}
                onClick={onClose}
                className={({ isActive }) =>
                  cn(
                    'flex items-center gap-3 rounded-md px-3 py-2.5 text-sm font-medium transition-colors whitespace-nowrap',
                    isActive
                      ? 'bg-[#1C69D4] text-white'
                      : 'text-white/70 hover:bg-white/10 hover:text-white'
                  )
                }
              >
                <IconComponent className="h-4 w-4 shrink-0" aria-hidden="true" />
                <span className="truncate">{item.label}</span>
              </NavLink>
            );
          })}
        </nav>

        <div className="space-y-1 border-t border-white/10 p-3">
          <Link
            to="/"
            className="flex items-center gap-3 rounded-md px-3 py-2.5 text-sm font-medium text-white/75 transition-colors hover:bg-white/10 hover:text-white whitespace-nowrap"
          >
            <Store className="h-4 w-4 shrink-0" aria-hidden="true" />
            <span>Customer Showroom</span>
          </Link>
          <button
            type="button"
            onClick={() => void handleLogout()}
            className="flex w-full items-center gap-3 rounded-md px-3 py-2.5 text-sm font-medium text-white/75 transition-colors hover:bg-white/10 hover:text-white whitespace-nowrap cursor-pointer"
          >
            <LogOut className="h-4 w-4 shrink-0" aria-hidden="true" />
            <span>Sign Out</span>
          </button>
        </div>
      </aside>
    </>
  );
}
