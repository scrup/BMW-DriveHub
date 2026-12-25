import { Outlet } from 'react-router-dom';
import { Navbar } from '@/src/components/organisms/Navbar';
import { Footer } from '@/src/components/organisms/Footer';

export function CustomerLayout() {
  return (
    <div className="flex min-h-screen flex-col bg-background text-foreground">
      <Navbar />
      <main className="flex-1">
        <Outlet />
      </main>
      <Footer />
    </div>
  );
}
