import { useEffect, useState } from 'react';
import { ApiError } from '../api/apiClient';

function toFormValues(profile) {
  return {
    fullName: profile?.fullName || '',
    department: profile?.department || '',
    academicYear: String(profile?.academicYear ?? 1),
    availabilityHours: String(profile?.availabilityHours ?? 10),
    preferredRole: profile?.preferredRole || '',
    bio: profile?.bio || '',
  };
}

function validateProfile(values) {
  const errors = {};
  const fullName = values.fullName.trim();
  const department = values.department.trim();
  const yearNum = Number(values.academicYear);
  const hoursNum = Number(values.availabilityHours);
  const preferredRole = values.preferredRole.trim();
  const bio = values.bio.trim();

  if (!fullName) {
    errors.fullName = 'Full name cannot be empty.';
  } else if (fullName.length > 120) {
    errors.fullName = 'Full name must not exceed 120 characters.';
  }

  if (!department) {
    errors.department = 'Department cannot be empty.';
  } else if (department.length > 100) {
    errors.department = 'Department must not exceed 100 characters.';
  }

  if (values.academicYear === '' || !Number.isInteger(yearNum) || yearNum < 1 || yearNum > 6) {
    errors.academicYear = 'Academic year must be between 1 and 6.';
  }

  if (values.availabilityHours === '' || !Number.isInteger(hoursNum) || hoursNum < 1 || hoursNum > 60) {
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

export default function ProfileDetailsCard({ profile, onSave }) {
  const [editing, setEditing] = useState(false);
  const [values, setValues] = useState(() => toFormValues(profile));
  const [fieldErrors, setFieldErrors] = useState({});
  const [saveError, setSaveError] = useState('');
  const [saveSuccess, setSaveSuccess] = useState('');
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    if (!editing) {
      setValues(toFormValues(profile));
    }
  }, [profile, editing]);

  function startEditing() {
    setValues(toFormValues(profile));
    setFieldErrors({});
    setSaveError('');
    setSaveSuccess('');
    setEditing(true);
  }

  function handleCancel() {
    setValues(toFormValues(profile));
    setFieldErrors({});
    setSaveError('');
    setEditing(false);
  }

  function updateField(field, nextValue) {
    setValues((prev) => ({ ...prev, [field]: nextValue }));
    if (fieldErrors[field]) {
      setFieldErrors((prev) => ({ ...prev, [field]: '' }));
    }
  }

  async function handleSubmit(event) {
    event.preventDefault();
    setSaveError('');
    setSaveSuccess('');

    const errors = validateProfile(values);
    setFieldErrors(errors);
    if (Object.keys(errors).length > 0) {
      return;
    }

    setSaving(true);
    try {
      await onSave({
        fullName: values.fullName,
        department: values.department,
        academicYear: Number(values.academicYear),
        availabilityHours: Number(values.availabilityHours),
        preferredRole: values.preferredRole,
        bio: values.bio,
      });
      setEditing(false);
      setSaveSuccess('Profile updated successfully.');
    } catch (error) {
      if (error instanceof ApiError) {
        if (error.fieldErrors && Object.keys(error.fieldErrors).length > 0) {
          setFieldErrors(error.fieldErrors);
        }
        setSaveError(error.message || 'Unable to update profile.');
      } else {
        setSaveError('Unable to reach the server to save your profile.');
      }
    } finally {
      setSaving(false);
    }
  }

  return (
    <section className="sb-card sb-panel" aria-label="Profile details">
      <div className="sb-panel-header">
        <div>
          <h2 className="sb-section-title">Personal & Academic Profile</h2>
          <p className="sb-section-subtitle">
            Keep your availability and role preferences current for project owners.
          </p>
        </div>

        {!editing && (
          <button type="button" className="sb-btn" onClick={startEditing}>
            Edit Profile
          </button>
        )}
      </div>

      {saveSuccess && (
        <div className="sb-alert sb-alert-success" role="status">
          {saveSuccess}
        </div>
      )}

      {saveError && (
        <div className="sb-alert sb-alert-error" role="alert">
          {saveError}
        </div>
      )}

      {!editing ? (
        <dl className="sb-profile-dl">
          <div className="sb-profile-dl-item">
            <dt>Full name</dt>
            <dd>{profile.fullName}</dd>
          </div>
          <div className="sb-profile-dl-item">
            <dt>Email address</dt>
            <dd>{profile.email}</dd>
          </div>
          <div className="sb-profile-dl-item">
            <dt>Department</dt>
            <dd>{profile.department}</dd>
          </div>
          <div className="sb-profile-dl-item">
            <dt>Academic year</dt>
            <dd>Year {profile.academicYear}</dd>
          </div>
          <div className="sb-profile-dl-item">
            <dt>Weekly availability</dt>
            <dd>{profile.availabilityHours} hrs / week</dd>
          </div>
          <div className="sb-profile-dl-item">
            <dt>Preferred role</dt>
            <dd>{profile.preferredRole || 'Not specified'}</dd>
          </div>
          <div className="sb-profile-dl-item sb-profile-dl-full">
            <dt>Bio</dt>
            <dd>{profile.bio || 'No bio added yet.'}</dd>
          </div>
        </dl>
      ) : (
        <form className="sb-form" onSubmit={handleSubmit} noValidate>
          <div className="sb-form-grid">
            <div className="sb-field">
              <label className="sb-label" htmlFor="profile-full-name">
                Full name
              </label>
              <input
                id="profile-full-name"
                name="fullName"
                type="text"
                className={`sb-input ${fieldErrors.fullName ? 'sb-input-error' : ''}`}
                value={values.fullName}
                onChange={(e) => updateField('fullName', e.target.value)}
                disabled={saving}
                aria-invalid={Boolean(fieldErrors.fullName)}
                aria-describedby={fieldErrors.fullName ? 'profile-full-name-error' : undefined}
              />
              {fieldErrors.fullName && (
                <span id="profile-full-name-error" className="sb-field-error">
                  {fieldErrors.fullName}
                </span>
              )}
            </div>

            <div className="sb-field">
              <label className="sb-label" htmlFor="profile-email">
                Email address <span className="sb-label-optional">(read-only)</span>
              </label>
              <input
                id="profile-email"
                type="email"
                className="sb-input sb-input-readonly"
                value={profile.email || ''}
                readOnly
                disabled
              />
            </div>
          </div>

          <div className="sb-form-grid">
            <div className="sb-field">
              <label className="sb-label" htmlFor="profile-department">
                Department
              </label>
              <input
                id="profile-department"
                name="department"
                type="text"
                className={`sb-input ${fieldErrors.department ? 'sb-input-error' : ''}`}
                value={values.department}
                onChange={(e) => updateField('department', e.target.value)}
                disabled={saving}
                aria-invalid={Boolean(fieldErrors.department)}
                aria-describedby={fieldErrors.department ? 'profile-department-error' : undefined}
              />
              {fieldErrors.department && (
                <span id="profile-department-error" className="sb-field-error">
                  {fieldErrors.department}
                </span>
              )}
            </div>

            <div className="sb-form-grid">
              <div className="sb-field">
                <label className="sb-label" htmlFor="profile-academic-year">
                  Academic year
                </label>
                <input
                  id="profile-academic-year"
                  name="academicYear"
                  type="number"
                  min={1}
                  max={6}
                  className={`sb-input ${fieldErrors.academicYear ? 'sb-input-error' : ''}`}
                  value={values.academicYear}
                  onChange={(e) => updateField('academicYear', e.target.value)}
                  disabled={saving}
                  aria-invalid={Boolean(fieldErrors.academicYear)}
                  aria-describedby={fieldErrors.academicYear ? 'profile-year-error' : undefined}
                />
                {fieldErrors.academicYear && (
                  <span id="profile-year-error" className="sb-field-error">
                    {fieldErrors.academicYear}
                  </span>
                )}
              </div>

              <div className="sb-field">
                <label className="sb-label" htmlFor="profile-availability">
                  Hours / week
                </label>
                <input
                  id="profile-availability"
                  name="availabilityHours"
                  type="number"
                  min={1}
                  max={60}
                  className={`sb-input ${fieldErrors.availabilityHours ? 'sb-input-error' : ''}`}
                  value={values.availabilityHours}
                  onChange={(e) => updateField('availabilityHours', e.target.value)}
                  disabled={saving}
                  aria-invalid={Boolean(fieldErrors.availabilityHours)}
                  aria-describedby={fieldErrors.availabilityHours ? 'profile-hours-error' : undefined}
                />
                {fieldErrors.availabilityHours && (
                  <span id="profile-hours-error" className="sb-field-error">
                    {fieldErrors.availabilityHours}
                  </span>
                )}
              </div>
            </div>
          </div>

          <div className="sb-field">
            <label className="sb-label" htmlFor="profile-preferred-role">
              Preferred role
            </label>
            <input
              id="profile-preferred-role"
              name="preferredRole"
              type="text"
              className={`sb-input ${fieldErrors.preferredRole ? 'sb-input-error' : ''}`}
              value={values.preferredRole}
              onChange={(e) => updateField('preferredRole', e.target.value)}
              disabled={saving}
              aria-invalid={Boolean(fieldErrors.preferredRole)}
              aria-describedby={fieldErrors.preferredRole ? 'profile-role-error' : undefined}
            />
            {fieldErrors.preferredRole && (
              <span id="profile-role-error" className="sb-field-error">
                {fieldErrors.preferredRole}
              </span>
            )}
          </div>

          <div className="sb-field">
            <label className="sb-label" htmlFor="profile-bio">
              Bio
            </label>
            <textarea
              id="profile-bio"
              name="bio"
              rows={3}
              className={`sb-textarea ${fieldErrors.bio ? 'sb-input-error' : ''}`}
              value={values.bio}
              onChange={(e) => updateField('bio', e.target.value)}
              disabled={saving}
              aria-invalid={Boolean(fieldErrors.bio)}
              aria-describedby={fieldErrors.bio ? 'profile-bio-error' : undefined}
            />
            {fieldErrors.bio && (
              <span id="profile-bio-error" className="sb-field-error">
                {fieldErrors.bio}
              </span>
            )}
          </div>

          <div className="sb-form-actions">
            <button type="submit" className="sb-btn sb-btn-primary" disabled={saving}>
              {saving ? 'Saving...' : 'Save Changes'}
            </button>
            <button type="button" className="sb-btn" onClick={handleCancel} disabled={saving}>
              Cancel
            </button>
          </div>
        </form>
      )}
    </section>
  );
}
