import { useState } from 'react';
import { Layout } from './components/Layout';
import { Dashboard } from './features/dashboard/Dashboard';
import { Calendar } from './features/calendar/Calendar';

type View = 'dashboard' | 'alerts' | 'calendar';

function App() {
  const [activeView, setActiveView] = useState<View>('dashboard');

  const renderView = () => {
    switch (activeView) {
      case 'calendar':
        return <Calendar />;
      default:
        return <Dashboard />;
    }
  };

  return (
    <Layout
      title={
        activeView === 'dashboard'
          ? 'Dashboard'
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
