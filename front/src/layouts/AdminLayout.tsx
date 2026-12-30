import { useState } from 'react';
import { Outlet, useLocation } from 'react-router-dom';
import { DashboardHeader } from '@/src/components/organisms/DashboardHeader';
import { Sidebar } from '@/src/components/organisms/Sidebar';

const ROUTE_TITLES: Record<string, string> = {
  '/admin': 'Executive Dashboard',
  '/admin/supervision': 'Service Supervision',
  '/admin/users': 'Users',
  '/admin/vehicles': 'Vehicle Service · Catalog & Stock',
  '/admin/orders': 'Reservation & Order Service',
  '/admin/events': 'Event Service · Exhibitions & Meetups',
  '/admin/reclamations': 'Reclamation Service · Claims & Ratings',
  '/admin/maintenance': 'Maintenance Service · Workshop',
  '/admin/campaigns': 'Campaign Management',
};

export function AdminLayout() {
  const [sidebarOpen, setSidebarOpen] = useState(false);
  const { pathname } = useLocation();
  const sectionTitle = ROUTE_TITLES[pathname] ?? 'Fleet Console';

  return (
    <div className="flex min-h-screen bg-background text-foreground">
      <Sidebar open={sidebarOpen} onClose={() => setSidebarOpen(false)} />

      <div className="flex min-w-0 flex-1 flex-col">
        <DashboardHeader
          sectionTitle={sectionTitle}
          onOpenSidebar={() => setSidebarOpen(true)}
        />
        <main className="flex-1 p-6 lg:p-8">
          <div className="mx-auto max-w-[1320px]">
            <Outlet />
          </div>
        </main>
      </div>
    </div>
  );
}
