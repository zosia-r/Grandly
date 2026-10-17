import { useEffect, useState } from 'react';
import { onAuthStateChanged } from '@firebase/auth';
import type { User } from '@firebase/auth';
import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom';
import { auth } from './firebase';
import { LoginPage } from './components/LoginPage';
import { Layout } from './components/Layout';
import { Dashboard } from './features/dashboard/Dashboard';
import { Calendar } from './features/calendar/Calendar';
import { Alerts } from './features/alerts/Alerts';
import { Reports } from './features/reports/Reports';
import { AlertsProvider } from './features/alerts/AlertsProvider';
import { CalendarProvider } from './features/calendar/CalendarProvider';
import { ROUTES } from './routes';

function App() {
  const [user, setUser] = useState<User | null>(null);
  const [authLoading, setAuthLoading] = useState(true);

  useEffect(() => {
    const unsubscribe = onAuthStateChanged(auth, (currentUser) => {
      setUser(currentUser);
      setAuthLoading(false);
    });

    return unsubscribe;
  }, []);

  if (authLoading) {
    return <div>Ładowanie...</div>;
  }

  if (!user) {
    return <LoginPage />;
  }

  return (
    <AlertsProvider>
    <CalendarProvider>
    <BrowserRouter>
      <Routes>
        <Route element={<Layout />}>
          <Route path={ROUTES.dashboard} element={<Dashboard />} />
          <Route path={ROUTES.alerts} element={<Alerts />} />
          <Route path={ROUTES.calendar} element={<Calendar />} />
          <Route path={ROUTES.reports} element={<Reports />} />
        </Route>

        <Route path="*" element={<Navigate to={ROUTES.dashboard} replace />} />
      </Routes>
    </BrowserRouter>
    </CalendarProvider>
    </AlertsProvider>
  );
}

export default App;
