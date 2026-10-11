import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom';
import { Layout } from './components/Layout';
import { Dashboard } from './features/dashboard/Dashboard';
import { Calendar } from './features/calendar/Calendar';
import { Alerts } from './features/alerts/Alerts';
import { Reports } from './features/reports/Reports';
import { ROUTES } from './routes';

function App() {
  return (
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
  );
}

export default App;
