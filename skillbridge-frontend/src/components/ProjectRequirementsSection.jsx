import { useEffect, useMemo, useState } from 'react';
import { ApiError } from '../api/apiClient';
import EmptyState from './EmptyState';
import { PROFICIENCY_OPTIONS } from './SkillsManagerSection';
import StatusBadge from './StatusBadge';

function formatProficiency(level) {
  const match = PROFICIENCY_OPTIONS.find((option) => option.value === Number(level));
  return match ? match.label : `Level ${level}`;
}

export default function ProjectRequirementsSection({
  requirements,
  isOwner,
  catalog,
  catalogLoading,
  catalogError,
  onRetryCatalog,
  onAddRequirement,
  onUpdateRequirement,
  onRemoveRequirement,
}) {
  const [selectedCatalogId, setSelectedCatalogId] = useState('');
  const [minProficiency, setMinProficiency] = useState('3');
  const [weight, setWeight] = useState('5');
  const [mandatory, setMandatory] = useState(true);
  const [adding, setAdding] = useState(false);

  const [editingSkillId, setEditingSkillId] = useState(null);
  const [editMinProficiency, setEditMinProficiency] = useState('3');
  const [editWeight, setEditWeight] = useState('5');
  const [editMandatory, setEditMandatory] = useState(true);
  const [updatingSkillId, setUpdatingSkillId] = useState(null);

  const [confirmRemoveId, setConfirmRemoveId] = useState(null);
  const [removingSkillId, setRemovingSkillId] = useState(null);

  const [feedback, setFeedback] = useState(null);

  const existingIds = useMemo(() => new Set(requirements.map((r) => r.skillId)), [requirements]);
  const existingNames = useMemo(
    () => new Set(requirements.map((r) => (r.skillName || '').trim().toLowerCase())),
    [requirements]
  );

  const availableCatalogSkills = useMemo(
    () =>
      catalog.filter(
        (item) =>
          !existingIds.has(item.id) &&
          !existingNames.has((item.name || '').trim().toLowerCase())
      ),
    [catalog, existingIds, existingNames]
  );

  useEffect(() => {
    if (availableCatalogSkills.length === 0) {
      setSelectedCatalogId('');
      return;
    }
    const stillValid = availableCatalogSkills.some(
      (item) => String(item.id) === String(selectedCatalogId)
    );
    if (!stillValid) {
      setSelectedCatalogId(String(availableCatalogSkills[0].id));
    }
  }, [availableCatalogSkills, selectedCatalogId]);

  function validateParams(profVal, weightVal) {
    const profNum = Number(profVal);
    const weightNum = Number(weightVal);
    if (!Number.isInteger(profNum) || profNum < 1 || profNum > 5) {
      return 'Minimum proficiency must be between 1 and 5.';
    }
    if (Number.isNaN(weightNum) || weightNum <= 0 || weightNum > 10) {
      return 'Weight must be greater than 0 and at most 10.0.';
    }
    return null;
  }

  async function handleAddSubmit(event) {
    event.preventDefault();
    setFeedback(null);

    const chosen = availableCatalogSkills.find(
      (item) => String(item.id) === String(selectedCatalogId)
    );
    if (!chosen) {
      setFeedback({ tone: 'error', message: 'Please select a skill from the catalog.' });
      return;
    }
    if (existingNames.has(chosen.name.trim().toLowerCase())) {
      setFeedback({
        tone: 'error',
        message: `${chosen.name} is already required on this project. Edit it below instead.`,
      });
      return;
    }

    const validationError = validateParams(minProficiency, weight);
    if (validationError) {
      setFeedback({ tone: 'error', message: validationError });
      return;
    }

    setAdding(true);
    try {
      await onAddRequirement({
        skillName: chosen.name,
        category: chosen.category || '',
        minProficiency: Number(minProficiency),
        weight: Number(weight),
        mandatory,
      });
      setMinProficiency('3');
      setWeight('5');
      setMandatory(true);
      setFeedback({ tone: 'success', message: `${chosen.name} requirement added.` });
    } catch (error) {
      setFeedback({
        tone: 'error',
        message: error instanceof ApiError ? error.message : 'Unable to add requirement right now.',
      });
    } finally {
      setAdding(false);
    }
  }

  function startEditing(req) {
    setConfirmRemoveId(null);
    setFeedback(null);
    setEditingSkillId(req.skillId);
    setEditMinProficiency(String(req.minProficiency));
    setEditWeight(String(req.weight));
    setEditMandatory(Boolean(req.mandatory));
  }

  async function handleSaveUpdate(req) {
    setFeedback(null);
    const validationError = validateParams(editMinProficiency, editWeight);
    if (validationError) {
      setFeedback({ tone: 'error', message: validationError });
      return;
    }

    setUpdatingSkillId(req.skillId);
    try {
      await onUpdateRequirement(req.skillId, {
        minProficiency: Number(editMinProficiency),
        weight: Number(editWeight),
        mandatory: editMandatory,
      });
      setEditingSkillId(null);
      setFeedback({ tone: 'success', message: `Updated ${req.skillName} requirement.` });
    } catch (error) {
      setFeedback({
        tone: 'error',
        message:
          error instanceof ApiError ? error.message : 'Unable to update requirement right now.',
      });
    } finally {
      setUpdatingSkillId(null);
    }
  }

  async function handleConfirmRemove(req) {
    setFeedback(null);
    setRemovingSkillId(req.skillId);
    try {
      await onRemoveRequirement(req.skillId);
      setConfirmRemoveId(null);
      if (editingSkillId === req.skillId) {
        setEditingSkillId(null);
      }
      setFeedback({ tone: 'success', message: `${req.skillName} requirement removed.` });
    } catch (error) {
      setFeedback({
        tone: 'error',
        message:
          error instanceof ApiError ? error.message : 'Unable to remove requirement right now.',
      });
    } finally {
      setRemovingSkillId(null);
    }
  }

  return (
    <section className="sb-card sb-panel" aria-label="Project skill requirements">
      <div className="sb-panel-header">
        <div>
          <h2 className="sb-section-title">Skill Requirements</h2>
          <p className="sb-section-subtitle">
            Required proficiencies, weights (0.5–10), and mandatory status defined for collaborators.
          </p>
        </div>
        <StatusBadge tone="info">{requirements.length} total</StatusBadge>
      </div>

      {feedback && (
        <div
          className={`sb-alert ${feedback.tone === 'success' ? 'sb-alert-success' : 'sb-alert-error'}`}
          role={feedback.tone === 'error' ? 'alert' : 'status'}
        >
          {feedback.message}
        </div>
      )}

      {isOwner && (
        <div className="sb-add-skill-box">
          <h3 className="sb-subsection-title">Add requirement from skills catalog</h3>

          {catalogLoading ? (
            <p className="sb-field-hint" role="status">
              Loading skills catalog...
            </p>
          ) : catalogError ? (
            <div className="sb-catalog-error">
              <span className="sb-field-error">{catalogError}</span>
              <button type="button" className="sb-btn sb-btn-sm" onClick={onRetryCatalog}>
                Retry Catalog
              </button>
            </div>
          ) : catalog.length === 0 ? (
            <p className="sb-field-hint">No skills are currently available in the catalog.</p>
          ) : availableCatalogSkills.length === 0 ? (
            <p className="sb-field-hint">
              All catalog skills are already attached to this project. Edit existing requirements below.
            </p>
          ) : (
            <form className="sb-add-req-form" onSubmit={handleAddSubmit} noValidate>
              <div className="sb-field">
                <label className="sb-label" htmlFor="add-req-skill">
                  Skill
                </label>
                <select
                  id="add-req-skill"
                  className="sb-select"
                  value={selectedCatalogId}
                  onChange={(e) => setSelectedCatalogId(e.target.value)}
                  disabled={adding}
                >
                  {availableCatalogSkills.map((item) => (
                    <option key={item.id} value={String(item.id)}>
                      {item.name}
                      {item.category ? ` (${item.category})` : ''}
                    </option>
                  ))}
                </select>
              </div>

              <div className="sb-field">
                <label className="sb-label" htmlFor="add-req-prof">
                  Min proficiency
                </label>
                <select
                  id="add-req-prof"
                  className="sb-select"
                  value={minProficiency}
                  onChange={(e) => setMinProficiency(e.target.value)}
                  disabled={adding}
                >
                  {PROFICIENCY_OPTIONS.map((option) => (
                    <option key={option.value} value={String(option.value)}>
                      {option.label}
                    </option>
                  ))}
                </select>
              </div>

              <div className="sb-field">
                <label className="sb-label" htmlFor="add-req-weight">
                  Weight (0.5–10)
                </label>
                <input
                  id="add-req-weight"
                  type="number"
                  min={0.5}
                  max={10}
                  step={0.5}
                  className="sb-input"
                  value={weight}
                  onChange={(e) => setWeight(e.target.value)}
                  disabled={adding}
                />
              </div>

              <div className="sb-checkbox-field">
                <label className="sb-checkbox-label" htmlFor="add-req-mandatory">
                  <input
                    id="add-req-mandatory"
                    type="checkbox"
                    checked={mandatory}
                    onChange={(e) => setMandatory(e.target.checked)}
                    disabled={adding}
                  />
                  <span>Mandatory</span>
                </label>
              </div>

              <div className="sb-add-skill-submit">
                <button type="submit" className="sb-btn sb-btn-primary" disabled={adding}>
                  {adding ? 'Adding...' : 'Add Requirement'}
                </button>
              </div>
            </form>
          )}
        </div>
      )}

      {requirements.length === 0 ? (
        <EmptyState
          title="No skill requirements listed yet"
          description={
            isOwner
              ? 'Add technical skill requirements above so suitable teammates can be identified.'
              : 'The project owner has not added skill requirements yet.'
          }
        />
      ) : (
        <div className="sb-item-list">
          {requirements.map((req) => {
            const isEditing = editingSkillId === req.skillId;
            const isConfirmingRemove = confirmRemoveId === req.skillId;
            const isBusy = updatingSkillId === req.skillId || removingSkillId === req.skillId;

            return (
              <article key={req.skillId} className="sb-item-card">
                <div className="sb-item-header">
                  <div className="sb-item-title-group">
                    <div className="sb-item-title-row">
                      <h3 className="sb-item-title">{req.skillName}</h3>
                      {req.category && <StatusBadge tone="info">{req.category}</StatusBadge>}
                      <StatusBadge tone={req.mandatory ? 'warning' : 'success'}>
                        {req.mandatory ? 'Mandatory' : 'Optional'}
                      </StatusBadge>
                    </div>
                    <div className="sb-item-meta">
                      <span>Min: {formatProficiency(req.minProficiency)}</span>
                      <span aria-hidden="true">·</span>
                      <span>Weight: {req.weight}</span>
                    </div>
                  </div>

                  {isOwner && !isEditing && !isConfirmingRemove && (
                    <div className="sb-skill-actions">
                      <button
                        type="button"
                        className="sb-btn sb-btn-sm"
                        onClick={() => startEditing(req)}
                        aria-label={`Edit ${req.skillName} requirement`}
                      >
                        Edit
                      </button>
                      <button
                        type="button"
                        className="sb-btn sb-btn-sm sb-btn-danger-outline"
                        onClick={() => {
                          setEditingSkillId(null);
                          setFeedback(null);
                          setConfirmRemoveId(req.skillId);
                        }}
                        aria-label={`Remove ${req.skillName} requirement`}
                      >
                        Remove
                      </button>
                    </div>
                  )}
                </div>

                {req.description && !isEditing && !isConfirmingRemove && (
                  <p className="sb-item-summary">{req.description}</p>
                )}

                {isOwner && isEditing && (
                  <div className="sb-req-inline-editor">
                    <div className="sb-field">
                      <label className="sb-label" htmlFor={`edit-req-prof-${req.skillId}`}>
                        Min proficiency
                      </label>
                      <select
                        id={`edit-req-prof-${req.skillId}`}
                        className="sb-select"
                        value={editMinProficiency}
                        onChange={(e) => setEditMinProficiency(e.target.value)}
                        disabled={isBusy}
                      >
                        {PROFICIENCY_OPTIONS.map((option) => (
                          <option key={option.value} value={String(option.value)}>
                            {option.label}
                          </option>
                        ))}
                      </select>
                    </div>

                    <div className="sb-field">
                      <label className="sb-label" htmlFor={`edit-req-weight-${req.skillId}`}>
                        Weight (0.5–10)
                      </label>
                      <input
                        id={`edit-req-weight-${req.skillId}`}
                        type="number"
                        min={0.5}
                        max={10}
                        step={0.5}
                        className="sb-input"
                        value={editWeight}
                        onChange={(e) => setEditWeight(e.target.value)}
                        disabled={isBusy}
                      />
                    </div>

                    <div className="sb-checkbox-field">
                      <label
                        className="sb-checkbox-label"
                        htmlFor={`edit-req-mandatory-${req.skillId}`}
                      >
                        <input
                          id={`edit-req-mandatory-${req.skillId}`}
                          type="checkbox"
                          checked={editMandatory}
                          onChange={(e) => setEditMandatory(e.target.checked)}
                          disabled={isBusy}
                        />
                        <span>Mandatory</span>
                      </label>
                    </div>

                    <div className="sb-skill-inline-actions">
                      <button
                        type="button"
                        className="sb-btn sb-btn-sm sb-btn-primary"
                        onClick={() => handleSaveUpdate(req)}
                        disabled={isBusy}
                      >
                        {updatingSkillId === req.skillId ? 'Saving...' : 'Save'}
                      </button>
                      <button
                        type="button"
                        className="sb-btn sb-btn-sm"
                        onClick={() => setEditingSkillId(null)}
                        disabled={isBusy}
                      >
                        Cancel
                      </button>
                    </div>
                  </div>
                )}

                {isOwner && isConfirmingRemove && (
                  <div
                    className="sb-confirm-remove-bar"
                    role="region"
                    aria-label={`Confirm removal of ${req.skillName} requirement`}
                  >
                    <span className="sb-confirm-remove-text">
                      Remove <strong>{req.skillName}</strong> from project requirements?
                    </span>
                    <div className="sb-skill-actions">
                      <button
                        type="button"
                        className="sb-btn sb-btn-sm sb-btn-danger"
                        onClick={() => handleConfirmRemove(req)}
                        disabled={isBusy}
                      >
                        {removingSkillId === req.skillId ? 'Removing...' : 'Confirm Remove'}
                      </button>
                      <button
                        type="button"
                        className="sb-btn sb-btn-sm"
                        onClick={() => setConfirmRemoveId(null)}
                        disabled={isBusy}
                      >
                        Cancel
                      </button>
                    </div>
                  </div>
                )}
              </article>
            );
          })}
        </div>
      )}
    </section>
  );
}
