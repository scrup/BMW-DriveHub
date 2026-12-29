import { NavLink, Outlet } from 'react-router-dom';
import { ArrowLeftRight, Building2, CarFront, Layers3, Package, ScanBarcode } from 'lucide-react';
import { cn } from '@/src/utils/cn';

const sections = [
  ['Catalog', '', CarFront],
  ['Categories', 'categories', Layers3],
  ['Dealerships', 'dealerships', Building2],
  ['Instances', 'instances', ScanBarcode],
  ['Stocks', 'stocks', Package],
  ['Transfers', 'transfers', ArrowLeftRight],
] as const;

export function FleetLayout() {
  return (
    <div className="space-y-6">
      <nav aria-label="Vehicle management" className="flex flex-wrap gap-x-4 border-b border-border">
        {sections.map(([title, path, Icon]) => (
          <NavLink key={path} to={path || '.'} end className={({ isActive }) => cn(
            'flex items-center gap-2 border-b-2 px-1 py-3 text-sm font-medium transition-colors',
            isActive ? 'border-[#2B7DE9] text-[#7AB3FF]' : 'border-transparent text-muted-foreground hover:text-foreground'
          )}>
            <Icon className="h-4 w-4" aria-hidden="true" />{title}
          </NavLink>
        ))}
      </nav>
      <Outlet />
    </div>
  );
}
