import { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { ApiError } from '../api/apiClient';
import { useAuth } from '../context/AuthContext';

const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

const INITIAL_VALUES = {
  fullName: '',
  email: '',
  password: '',
  confirmPassword: '',
  department: '',
  academicYear: '3',
  availabilityHours: '10',
  preferredRole: '',
  bio: '',
};

export default function RegisterPage() {
  const { register } = useAuth();
  const navigate = useNavigate();

  const [values, setValues] = useState(INITIAL_VALUES);
  const [fieldErrors, setFieldErrors] = useState({});
  const [formError, setFormError] = useState('');
  const [submitting, setSubmitting] = useState(false);

  function updateField(field, nextValue) {
    setValues((prev) => ({ ...prev, [field]: nextValue }));
    if (fieldErrors[field]) {
      setFieldErrors((prev) => ({ ...prev, [field]: '' }));
    }
  }

  function validate() {
    const errors = {};
    const fullName = values.fullName.trim();
    const email = values.email.trim();
    const department = values.department.trim();
    const preferredRole = values.preferredRole.trim();
    const bio = values.bio.trim();
    const academicYearNum = Number(values.academicYear);
    const availabilityHoursNum = Number(values.availabilityHours);

    if (!fullName) {
      errors.fullName = 'Full name is required.';
    } else if (fullName.length > 120) {
      errors.fullName = 'Full name must not exceed 120 characters.';
    }

    if (!email) {
      errors.email = 'Email is required.';
    } else if (!EMAIL_PATTERN.test(email)) {
      errors.email = 'Please enter a valid academic or personal email address.';
    } else if (email.length > 160) {
      errors.email = 'Email must not exceed 160 characters.';
    }

    if (!values.password || !values.password.trim()) {
      errors.password = 'Password is required.';
    } else if (values.password.length < 6 || values.password.length > 128) {
      errors.password = 'Password must be between 6 and 128 characters.';
    }

    if (!values.confirmPassword) {
      errors.confirmPassword = 'Please confirm your password.';
    } else if (values.confirmPassword !== values.password) {
      errors.confirmPassword = 'Passwords do not match.';
    }

    if (!department) {
      errors.department = 'Department is required.';
    } else if (department.length > 100) {
      errors.department = 'Department must not exceed 100 characters.';
    }

    if (
      values.academicYear === '' ||
      !Number.isInteger(academicYearNum) ||
      academicYearNum < 1 ||
      academicYearNum > 6
    ) {
      errors.academicYear = 'Academic year must be between 1 and 6.';
    }

    if (
      values.availabilityHours === '' ||
      !Number.isInteger(availabilityHoursNum) ||
      availabilityHoursNum < 1 ||
      availabilityHoursNum > 60
    ) {
      errors.availabilityHours = 'Availability hours must be between 1 and 60.';
    }

    if (preferredRole.length > 80) {
      errors.preferredRole = 'Preferred role must not exceed 80 characters.';
    }

    if (bio.length > 2000) {
      errors.bio = 'Bio must not exceed 2000 characters.';
    }

    return errors;
  }

  async function handleSubmit(event) {
    event.preventDefault();
    setFormError('');

    const errors = validate();
    setFieldErrors(errors);
    if (Object.keys(errors).length > 0) {
      return;
    }

    setSubmitting(true);
    try {
      const createdStudent = await register({
        fullName: values.fullName,
        email: values.email,
        password: values.password,
        department: values.department,
        academicYear: values.academicYear,
        availabilityHours: values.availabilityHours,
        preferredRole: values.preferredRole,
        bio: values.bio,
      });

      navigate('/login', {
        replace: true,
        state: {
          registrationSuccess: `Account created for ${createdStudent.fullName}. Please sign in to continue.`,
          registeredEmail: createdStudent.email,
        },
      });
    } catch (error) {
      if (error instanceof ApiError) {
        if (error.status === 409) {
          const message = error.message || 'An account with this email already exists.';
          setFieldErrors((prev) => ({ ...prev, email: message }));
          setFormError(message);
        } else if (error.status === 400) {
          if (error.fieldErrors && Object.keys(error.fieldErrors).length > 0) {
            setFieldErrors(error.fieldErrors);
          }
          setFormError(error.message || 'Please review the highlighted fields.');
        } else {
          setFormError(error.message || 'Registration failed. Please try again.');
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
      <div className="sb-auth-card sb-auth-card-wide sb-card">
        <div className="sb-auth-header">
          <div className="sb-auth-brand">SkillBridge</div>
          <h1 className="sb-auth-title">Create your student account</h1>
          <p className="sb-auth-subtitle">
            Register once to manage your skills, discover projects, and join student teams.
          </p>
        </div>

        <form className="sb-form" onSubmit={handleSubmit} noValidate>
          {formError && (
            <div className="sb-alert sb-alert-error" role="alert">
              {formError}
            </div>
          )}

          <div className="sb-form-grid">
            <div className="sb-field">
              <label className="sb-label" htmlFor="reg-full-name">
                Full name
              </label>
              <input
                id="reg-full-name"
                name="fullName"
                type="text"
                autoComplete="name"
                className={`sb-input ${fieldErrors.fullName ? 'sb-input-error' : ''}`}
                value={values.fullName}
                onChange={(e) => updateField('fullName', e.target.value)}
                placeholder="Neha Rao"
                disabled={submitting}
                aria-invalid={Boolean(fieldErrors.fullName)}
                aria-describedby={fieldErrors.fullName ? 'reg-full-name-error' : undefined}
              />
              {fieldErrors.fullName && (
                <span id="reg-full-name-error" className="sb-field-error">
                  {fieldErrors.fullName}
                </span>
              )}
            </div>

            <div className="sb-field">
              <label className="sb-label" htmlFor="reg-email">
                Email address
              </label>
              <input
                id="reg-email"
                name="email"
                type="email"
                autoComplete="email"
                className={`sb-input ${fieldErrors.email ? 'sb-input-error' : ''}`}
                value={values.email}
                onChange={(e) => updateField('email', e.target.value)}
                placeholder="neha@university.edu"
                disabled={submitting}
                aria-invalid={Boolean(fieldErrors.email)}
                aria-describedby={fieldErrors.email ? 'reg-email-error' : undefined}
              />
              {fieldErrors.email && (
                <span id="reg-email-error" className="sb-field-error">
                  {fieldErrors.email}
                </span>
              )}
            </div>
          </div>

          <div className="sb-form-grid">
            <div className="sb-field">
              <label className="sb-label" htmlFor="reg-password">
                Password
              </label>
              <input
                id="reg-password"
                name="password"
                type="password"
                autoComplete="new-password"
                className={`sb-input ${fieldErrors.password ? 'sb-input-error' : ''}`}
                value={values.password}
                onChange={(e) => updateField('password', e.target.value)}
                placeholder="6 to 128 characters"
                disabled={submitting}
                aria-invalid={Boolean(fieldErrors.password)}
                aria-describedby={fieldErrors.password ? 'reg-password-error' : undefined}
              />
              {fieldErrors.password && (
                <span id="reg-password-error" className="sb-field-error">
                  {fieldErrors.password}
                </span>
              )}
            </div>

            <div className="sb-field">
              <label className="sb-label" htmlFor="reg-confirm-password">
                Confirm password
              </label>
              <input
                id="reg-confirm-password"
                name="confirmPassword"
                type="password"
                autoComplete="new-password"
                className={`sb-input ${fieldErrors.confirmPassword ? 'sb-input-error' : ''}`}
                value={values.confirmPassword}
                onChange={(e) => updateField('confirmPassword', e.target.value)}
                placeholder="Re-enter password"
                disabled={submitting}
                aria-invalid={Boolean(fieldErrors.confirmPassword)}
                aria-describedby={
                  fieldErrors.confirmPassword ? 'reg-confirm-password-error' : undefined
                }
              />
              {fieldErrors.confirmPassword && (
                <span id="reg-confirm-password-error" className="sb-field-error">
                  {fieldErrors.confirmPassword}
                </span>
              )}
            </div>
          </div>

          <div className="sb-form-grid">
            <div className="sb-field">
              <label className="sb-label" htmlFor="reg-department">
                Department
              </label>
              <input
                id="reg-department"
                name="department"
                type="text"
                className={`sb-input ${fieldErrors.department ? 'sb-input-error' : ''}`}
                value={values.department}
                onChange={(e) => updateField('department', e.target.value)}
                placeholder="Computer Science"
                disabled={submitting}
                aria-invalid={Boolean(fieldErrors.department)}
                aria-describedby={fieldErrors.department ? 'reg-department-error' : undefined}
              />
              {fieldErrors.department && (
                <span id="reg-department-error" className="sb-field-error">
                  {fieldErrors.department}
                </span>
              )}
            </div>

            <div className="sb-form-grid">
              <div className="sb-field">
                <label className="sb-label" htmlFor="reg-academic-year">
                  Academic year
                </label>
                <input
                  id="reg-academic-year"
                  name="academicYear"
                  type="number"
                  min={1}
                  max={6}
                  className={`sb-input ${fieldErrors.academicYear ? 'sb-input-error' : ''}`}
                  value={values.academicYear}
                  onChange={(e) => updateField('academicYear', e.target.value)}
                  disabled={submitting}
                  aria-invalid={Boolean(fieldErrors.academicYear)}
                  aria-describedby={
                    fieldErrors.academicYear ? 'reg-academic-year-error' : undefined
                  }
                />
                {fieldErrors.academicYear && (
                  <span id="reg-academic-year-error" className="sb-field-error">
                    {fieldErrors.academicYear}
                  </span>
                )}
              </div>

              <div className="sb-field">
                <label className="sb-label" htmlFor="reg-availability">
                  Hours / week
                </label>
                <input
                  id="reg-availability"
                  name="availabilityHours"
                  type="number"
                  min={1}
                  max={60}
                  className={`sb-input ${fieldErrors.availabilityHours ? 'sb-input-error' : ''}`}
                  value={values.availabilityHours}
                  onChange={(e) => updateField('availabilityHours', e.target.value)}
                  disabled={submitting}
                  aria-invalid={Boolean(fieldErrors.availabilityHours)}
                  aria-describedby={
                    fieldErrors.availabilityHours ? 'reg-availability-error' : undefined
                  }
                />
                {fieldErrors.availabilityHours && (
                  <span id="reg-availability-error" className="sb-field-error">
                    {fieldErrors.availabilityHours}
                  </span>
                )}
              </div>
            </div>
          </div>

          <div className="sb-field">
            <label className="sb-label" htmlFor="reg-preferred-role">
              Preferred role <span className="sb-label-optional">(optional)</span>
            </label>
            <input
              id="reg-preferred-role"
              name="preferredRole"
              type="text"
              className={`sb-input ${fieldErrors.preferredRole ? 'sb-input-error' : ''}`}
              value={values.preferredRole}
              onChange={(e) => updateField('preferredRole', e.target.value)}
              placeholder="Full-Stack Developer"
              disabled={submitting}
              aria-invalid={Boolean(fieldErrors.preferredRole)}
              aria-describedby={fieldErrors.preferredRole ? 'reg-preferred-role-error' : undefined}
            />
            {fieldErrors.preferredRole && (
              <span id="reg-preferred-role-error" className="sb-field-error">
                {fieldErrors.preferredRole}
              </span>
            )}
          </div>

          <div className="sb-field">
            <label className="sb-label" htmlFor="reg-bio">
              Bio <span className="sb-label-optional">(optional)</span>
            </label>
            <textarea
              id="reg-bio"
              name="bio"
              rows={3}
              className={`sb-textarea ${fieldErrors.bio ? 'sb-input-error' : ''}`}
              value={values.bio}
              onChange={(e) => updateField('bio', e.target.value)}
              placeholder="Briefly share your technical interests and project background..."
              disabled={submitting}
              aria-invalid={Boolean(fieldErrors.bio)}
              aria-describedby={fieldErrors.bio ? 'reg-bio-error' : undefined}
            />
            {fieldErrors.bio && (
              <span id="reg-bio-error" className="sb-field-error">
                {fieldErrors.bio}
              </span>
            )}
          </div>

          <button type="submit" className="sb-btn sb-btn-primary sb-btn-block" disabled={submitting}>
            {submitting ? 'Creating Account...' : 'Create Account'}
          </button>
        </form>

        <div className="sb-auth-footer">
          Already have an account? <Link to="/login">Sign in</Link>
        </div>
      </div>
    </div>
  );
}
