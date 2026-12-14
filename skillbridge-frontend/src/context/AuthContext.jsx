import { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState } from 'react';
import * as authApi from '../api/authApi';
import { ApiError, onUnauthorizedResponse } from '../api/apiClient';

const AuthContext = createContext(null);

const AUTH_EXEMPT_PATHS = new Set(['/api/auth/login', '/api/auth/register', '/api/auth/me', '/api/auth/logout']);

let inFlightSessionBootstrap = null;

function loadInitialSession() {
  if (!inFlightSessionBootstrap) {
    inFlightSessionBootstrap = authApi.getCurrentUser().finally(() => {
      inFlightSessionBootstrap = null;
    });
  }
  return inFlightSessionBootstrap;
}

export function AuthProvider({ children }) {
  const [user, setUser] = useState(null);
  const [status, setStatus] = useState('loading'); // 'loading' | 'authenticated' | 'unauthenticated'
  const [sessionExpiredNotice, setSessionExpiredNotice] = useState(null);
  const mountedRef = useRef(true);

  useEffect(() => {
    mountedRef.current = true;

    loadInitialSession()
      .then((student) => {
        if (!mountedRef.current) return;
        setUser(student);
        setStatus('authenticated');
        setSessionExpiredNotice(null);
      })
      .catch((error) => {
        if (!mountedRef.current) return;
        setUser(null);
        setStatus('unauthenticated');
        if (!(error instanceof ApiError && error.status === 401)) {
          // Non-401 startup error still settles cleanly as unauthenticated rather than blocking login.
          setSessionExpiredNotice(null);
        }
      });

    return () => {
      mountedRef.current = false;
    };
  }, []);

  useEffect(() => {
    return onUnauthorizedResponse((path) => {
      if (AUTH_EXEMPT_PATHS.has(path)) {
        return;
      }
      setUser(null);
      setStatus('unauthenticated');
      setSessionExpiredNotice('Your session has expired. Please sign in again.');
    });
  }, []);

  const register = useCallback(async (payload) => {
    return authApi.register(payload);
  }, []);

  const login = useCallback(async (credentials) => {
    const authenticatedStudent = await authApi.login(credentials);
    setUser(authenticatedStudent);
    setStatus('authenticated');
    setSessionExpiredNotice(null);
    return authenticatedStudent;
  }, []);

  const logout = useCallback(async () => {
    let expiredOnServer = false;
    try {
      await authApi.logout();
    } catch (error) {
      if (error instanceof ApiError && error.status === 401) {
        expiredOnServer = true;
      } else {
        throw error;
      }
    }
    setUser(null);
    setStatus('unauthenticated');
    setSessionExpiredNotice(expiredOnServer ? 'Your session had already expired.' : null);
    return { expiredOnServer };
  }, []);

  const clearSessionExpiredNotice = useCallback(() => {
    setSessionExpiredNotice(null);
  }, []);

  const syncUserProfile = useCallback((updatedProfile) => {
    if (!updatedProfile) return;
    setUser((prev) => (prev ? { ...prev, ...updatedProfile } : updatedProfile));
  }, []);

  const value = useMemo(
    () => ({
      user,
      status,
      isLoading: status === 'loading',
      isAuthenticated: status === 'authenticated' && user !== null,
      sessionExpiredNotice,
      register,
      login,
      logout,
      clearSessionExpiredNotice,
      syncUserProfile,
    }),
    [user, status, sessionExpiredNotice, register, login, logout, clearSessionExpiredNotice, syncUserProfile]
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth() {
  const ctx = useContext(AuthContext);
  if (!ctx) {
    throw new Error('useAuth must be used within an AuthProvider');
  }
  return ctx;
}
