import { useState } from 'react';
import { Layout } from './components/Layout';
import { Dashboard } from './features/dashboard/Dashboard';
import { Calendar } from './features/calendar/Calendar';
import { Alerts } from './features/alerts/Alerts';

type View = 'dashboard' | 'alerts' | 'calendar';

function App() {
  const [activeView, setActiveView] = useState<View>('dashboard');

  const renderView = () => {
    switch (activeView) {
      case 'calendar':
        return <Calendar />;
      case 'alerts':
        return <Alerts />;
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
