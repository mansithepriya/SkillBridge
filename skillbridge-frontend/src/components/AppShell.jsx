import { useEffect, useState } from 'react';
import { Outlet, useNavigate } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import Header from './Header';
import Sidebar from './Sidebar';

export default function AppShell() {
  const { user, logout } = useAuth();
  const navigate = useNavigate();
  const [signingOut, setSigningOut] = useState(false);
  const [logoutError, setLogoutError] = useState('');
  const [mobileNavOpen, setMobileNavOpen] = useState(false);

  useEffect(() => {
    if (!mobileNavOpen) {
      return undefined;
    }
    function handleKeyDown(event) {
      if (event.key === 'Escape') {
        setMobileNavOpen(false);
      }
    }
    window.addEventListener('keydown', handleKeyDown);
    return () => window.removeEventListener('keydown', handleKeyDown);
  }, [mobileNavOpen]);

  async function handleLogout() {
    setLogoutError('');
    setSigningOut(true);
    try {
      await logout();
      setMobileNavOpen(false);
      navigate('/login', { replace: true });
    } catch {
      setLogoutError('Unable to complete sign out right now.');
    } finally {
      setSigningOut(false);
    }
  }

  return (
    <div className="sb-app-layout">
      <Sidebar
        isOpen={mobileNavOpen}
        onClose={() => setMobileNavOpen(false)}
        onLogout={handleLogout}
        signingOut={signingOut}
      />

      <div className="sb-main">
        <Header
          user={user}
          mobileNavOpen={mobileNavOpen}
          onOpenMenu={() => setMobileNavOpen(true)}
        />

        <main className="sb-content">
          {logoutError && (
            <div className="sb-alert sb-alert-error" role="alert" style={{ marginBottom: '1rem' }}>
              {logoutError}
            </div>
          )}
          <Outlet />
        </main>
      </div>
    </div>
  );
}
