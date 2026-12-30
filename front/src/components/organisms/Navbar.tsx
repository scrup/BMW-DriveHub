import { useState } from 'react';
import { Link, NavLink, useNavigate } from 'react-router-dom';
import { Menu, X } from 'lucide-react';
import { useAuth } from '@/src/app/providers/AuthProvider';
import { BmwLogo } from '@/src/components/atoms/BmwLogo';
import { Button } from '@/src/components/atoms/Button';
import { NotificationBell } from '@/src/components/organisms/NotificationBell';
import { cn } from '@/src/utils/cn';

const NAV_LINKS = [
  { to: '/vehicles', label: 'Vehicles', end: false },
  { to: '/events', label: 'Events', end: false },
  { to: '/reservations', label: 'Orders', end: false },
  { to: '/maintenance', label: 'Maintenance', end: false },
  { to: '/claims', label: 'Support', end: false },
  { to: '/profile', label: 'Garage', end: false },
];

export function Navbar() {
  const [mobileOpen, setMobileOpen] = useState(false);
  const { user, isAuthenticated, isAdmin } = useAuth();
  const technician = user?.role === 'TECHNICIEN';
  const links = technician ? NAV_LINKS.filter(link => !['/events', '/reservations', '/claims'].includes(link.to)) : NAV_LINKS;
  const navigate = useNavigate();

  const handlePrimaryAction = () => {
    if (!isAuthenticated) {
      navigate('/login');
      return;
    }
    if (isAdmin) {
      navigate('/admin');
      return;
    }
    navigate(technician ? '/maintenance' : '/reservations');
  };

  const primaryLabel = !isAuthenticated
    ? 'Sign In'
    : isAdmin
      ? 'Admin Console'
      : technician ? 'My Workshop' : 'Book Test Drive';

  return (
    <header className="sticky top-0 z-40 border-b border-white/10 bg-[#0B0D12]/95 text-white backdrop-blur-md">
      <div className="mx-auto flex h-16 max-w-[1320px] items-center justify-between gap-8 px-6">
        <Link
          to="/"
          className="flex items-center gap-2.5 text-base font-semibold tracking-tight text-white whitespace-nowrap shrink-0"
        >
          <BmwLogo size={30} />
          <span>BMW</span>
        </Link>

        <nav className="hidden md:flex items-center gap-7" aria-label="Primary navigation">
          {links.map((item) => (
            <NavLink
              key={item.to}
              to={item.to}
              end={item.end}
              className={({ isActive }) =>
                cn(
                  'text-sm font-medium whitespace-nowrap shrink-0 transition-colors hover:text-white',
                  isActive
                    ? 'text-white underline decoration-[#1C69D4] decoration-2 underline-offset-8'
                    : 'text-white/70'
                )
              }
            >
              {item.label}
            </NavLink>
          ))}
        </nav>

        <div className="flex items-center gap-3 shrink-0">
          {isAuthenticated && !isAdmin && !technician && user ? (
            <NotificationBell userId={user.id} />
          ) : null}

          <Button
            type="button"
            variant="default"
            size="sm"
            onClick={handlePrimaryAction}
            className="hidden md:inline-flex"
          >
            {primaryLabel}
          </Button>

          <button
            type="button"
            onClick={() => setMobileOpen((prev) => !prev)}
            aria-label={mobileOpen ? 'Close navigation menu' : 'Open navigation menu'}
            className="inline-flex h-10 w-10 items-center justify-center rounded-md text-white hover:bg-white/10 md:hidden"
          >
            {mobileOpen ? <X className="h-5 w-5" /> : <Menu className="h-5 w-5" />}
          </button>
        </div>
      </div>

      {mobileOpen ? (
        <div className="border-t border-white/10 bg-[#0B0D12] px-6 py-4 md:hidden">
          <nav className="flex flex-col gap-3" aria-label="Mobile navigation">
            <NavLink
              to="/"
              end
              onClick={() => setMobileOpen(false)}
              className={({ isActive }) =>
                cn('py-2 text-sm font-medium', isActive ? 'text-[#6EA8FE]' : 'text-white/85')
              }
            >
              Showroom
            </NavLink>
            {links.map((item) => (
              <NavLink
                key={item.to}
                to={item.to}
                end={item.end}
                onClick={() => setMobileOpen(false)}
                className={({ isActive }) =>
                  cn(
                    'py-2 text-sm font-medium',
                    isActive ? 'text-[#6EA8FE]' : 'text-white/85'
                  )
                }
              >
                {item.label}
              </NavLink>
            ))}
            <Button
              type="button"
              variant="default"
              className="mt-2 w-full"
              onClick={() => {
                setMobileOpen(false);
                handlePrimaryAction();
              }}
            >
              {primaryLabel}
            </Button>
          </nav>
        </div>
      ) : null}
    </header>
  );
}
