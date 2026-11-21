import { QueryClientProvider } from '@tanstack/react-query';
import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom';
import { AuthProvider } from './auth/AuthProvider';
import { ProtectedRoute } from './auth/ProtectedRoute';
import { GuestRoute } from './auth/GuestRoute';
import { Login } from './features/login/Login';
import { Layout } from './components/Layout';
import { Dashboard } from './features/dashboard/Dashboard';
import { Calendar } from './features/calendar/Calendar';
import { Alerts } from './features/alerts/Alerts';
import { Reports } from './features/reports/Reports';
import { AlertsProvider } from './features/alerts/AlertsProvider';
import { CalendarProvider } from './features/calendar/CalendarProvider';
import { SeniorsProvider } from './features/seniors/SeniorsProvider';
import { ManageSeniors } from './features/seniors/ManageSeniors';
import { ROUTES } from './routes';
import { queryClient } from './api/query-client';

function App() {
  return (
    <QueryClientProvider client={queryClient}>
    <AuthProvider>
      <BrowserRouter>
        <Routes>
          <Route element={<GuestRoute />}>
            <Route path={ROUTES.login} element={<Login />} />
          </Route>

          <Route element={<ProtectedRoute />}>
            <Route
              element={
                <SeniorsProvider>
                  <AlertsProvider>
                    <Layout />
                  </AlertsProvider>
                </SeniorsProvider>
              }
            >
              <Route path={ROUTES.dashboard} element={<Dashboard />} />
              <Route path={ROUTES.alerts} element={<Alerts />} />
              <Route
                path={ROUTES.calendar}
                element={
                  // Only here: the month's occurrences are not fetched on the other pages
                  <CalendarProvider>
                    <Calendar />
                  </CalendarProvider>
                }
              />
              <Route path={ROUTES.reports} element={<Reports />} />
              <Route path={ROUTES.seniors} element={<ManageSeniors />} />
            </Route>
          </Route>

          <Route path="*" element={<Navigate to={ROUTES.dashboard} replace />} />
        </Routes>
      </BrowserRouter>
    </AuthProvider>
    </QueryClientProvider>
  );
}

export default App;
