import { SupervisionPage } from '@/src/pages/back-office/SupervisionPage';
import { FleetLayout } from '@/src/features/fleet/FleetLayout';
import { Categories, Dealerships } from '@/src/features/fleet/References';
import { Instances } from '@/src/features/fleet/Instances';
import { Stocks } from '@/src/features/fleet/Stocks';
import { Transfers } from '@/src/features/fleet/Transfers';
import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom';
import { ProtectedRoute } from '@/src/app/router/ProtectedRoute';
import { AdminLayout } from '@/src/layouts/AdminLayout';
import { AuthLayout } from '@/src/layouts/AuthLayout';
import { CustomerLayout } from '@/src/layouts/CustomerLayout';
import { LoginPage } from '@/src/pages/auth/LoginPage';
import { UnauthorizedPage } from '@/src/pages/auth/UnauthorizedPage';
import { AdminDashboard } from '@/src/pages/back-office/AdminDashboard';
import { CampaignManagementPage } from '@/src/pages/back-office/CampaignManagementPage';
import { LoyaltyManagementPage } from '@/src/pages/back-office/LoyaltyManagementPage';
import { EventManagementPage } from '@/src/pages/back-office/EventManagementPage';
import { MaintenanceManagementPage } from '@/src/pages/back-office/MaintenanceManagementPage';
import { ReclamationManagementPage } from '@/src/pages/back-office/ReclamationManagementPage';
import { ReservationOrderManagementPage } from '@/src/pages/back-office/ReservationOrderManagementPage';
import { UserManagementPage } from '@/src/pages/back-office/UserManagementPage';
import { VehicleManagementPage } from '@/src/pages/back-office/VehicleManagementPage';
import { EventsPage } from '@/src/pages/front-office/EventsPage';
import { HomePage } from '@/src/pages/front-office/HomePage';
import { MaintenancePage } from '@/src/pages/front-office/MaintenancePage';
import { ProfilePage } from '@/src/pages/front-office/ProfilePage';
import { ReclamationsPage } from '@/src/pages/front-office/ReclamationsPage';
import { ReservationsPage } from '@/src/pages/front-office/ReservationsPage';
import { VehicleDetailsPage } from '@/src/pages/front-office/VehicleDetailsPage';
import { VehiclesPage } from '@/src/pages/front-office/VehiclesPage';
import { UserRole } from '@/src/types/auth';

export function AppRouter() {
  return (
    <BrowserRouter>
      <Routes>
        {/* Front Office — Customer Showroom */}
        <Route element={<CustomerLayout />}>
          <Route path="/" element={<HomePage />} />
          <Route path="/vehicles" element={<VehiclesPage />} />
          <Route path="/vehicles/:id" element={<VehicleDetailsPage />} />
          <Route path="/events" element={<EventsPage />} />
          <Route
            path="/reservations"
            element={
              <ProtectedRoute allowedRoles={[UserRole.CUSTOMER, UserRole.ADMIN]}>
                <ReservationsPage />
              </ProtectedRoute>
            }
          />
          <Route
            path="/maintenance"
            element={
              <ProtectedRoute allowedRoles={[UserRole.CUSTOMER, UserRole.ADMIN, UserRole.TECHNICIEN]}>
                <MaintenancePage />
              </ProtectedRoute>
            }
          />
          <Route
            path="/claims"
            element={
              <ProtectedRoute allowedRoles={[UserRole.CUSTOMER, UserRole.ADMIN]}>
                <ReclamationsPage />
              </ProtectedRoute>
            }
          />
          <Route
            path="/profile"
            element={
              <ProtectedRoute allowedRoles={[UserRole.CUSTOMER, UserRole.ADMIN, UserRole.TECHNICIEN]}>
                <ProfilePage />
              </ProtectedRoute>
            }
          />
        </Route>

        {/* Authentication */}
        <Route element={<AuthLayout />}>
          <Route path="/login" element={<LoginPage />} />
          <Route path="/unauthorized" element={<UnauthorizedPage />} />
        </Route>

        {/* Back Office — Admin Operations */}
        <Route
          path="/admin"
          element={
            <ProtectedRoute allowedRoles={[UserRole.ADMIN]}>
              <AdminLayout />
            </ProtectedRoute>
          }
        >
          <Route index element={<AdminDashboard />} />
          <Route path="supervision" element={<SupervisionPage />} />
          <Route path="users" element={<UserManagementPage />} />
          <Route path="vehicles" element={<FleetLayout />}>
            <Route index element={<VehicleManagementPage />} />
            <Route path="categories" element={<Categories />} />
            <Route path="dealerships" element={<Dealerships />} />
            <Route path="instances" element={<Instances />} />
            <Route path="stocks" element={<Stocks />} />
            <Route path="transfers" element={<Transfers />} />
          </Route>
          <Route path="orders" element={<ReservationOrderManagementPage />} />
          <Route path="events" element={<EventManagementPage />} />
          <Route path="reclamations" element={<ReclamationManagementPage />} />
          <Route path="maintenance" element={<MaintenanceManagementPage />} />
          <Route path="campaigns" element={<CampaignManagementPage />} />
          <Route path="loyalty" element={<LoyaltyManagementPage />} />
        </Route>

        <Route path="*" element={<Navigate to="/" replace />} />
      </Routes>
    </BrowserRouter>
  );
}
