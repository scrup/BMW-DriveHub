import { Link, Outlet } from 'react-router-dom';
import { ArrowLeft } from 'lucide-react';
import { BmwLogo } from '@/src/components/atoms/BmwLogo';
import { VehicleImage } from '@/src/components/atoms/VehicleImage';
import { PREVIEW_HERO_IMAGE } from '@/src/data/preview/bmwPreviewData';

export function AuthLayout() {
  return (
    <div className="grid min-h-screen grid-cols-1 bg-background lg:grid-cols-2">
      <div className="relative hidden overflow-hidden bg-[#07090E] lg:block">
        <VehicleImage
          src={PREVIEW_HERO_IMAGE}
          alt="BMW Flagship Gallery"
          fallbackTitle="BMW Digital Showroom"
          className="h-full w-full object-cover opacity-80"
        />
        <div className="absolute inset-0 bg-gradient-to-t from-[#07090E] via-[#07090E]/40 to-transparent" />
        <div className="absolute inset-x-0 bottom-0 p-12 text-white">
          <div className="flex items-center gap-3">
            <BmwLogo size={36} />
            <span className="text-base font-semibold tracking-tight text-white">
              BMW Digital Platform
            </span>
          </div>
          <h2 className="mt-4 max-w-md text-3xl font-semibold leading-tight tracking-tight text-balance">
            Unified access for private clients, virtual garages, and fleet operations.
          </h2>
          <p className="mt-3 max-w-md text-sm text-white/70">
            Powered by six domain microservices: User, Vehicle, Reservation & Order, Event,
            Reclamation, and Maintenance.
          </p>
        </div>
      </div>

      <div className="flex flex-col justify-between p-6 sm:p-10 lg:p-14">
        <div className="flex items-center justify-between">
          <Link
            to="/"
            className="inline-flex items-center gap-2 text-sm font-medium text-muted-foreground transition-colors hover:text-foreground"
          >
            <ArrowLeft className="h-4 w-4" aria-hidden="true" />
            <span>Back to Showroom</span>
          </Link>
          <div className="lg:hidden">
            <BmwLogo size={28} />
          </div>
        </div>

        <div className="mx-auto w-full max-w-md py-10">
          <Outlet />
        </div>

        <div className="text-xs text-muted-foreground">
          BMW Vehicle Management Platform · Microservices Gateway Access
        </div>
      </div>
    </div>
  );
}
