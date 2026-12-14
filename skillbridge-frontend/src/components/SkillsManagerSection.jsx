import { useEffect, useMemo, useState } from 'react';
import { ApiError } from '../api/apiClient';
import EmptyState from './EmptyState';
import StatusBadge from './StatusBadge';

export const PROFICIENCY_OPTIONS = [
  { value: 1, label: '1 - Beginner' },
  { value: 2, label: '2 - Elementary' },
  { value: 3, label: '3 - Intermediate' },
  { value: 4, label: '4 - Advanced' },
  { value: 5, label: '5 - Expert' },
];

export default function SkillsManagerSection({
  skills,
  catalog,
  catalogLoading,
  catalogError,
  onRetryCatalog,
  onUpsertSkill,
  onRemoveSkill,
}) {
  const [selectedCatalogId, setSelectedCatalogId] = useState('');
  const [addLevel, setAddLevel] = useState('3');
  const [addYears, setAddYears] = useState('1');
  const [adding, setAdding] = useState(false);

  const [editingSkillId, setEditingSkillId] = useState(null);
  const [editLevel, setEditLevel] = useState('3');
  const [editYears, setEditYears] = useState('1');
  const [updatingSkillId, setUpdatingSkillId] = useState(null);

  const [confirmRemoveId, setConfirmRemoveId] = useState(null);
  const [removingSkillId, setRemovingSkillId] = useState(null);

  const [feedback, setFeedback] = useState(null); // { tone: 'success'|'error', message: string }

  const ownedSkillIds = useMemo(() => new Set(skills.map((s) => s.skillId)), [skills]);
  const ownedSkillNames = useMemo(
    () => new Set(skills.map((s) => (s.skillName || '').trim().toLowerCase())),
    [skills]
  );

  const availableCatalogSkills = useMemo(
    () =>
      catalog.filter(
        (item) =>
          !ownedSkillIds.has(item.id) &&
          !ownedSkillNames.has((item.name || '').trim().toLowerCase())
      ),
    [catalog, ownedSkillIds, ownedSkillNames]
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

    if (ownedSkillNames.has(chosen.name.trim().toLowerCase())) {
      setFeedback({
        tone: 'error',
        message: `${chosen.name} is already in your portfolio. Edit its proficiency below instead.`,
      });
      return;
    }

    const levelNum = Number(addLevel);
    const yearsTrimmed = String(addYears).trim();
    const yearsNum = Number(yearsTrimmed);
    if (!Number.isInteger(levelNum) || levelNum < 1 || levelNum > 5) {
      setFeedback({ tone: 'error', message: 'Proficiency level must be between 1 and 5.' });
      return;
    }
    if (yearsTrimmed === '' || Number.isNaN(yearsNum) || yearsNum < 0 || yearsNum > 50) {
      setFeedback({ tone: 'error', message: 'Years of experience must be between 0 and 50.' });
      return;
    }

    setAdding(true);
    try {
      await onUpsertSkill({
        skillName: chosen.name,
        category: chosen.category || '',
        proficiencyLevel: levelNum,
        yearsExperience: yearsNum,
      });
      setAddLevel('3');
      setAddYears('1');
      setFeedback({ tone: 'success', message: `${chosen.name} added to your skills.` });
    } catch (error) {
      setFeedback({
        tone: 'error',
        message:
          error instanceof ApiError
            ? error.message
            : 'Unable to add skill right now. Please try again.',
      });
    } finally {
      setAdding(false);
    }
  }

  function startEditingSkill(skill) {
    setConfirmRemoveId(null);
    setFeedback(null);
    setEditingSkillId(skill.skillId);
    setEditLevel(String(skill.proficiencyLevel));
    setEditYears(String(skill.yearsExperience ?? 0));
  }

  async function handleSaveSkillUpdate(skill) {
    setFeedback(null);
    const levelNum = Number(editLevel);
    const yearsTrimmed = String(editYears).trim();
    const yearsNum = Number(yearsTrimmed);

    if (!Number.isInteger(levelNum) || levelNum < 1 || levelNum > 5) {
      setFeedback({ tone: 'error', message: 'Proficiency level must be between 1 and 5.' });
      return;
    }
    if (yearsTrimmed === '' || Number.isNaN(yearsNum) || yearsNum < 0 || yearsNum > 50) {
      setFeedback({ tone: 'error', message: 'Years of experience must be between 0 and 50.' });
      return;
    }

    setUpdatingSkillId(skill.skillId);
    try {
      await onUpsertSkill({
        skillName: skill.skillName,
        category: skill.category || '',
        proficiencyLevel: levelNum,
        yearsExperience: yearsNum,
      });
      setEditingSkillId(null);
      setFeedback({ tone: 'success', message: `Updated ${skill.skillName} proficiency.` });
    } catch (error) {
      setFeedback({
        tone: 'error',
        message:
          error instanceof ApiError
            ? error.message
            : 'Unable to update skill proficiency right now.',
      });
    } finally {
      setUpdatingSkillId(null);
    }
  }

  async function handleConfirmRemove(skill) {
    setFeedback(null);
    setRemovingSkillId(skill.skillId);
    try {
      await onRemoveSkill(skill.skillId);
      setConfirmRemoveId(null);
      if (editingSkillId === skill.skillId) {
        setEditingSkillId(null);
      }
      setFeedback({ tone: 'success', message: `${skill.skillName} removed from your skills.` });
    } catch (error) {
      setFeedback({
        tone: 'error',
        message:
          error instanceof ApiError
            ? error.message
            : 'Unable to remove skill right now.',
      });
    } finally {
      setRemovingSkillId(null);
    }
  }

  return (
    <section className="sb-card sb-panel" aria-label="Skills management">
      <div className="sb-panel-header">
        <div>
          <h2 className="sb-section-title">Skills & Proficiency</h2>
          <p className="sb-section-subtitle">
            Skills feed directly into project match scores and team recommendations.
          </p>
        </div>
        <StatusBadge tone="info">{skills.length} total</StatusBadge>
      </div>

      {feedback && (
        <div
          className={`sb-alert ${feedback.tone === 'success' ? 'sb-alert-success' : 'sb-alert-error'}`}
          role={feedback.tone === 'error' ? 'alert' : 'status'}
        >
          {feedback.message}
        </div>
      )}

      <div className="sb-add-skill-box">
        <h3 className="sb-subsection-title">Add a skill from catalog</h3>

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
            All catalog skills are already in your portfolio. You can update proficiencies or remove skills below.
          </p>
        ) : (
          <form className="sb-add-skill-form" onSubmit={handleAddSubmit} noValidate>
            <div className="sb-field">
              <label className="sb-label" htmlFor="add-skill-select">
                Skill
              </label>
              <select
                id="add-skill-select"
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
              <label className="sb-label" htmlFor="add-skill-level">
                Proficiency
              </label>
              <select
                id="add-skill-level"
                className="sb-select"
                value={addLevel}
                onChange={(e) => setAddLevel(e.target.value)}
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
              <label className="sb-label" htmlFor="add-skill-years">
                Experience (yrs)
              </label>
              <input
                id="add-skill-years"
                type="number"
                min={0}
                max={50}
                step={0.5}
                className="sb-input"
                value={addYears}
                onChange={(e) => setAddYears(e.target.value)}
                disabled={adding}
              />
            </div>

            <div className="sb-add-skill-submit">
              <button type="submit" className="sb-btn sb-btn-primary" disabled={adding}>
                {adding ? 'Adding...' : 'Add Skill'}
              </button>
            </div>
          </form>
        )}
      </div>

      {skills.length === 0 ? (
        <EmptyState
          title="No skills added yet"
          description="Select a skill from the catalog above to highlight your strengths to project leads."
        />
      ) : (
        <div className="sb-item-list">
          {skills.map((skill) => {
            const isEditing = editingSkillId === skill.skillId;
            const isConfirmingRemove = confirmRemoveId === skill.skillId;
            const isBusy =
              updatingSkillId === skill.skillId || removingSkillId === skill.skillId;

            return (
              <article key={skill.skillId} className="sb-item-card">
                <div className="sb-item-header">
                  <div className="sb-item-title-group">
                    <div className="sb-item-title-row">
                      <h3 className="sb-item-title">{skill.skillName}</h3>
                      {skill.category && <StatusBadge tone="info">{skill.category}</StatusBadge>}
                    </div>
                    <div className="sb-item-meta">
                      <span>{skill.proficiencyLabel}</span>
                      <span aria-hidden="true">·</span>
                      <span>{skill.yearsExperience} yrs experience</span>
                    </div>
                  </div>

                  {!isEditing && !isConfirmingRemove && (
                    <div className="sb-skill-actions">
                      <button
                        type="button"
                        className="sb-btn sb-btn-sm"
                        onClick={() => startEditingSkill(skill)}
                        aria-label={`Edit ${skill.skillName}`}
                      >
                        Edit
                      </button>
                      <button
                        type="button"
                        className="sb-btn sb-btn-sm sb-btn-danger-outline"
                        onClick={() => {
                          setEditingSkillId(null);
                          setFeedback(null);
                          setConfirmRemoveId(skill.skillId);
                        }}
                        aria-label={`Remove ${skill.skillName}`}
                      >
                        Remove
                      </button>
                    </div>
                  )}
                </div>

                {skill.description && !isEditing && !isConfirmingRemove && (
                  <p className="sb-item-summary">{skill.description}</p>
                )}

                {isEditing && (
                  <div className="sb-skill-inline-editor">
                    <div className="sb-field">
                      <label className="sb-label" htmlFor={`edit-level-${skill.skillId}`}>
                        Proficiency level
                      </label>
                      <select
                        id={`edit-level-${skill.skillId}`}
                        className="sb-select"
                        value={editLevel}
                        onChange={(e) => setEditLevel(e.target.value)}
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
                      <label className="sb-label" htmlFor={`edit-years-${skill.skillId}`}>
                        Experience (yrs)
                      </label>
                      <input
                        id={`edit-years-${skill.skillId}`}
                        type="number"
                        min={0}
                        max={50}
                        step={0.5}
                        className="sb-input"
                        value={editYears}
                        onChange={(e) => setEditYears(e.target.value)}
                        disabled={isBusy}
                      />
                    </div>

                    <div className="sb-skill-inline-actions">
                      <button
                        type="button"
                        className="sb-btn sb-btn-sm sb-btn-primary"
                        onClick={() => handleSaveSkillUpdate(skill)}
                        disabled={isBusy}
                      >
                        {updatingSkillId === skill.skillId ? 'Saving...' : 'Save'}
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

                {isConfirmingRemove && (
                  <div className="sb-confirm-remove-bar" role="region" aria-label={`Confirm removal of ${skill.skillName}`}>
                    <span className="sb-confirm-remove-text">
                      Remove <strong>{skill.skillName}</strong> from your skills?
                    </span>
                    <div className="sb-skill-actions">
                      <button
                        type="button"
                        className="sb-btn sb-btn-sm sb-btn-danger"
                        onClick={() => handleConfirmRemove(skill)}
                        disabled={isBusy}
                      >
                        {removingSkillId === skill.skillId ? 'Removing...' : 'Confirm Remove'}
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
