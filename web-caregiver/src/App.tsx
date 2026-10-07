import { useState } from 'react';
import { Layout } from './components/Layout';
import { Dashboard } from './features/dashboard/Dashboard';
import { Calendar } from './features/calendar/Calendar';
import { Alerts } from './features/alerts/Alerts';
import { Reports } from './features/reports/Reports';

type View = 'dashboard' | 'alerts' | 'calendar' | 'reports';

function App() {
  const [activeView, setActiveView] = useState<View>('dashboard');

  const renderView = () => {
    switch (activeView) {
      case 'calendar':
        return <Calendar />;
      case 'alerts':
        return <Alerts />;
      case 'reports':
        return <Reports />;
      default:
        return <Dashboard />;
    }
  };

  return (
    <Layout
      title={
        activeView === 'dashboard'
          ? 'Dashboard'
          : activeView === 'alerts'
            ? 'Alerts'
            : activeView === 'reports'
            ? 'Reports'
            : 'Kalendarz & Leki'
      }
      activeView={activeView}
      setActiveView={setActiveView}
    >
      {renderView()}
    </Layout>
  );
}

export default App;
