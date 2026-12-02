import { Navigate, Route, Routes } from 'react-router-dom';
import { GuestOnly, RequireAdmin, RequireAuth } from './auth/RouteGuards';
import { Layout } from './components/Layout';
import { RealtimeProvider } from './realtime/RealtimeContext';
import { LoginPage, RegisterPage } from './pages/AuthPages';
import { ApplicationsPage } from './pages/ApplicationsPage';
import { ApplicationCreatePage } from './pages/ApplicationCreatePage';
import { ApplicationDetailPage } from './pages/ApplicationDetailPage';
import { ResourcesPage } from './pages/ResourcesPage';
import { ResourceFormPage } from './pages/ResourceFormPage';
import { ResourceTypesPage } from './pages/ResourceTypesPage';
import { AccountPage } from './pages/AccountPage';
import { UsersPage } from './pages/UsersPage';
import { VirtualMachinesPage } from './pages/VirtualMachinesPage';
import { NotFoundPage } from './pages/NotFoundPage';

export function App() {
  return (
    <Routes>
      <Route path="/login" element={<GuestOnly><LoginPage /></GuestOnly>} />
      <Route path="/register" element={<GuestOnly><RegisterPage /></GuestOnly>} />
      <Route
        element={
          <RequireAuth>
            <RealtimeProvider>
              <Layout />
            </RealtimeProvider>
          </RequireAuth>
        }
      >
        <Route index element={<Navigate to="/applications" replace />} />
        <Route path="applications" element={<ApplicationsPage />} />
        <Route path="applications/new" element={<ApplicationCreatePage />} />
        <Route path="applications/:id" element={<ApplicationDetailPage />} />
        <Route path="resources" element={<RequireAdmin><ResourcesPage /></RequireAdmin>} />
        <Route path="resources/new" element={<RequireAdmin><ResourceFormPage /></RequireAdmin>} />
        <Route path="resources/:id" element={<RequireAdmin><ResourceFormPage /></RequireAdmin>} />
        <Route path="resource-types" element={<RequireAdmin><ResourceTypesPage /></RequireAdmin>} />
        <Route path="virtual-machines" element={<VirtualMachinesPage />} />
        <Route path="users" element={<RequireAdmin><UsersPage /></RequireAdmin>} />
        <Route path="account" element={<AccountPage />} />
        <Route path="*" element={<NotFoundPage />} />
      </Route>
    </Routes>
  );
}
