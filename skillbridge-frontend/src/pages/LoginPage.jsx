import { useState } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import { ApiError } from '../api/apiClient';
import { useAuth } from '../context/AuthContext';

const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

function resolveSafeRedirectTarget(candidate) {
  if (typeof candidate !== 'string' || !candidate.startsWith('/')) {
    return '/dashboard';
  }
  if (candidate === '/login' || candidate === '/register') {
    return '/dashboard';
  }
  return candidate;
}

export default function LoginPage() {
  const { login, sessionExpiredNotice, clearSessionExpiredNotice } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();

  const registrationSuccess = location.state?.registrationSuccess || null;
  const initialEmail = location.state?.registeredEmail || '';

  const [email, setEmail] = useState(initialEmail);
  const [password, setPassword] = useState('');
  const [fieldErrors, setFieldErrors] = useState({});
  const [formError, setFormError] = useState('');
  const [submitting, setSubmitting] = useState(false);

  function validate() {
    const errors = {};
    const trimmedEmail = email.trim();

    if (!trimmedEmail) {
      errors.email = 'Email is required.';
    } else if (!EMAIL_PATTERN.test(trimmedEmail)) {
      errors.email = 'Please enter a valid email address.';
    } else if (trimmedEmail.length > 160) {
      errors.email = 'Email must not exceed 160 characters.';
    }

    if (!password) {
      errors.password = 'Password is required.';
    } else if (password.length > 128) {
      errors.password = 'Password must not exceed 128 characters.';
    }

    return errors;
  }

  async function handleSubmit(event) {
    event.preventDefault();
    setFormError('');
    clearSessionExpiredNotice();

    const errors = validate();
    setFieldErrors(errors);
    if (Object.keys(errors).length > 0) {
      return;
    }

    setSubmitting(true);
    try {
      await login({ email, password });
      const target = resolveSafeRedirectTarget(location.state?.from);
      navigate(target, { replace: true });
    } catch (error) {
      if (error instanceof ApiError) {
        if (error.status === 400 && error.fieldErrors && Object.keys(error.fieldErrors).length > 0) {
          setFieldErrors(error.fieldErrors);
          setFormError(error.message || 'Please check your input.');
        } else if (error.status === 401) {
          setFormError('Invalid email or password.');
        } else {
          setFormError(error.message || 'Unable to sign in right now. Please try again.');
        }
      } else {
        setFormError('Unable to reach the SkillBridge server. Please try again.');
      }
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <div className="sb-auth-wrapper">
      <div className="sb-auth-card sb-card">
        <div className="sb-auth-header">
          <div className="sb-auth-brand">SkillBridge</div>
          <h1 className="sb-auth-title">Sign in</h1>
          <p className="sb-auth-subtitle">Access your projects, skills, and team invitations.</p>
        </div>

        <form className="sb-form" onSubmit={handleSubmit} noValidate>
          {registrationSuccess && (
            <div className="sb-alert sb-alert-success" role="status">
              {registrationSuccess}
            </div>
          )}

          {sessionExpiredNotice && !registrationSuccess && !formError && (
            <div className="sb-alert sb-alert-info" role="status">
              {sessionExpiredNotice}
            </div>
          )}

          {formError && (
            <div className="sb-alert sb-alert-error" role="alert">
              {formError}
            </div>
          )}

          <div className="sb-field">
            <label className="sb-label" htmlFor="login-email">
              Email address
            </label>
            <input
              id="login-email"
              name="email"
              type="email"
              autoComplete="email"
              className={`sb-input ${fieldErrors.email ? 'sb-input-error' : ''}`}
              value={email}
              onChange={(e) => {
                setEmail(e.target.value);
                if (fieldErrors.email) {
                  setFieldErrors((prev) => ({ ...prev, email: '' }));
                }
              }}
              placeholder="student@university.edu"
              disabled={submitting}
              aria-invalid={Boolean(fieldErrors.email)}
              aria-describedby={fieldErrors.email ? 'login-email-error' : undefined}
            />
            {fieldErrors.email && (
              <span id="login-email-error" className="sb-field-error">
                {fieldErrors.email}
              </span>
            )}
          </div>

          <div className="sb-field">
            <label className="sb-label" htmlFor="login-password">
              Password
            </label>
            <input
              id="login-password"
              name="password"
              type="password"
              autoComplete="current-password"
              className={`sb-input ${fieldErrors.password ? 'sb-input-error' : ''}`}
              value={password}
              onChange={(e) => {
                setPassword(e.target.value);
                if (fieldErrors.password) {
                  setFieldErrors((prev) => ({ ...prev, password: '' }));
                }
              }}
              placeholder="Enter your password"
              disabled={submitting}
              aria-invalid={Boolean(fieldErrors.password)}
              aria-describedby={fieldErrors.password ? 'login-password-error' : undefined}
            />
            {fieldErrors.password && (
              <span id="login-password-error" className="sb-field-error">
                {fieldErrors.password}
              </span>
            )}
          </div>

          <button type="submit" className="sb-btn sb-btn-primary sb-btn-block" disabled={submitting}>
            {submitting ? 'Signing in...' : 'Sign In'}
          </button>
        </form>

        <div className="sb-auth-footer">
          New to SkillBridge? <Link to="/register">Create a student account</Link>
        </div>
      </div>
    </div>
  );
}
