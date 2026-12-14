import { useState } from 'react';
import { ApiError } from '../api/apiClient';
import { PROJECT_STATUS_LABELS, PROJECT_STATUSES } from '../api/projectsApi';

function buildInitialValues(project) {
  return {
    title: project?.title || '',
    description: project?.description || '',
    category: project?.category || '',
    status: project?.status || 'OPEN',
    maxTeamSize: String(project?.maxTeamSize ?? 4),
    deadlineWeeks: String(project?.deadlineWeeks ?? 8),
  };
}

function validateValues(values, isEditMode, minTeamSize) {
  const errors = {};
  const title = values.title.trim();
  const description = values.description.trim();
  const category = values.category.trim();
  const teamSize = Number(values.maxTeamSize);
  const deadline = Number(values.deadlineWeeks);

  if (!title) {
    errors.title = isEditMode ? 'Project title cannot be blank.' : 'Project title is required.';
  } else if (title.length > 150) {
    errors.title = 'Project title must not exceed 150 characters.';
  }

  if (!description) {
    errors.description = 'Project description is required.';
  } else if (description.length > 5000) {
    errors.description = 'Project description must not exceed 5000 characters.';
  }

  if (category.length > 80) {
    errors.category = 'Category must not exceed 80 characters.';
  }

  if (isEditMode && !PROJECT_STATUSES.includes(values.status)) {
    errors.status = 'Please choose a valid project status.';
  }

  if (
    values.maxTeamSize === '' ||
    !Number.isInteger(teamSize) ||
    teamSize < 2 ||
    teamSize > 12
  ) {
    errors.maxTeamSize = 'Max team size must be between 2 and 12.';
  } else if (isEditMode && teamSize < minTeamSize) {
    errors.maxTeamSize = `Max team size cannot be less than current team members (${minTeamSize}).`;
  }

  if (
    values.deadlineWeeks === '' ||
    !Number.isInteger(deadline) ||
    deadline < 1 ||
    deadline > 52
  ) {
    errors.deadlineWeeks = 'Deadline weeks must be between 1 and 52.';
  }

  return errors;
}

export default function ProjectForm({
  mode = 'create',
  initialProject = null,
  onSubmit,
  onCancel,
}) {
  const isEditMode = mode === 'edit';
  const currentMemberCount = Array.isArray(initialProject?.members)
    ? initialProject.members.length
    : 0;
  const minAllowedTeamSize = isEditMode ? Math.max(2, currentMemberCount) : 2;
  const [values, setValues] = useState(() => buildInitialValues(initialProject));
  const [fieldErrors, setFieldErrors] = useState({});
  const [formError, setFormError] = useState('');
  const [submitting, setSubmitting] = useState(false);

  function updateField(field, nextValue) {
    setValues((prev) => ({ ...prev, [field]: nextValue }));
    if (fieldErrors[field]) {
      setFieldErrors((prev) => ({ ...prev, [field]: '' }));
    }
  }

  async function handleSubmit(event) {
    event.preventDefault();
    setFormError('');

    const errors = validateValues(values, isEditMode, minAllowedTeamSize);
    setFieldErrors(errors);
    if (Object.keys(errors).length > 0) {
      return;
    }

    const payload = {
      title: values.title,
      description: values.description,
      category: values.category,
      maxTeamSize: Number(values.maxTeamSize),
      deadlineWeeks: Number(values.deadlineWeeks),
    };
    if (isEditMode) {
      payload.status = values.status;
    }

    setSubmitting(true);
    try {
      await onSubmit(payload);
    } catch (error) {
      if (error instanceof ApiError) {
        if (error.fieldErrors && Object.keys(error.fieldErrors).length > 0) {
          setFieldErrors(error.fieldErrors);
        }
        setFormError(error.message || 'Unable to save project.');
      } else {
        setFormError('Unable to reach the server. Please try again.');
      }
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <form className="sb-form" onSubmit={handleSubmit} noValidate>
      {formError && (
        <div className="sb-alert sb-alert-error" role="alert">
          {formError}
        </div>
      )}

      <div className="sb-form-grid">
        <div className="sb-field">
          <label className="sb-label" htmlFor="project-title">
            Project title
          </label>
          <input
            id="project-title"
            name="title"
            type="text"
            className={`sb-input ${fieldErrors.title ? 'sb-input-error' : ''}`}
            value={values.title}
            onChange={(e) => updateField('title', e.target.value)}
            placeholder="Distributed Study Planner"
            disabled={submitting}
            aria-invalid={Boolean(fieldErrors.title)}
            aria-describedby={fieldErrors.title ? 'project-title-error' : undefined}
          />
          {fieldErrors.title && (
            <span id="project-title-error" className="sb-field-error">
              {fieldErrors.title}
            </span>
          )}
        </div>

        <div className="sb-field">
          <label className="sb-label" htmlFor="project-category">
            Category <span className="sb-label-optional">(optional)</span>
          </label>
          <input
            id="project-category"
            name="category"
            type="text"
            className={`sb-input ${fieldErrors.category ? 'sb-input-error' : ''}`}
            value={values.category}
            onChange={(e) => updateField('category', e.target.value)}
            placeholder="Software Engineering"
            disabled={submitting}
            aria-invalid={Boolean(fieldErrors.category)}
            aria-describedby={fieldErrors.category ? 'project-category-error' : undefined}
          />
          {fieldErrors.category && (
            <span id="project-category-error" className="sb-field-error">
              {fieldErrors.category}
            </span>
          )}
        </div>
      </div>

      <div className="sb-field">
        <label className="sb-label" htmlFor="project-description">
          Description
        </label>
        <textarea
          id="project-description"
          name="description"
          rows={4}
          className={`sb-textarea ${fieldErrors.description ? 'sb-input-error' : ''}`}
          value={values.description}
          onChange={(e) => updateField('description', e.target.value)}
          placeholder="Outline project goals, deliverables, and expected collaboration cadence..."
          disabled={submitting}
          aria-invalid={Boolean(fieldErrors.description)}
          aria-describedby={fieldErrors.description ? 'project-description-error' : undefined}
        />
        {fieldErrors.description && (
          <span id="project-description-error" className="sb-field-error">
            {fieldErrors.description}
          </span>
        )}
      </div>

      <div className="sb-form-grid">
        <div className="sb-field">
          <label className="sb-label" htmlFor="project-team-size">
            Max team size (2–12)
          </label>
          <input
            id="project-team-size"
            name="maxTeamSize"
            type="number"
            min={minAllowedTeamSize}
            max={12}
            className={`sb-input ${fieldErrors.maxTeamSize ? 'sb-input-error' : ''}`}
            value={values.maxTeamSize}
            onChange={(e) => updateField('maxTeamSize', e.target.value)}
            disabled={submitting}
            aria-invalid={Boolean(fieldErrors.maxTeamSize)}
            aria-describedby={fieldErrors.maxTeamSize ? 'project-team-size-error' : undefined}
          />
          {fieldErrors.maxTeamSize && (
            <span id="project-team-size-error" className="sb-field-error">
              {fieldErrors.maxTeamSize}
            </span>
          )}
        </div>

        <div className="sb-field">
          <label className="sb-label" htmlFor="project-deadline">
            Deadline (weeks, 1–52)
          </label>
          <input
            id="project-deadline"
            name="deadlineWeeks"
            type="number"
            min={1}
            max={52}
            className={`sb-input ${fieldErrors.deadlineWeeks ? 'sb-input-error' : ''}`}
            value={values.deadlineWeeks}
            onChange={(e) => updateField('deadlineWeeks', e.target.value)}
            disabled={submitting}
            aria-invalid={Boolean(fieldErrors.deadlineWeeks)}
            aria-describedby={fieldErrors.deadlineWeeks ? 'project-deadline-error' : undefined}
          />
          {fieldErrors.deadlineWeeks && (
            <span id="project-deadline-error" className="sb-field-error">
              {fieldErrors.deadlineWeeks}
            </span>
          )}
        </div>
      </div>

      {isEditMode && (
        <div className="sb-field">
          <label className="sb-label" htmlFor="project-status">
            Status
          </label>
          <select
            id="project-status"
            name="status"
            className={`sb-select ${fieldErrors.status ? 'sb-input-error' : ''}`}
            value={values.status}
            onChange={(e) => updateField('status', e.target.value)}
            disabled={submitting}
            aria-invalid={Boolean(fieldErrors.status)}
            aria-describedby={fieldErrors.status ? 'project-status-error' : undefined}
          >
            {PROJECT_STATUSES.map((statusOption) => (
              <option key={statusOption} value={statusOption}>
                {PROJECT_STATUS_LABELS[statusOption]} ({statusOption})
              </option>
            ))}
          </select>
          {fieldErrors.status && (
            <span id="project-status-error" className="sb-field-error">
              {fieldErrors.status}
            </span>
          )}
        </div>
      )}

      <div className="sb-form-actions">
        <button type="submit" className="sb-btn sb-btn-primary" disabled={submitting}>
          {submitting
            ? isEditMode
              ? 'Saving...'
              : 'Creating...'
            : isEditMode
              ? 'Save Project'
              : 'Create Project'}
        </button>
        {onCancel && (
          <button type="button" className="sb-btn" onClick={onCancel} disabled={submitting}>
            Cancel
          </button>
        )}
      </div>
    </form>
  );
}
