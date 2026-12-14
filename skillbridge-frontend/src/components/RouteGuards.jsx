import { Navigate, Outlet, useLocation } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';

function SessionLoadingScreen() {
  return (
    <div className="sb-loading-screen" role="status" aria-live="polite">
      <div className="sb-spinner" aria-hidden="true" />
      <span>Restoring your SkillBridge session...</span>
    </div>
  );
}

export function ProtectedRoute() {
  const { status, isAuthenticated } = useAuth();
  const location = useLocation();

  if (status === 'loading') {
    return <SessionLoadingScreen />;
  }

  if (!isAuthenticated) {
    return (
      <Navigate
        to="/login"
        replace
        state={{ from: location.pathname }}
      />
    );
  }

  return <Outlet />;
}

export function PublicOnlyRoute() {
  const { status, isAuthenticated } = useAuth();

  if (status === 'loading') {
    return <SessionLoadingScreen />;
  }

  if (isAuthenticated) {
    return <Navigate to="/dashboard" replace />;
  }

  return <Outlet />;
}
