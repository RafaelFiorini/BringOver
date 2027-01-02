import { Navigate, Route, Routes } from 'react-router-dom';
import { AppLayout } from './components/AppLayout';
import { LoginPage } from './features/auth/LoginPage';
import { ForceChangePasswordPage } from './features/auth/ForceChangePasswordPage';
import { ProtectedRoute } from './features/auth/ProtectedRoute';
import { LeadsPage } from './features/leads/LeadsPage';
import { LeadDetailPage } from './features/leads/LeadDetailPage';
import { ImportPage } from './features/import/ImportPage';
import { RulesPage } from './features/rules/RulesPage';
import { UsersPage } from './features/users/UsersPage';
import { DashboardPage } from './features/analytics/DashboardPage';
import { ReportsPage } from './features/analytics/ReportsPage';
import { SettingsPage } from './features/settings/SettingsPage';
import { PropertyLandingPage } from './features/landing/PropertyLandingPage';

export function App() {
  return (
    <Routes>
      <Route path="/login" element={<LoginPage />} />
      <Route path="/change-password" element={<ForceChangePasswordPage />} />
      <Route path="/imovel/:slug" element={<PropertyLandingPage />} />

      <Route
        element={
          <ProtectedRoute>
            <AppLayout />
          </ProtectedRoute>
        }
      >
        <Route
          path="/leads"
          element={
            <ProtectedRoute screenKey="leads_pipeline">
              <LeadsPage />
            </ProtectedRoute>
          }
        />
        <Route
          path="/leads/:id"
          element={
            <ProtectedRoute screenKey="leads_pipeline">
              <LeadDetailPage />
            </ProtectedRoute>
          }
        />
        <Route
          path="/import"
          element={
            <ProtectedRoute screenKey="leads_ingestion">
              <ImportPage />
            </ProtectedRoute>
          }
        />
        <Route
          path="/rules"
          element={
            <ProtectedRoute screenKey="routing_rules">
              <RulesPage />
            </ProtectedRoute>
          }
        />
        <Route
          path="/users"
          element={
            <ProtectedRoute screenKey="users">
              <UsersPage />
            </ProtectedRoute>
          }
        />
        <Route
          path="/dashboard"
          element={
            <ProtectedRoute screenKey="analytics">
              <DashboardPage />
            </ProtectedRoute>
          }
        />
        <Route
          path="/reports"
          element={
            <ProtectedRoute screenKey="analytics">
              <ReportsPage />
            </ProtectedRoute>
          }
        />
        <Route
          path="/settings"
          element={
            <ProtectedRoute screenKey="settings">
              <SettingsPage />
            </ProtectedRoute>
          }
        />
        <Route path="*" element={<Navigate to="/leads" replace />} />
      </Route>
    </Routes>
  );
}
