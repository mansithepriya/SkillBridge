import { useCallback, useEffect, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { ApiError } from '../api/apiClient';
import {
  addProjectRequirement,
  deleteProject,
  getProject,
  listProjectRequirements,
  PROJECT_STATUS_LABELS,
  removeProjectRequirement,
  updateProject,
  updateProjectRequirement,
} from '../api/projectsApi';
import { listSkills } from '../api/skillsApi';
import ErrorState from '../components/ErrorState';
import LoadingSkeleton from '../components/LoadingSkeleton';
import ProjectForm from '../components/ProjectForm';
import ProjectMatchingPanel from '../components/ProjectMatchingPanel';
import ProjectRequirementsSection from '../components/ProjectRequirementsSection';
import StatusBadge from '../components/StatusBadge';

function statusTone(status) {
  switch (status) {
    case 'OPEN':
      return 'success';
    case 'CLOSED':
      return 'warning';
    default:
      return 'info';
  }
}

function formatDateLabel(isoDate) {
  if (!isoDate) return null;
  const parsed = new Date(isoDate);
  if (Number.isNaN(parsed.getTime())) {
    return null;
  }
  return parsed.toLocaleDateString();
}

export default function ProjectDetailPage() {
  const { projectId } = useParams();
  const navigate = useNavigate();

  const [project, setProject] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);

  const [editing, setEditing] = useState(false);
  const [confirmDelete, setConfirmDelete] = useState(false);
  const [deleting, setDeleting] = useState(false);
  const [actionFeedback, setActionFeedback] = useState(null);

  const [catalog, setCatalog] = useState([]);
  const [catalogLoading, setCatalogLoading] = useState(false);
  const [catalogError, setCatalogError] = useState(null);
  const [projectVersion, setProjectVersion] = useState(0);

  const parsedId = Number(projectId);
  const isValidId = Number.isInteger(parsedId) && parsedId > 0;

  const loadCatalog = useCallback(async () => {
    setCatalogLoading(true);
    setCatalogError(null);
    try {
      const items = await listSkills();
      setCatalog(Array.isArray(items) ? items : []);
    } catch (err) {
      setCatalogError(err?.message || 'Unable to load skills catalog.');
    } finally {
      setCatalogLoading(false);
    }
  }, []);

  const loadProject = useCallback(async () => {
    if (!isValidId) {
      setLoading(false);
      setError('Invalid project identifier.');
      return;
    }

    setLoading(true);
    setError(null);
    try {
      const data = await getProject(parsedId);
      setProject(data);
      if (data?.ownedByCurrentUser) {
        loadCatalog();
      }
    } catch (err) {
      setError(err?.message || 'Unable to load project details.');
    } finally {
      setLoading(false);
    }
  }, [isValidId, parsedId, loadCatalog]);

  useEffect(() => {
    setEditing(false);
    setConfirmDelete(false);
    setDeleting(false);
    setActionFeedback(null);
    setProjectVersion(0);
    loadProject();
  }, [parsedId, loadProject]);

  async function refreshRequirements() {
    const updatedReqs = await listProjectRequirements(project.id);
    setProject((prev) =>
      prev
        ? {
            ...prev,
            requirements: Array.isArray(updatedReqs) ? updatedReqs : prev.requirements,
          }
        : prev
    );
  }

  async function handleUpdateProject(payload) {
    const updated = await updateProject(project.id, payload);
    setProject(updated);
    setProjectVersion((prev) => prev + 1);
    setEditing(false);
    setActionFeedback({ tone: 'success', message: 'Project details updated successfully.' });
    return updated;
  }

  async function handleDeleteProject() {
    setActionFeedback(null);
    setDeleting(true);
    try {
      await deleteProject(project.id);
      navigate('/projects', {
        replace: true,
        state: { deletedNotice: `Deleted project "${project.title}".` },
      });
    } catch (err) {
      setActionFeedback({
        tone: 'error',
        message: err instanceof ApiError ? err.message : 'Unable to delete project right now.',
      });
      setDeleting(false);
    }
  }

  async function handleAddRequirement(payload) {
    const saved = await addProjectRequirement(project.id, payload);
    try {
      await refreshRequirements();
    } catch {
      setProject((prev) =>
        prev
          ? {
              ...prev,
              requirements: [
                ...(prev.requirements || []).filter((r) => r.skillId !== saved.skillId),
                saved,
              ],
            }
          : prev
      );
    }
    setProjectVersion((prev) => prev + 1);
    return saved;
  }

  async function handleUpdateRequirement(skillId, payload) {
    const saved = await updateProjectRequirement(project.id, skillId, payload);
    try {
      await refreshRequirements();
    } catch {
      setProject((prev) =>
        prev
          ? {
              ...prev,
              requirements: (prev.requirements || []).map((r) =>
                r.skillId === saved.skillId ? saved : r
              ),
            }
          : prev
      );
    }
    setProjectVersion((prev) => prev + 1);
    return saved;
  }

  async function handleRemoveRequirement(skillId) {
    await removeProjectRequirement(project.id, skillId);
    try {
      await refreshRequirements();
    } catch {
      setProject((prev) =>
        prev
          ? {
              ...prev,
              requirements: (prev.requirements || []).filter((r) => r.skillId !== skillId),
            }
          : prev
      );
    }
    setProjectVersion((prev) => prev + 1);
  }

  if (loading) {
    return (
      <div className="sb-dashboard-stack">
        <div className="sb-page-header">
          <div>
            <h1 className="sb-page-title">Project Details</h1>
            <p className="sb-page-description">Loading project specification and requirements...</p>
          </div>
        </div>
        <LoadingSkeleton label="Loading project details" />
      </div>
    );
  }

  if (error || !project) {
    return (
      <div className="sb-dashboard-stack">
        <div className="sb-page-header">
          <div>
            <h1 className="sb-page-title">Project Details</h1>
          </div>
          <Link className="sb-btn" to="/projects">
            Back to Projects
          </Link>
        </div>
        <ErrorState
          title="Unable to load project"
          message={error || 'Requested project could not be found.'}
          onRetry={isValidId ? loadProject : null}
        />
      </div>
    );
  }

  const isOwner = Boolean(project.ownedByCurrentUser);
  const requirements = Array.isArray(project.requirements) ? project.requirements : [];
  const members = Array.isArray(project.members) ? project.members : [];
  const createdLabel = formatDateLabel(project.createdAt);

  return (
    <div className="sb-dashboard-stack">
      <div className="sb-page-header">
        <div>
          <div className="sb-item-title-row">
            <h1 className="sb-page-title">{project.title}</h1>
            <StatusBadge tone={statusTone(project.status)}>
              {PROJECT_STATUS_LABELS[project.status] || project.status}
            </StatusBadge>
            {isOwner && <StatusBadge tone="info">Your Project</StatusBadge>}
          </div>
          <p className="sb-page-description">
            {project.category || 'Software Engineering'} · Led by {project.ownerName}
            {createdLabel ? ` · Created ${createdLabel}` : ''}
          </p>
        </div>

        <div className="sb-header-actions">
          <Link className="sb-btn" to="/projects">
            Back to Projects
          </Link>
          {isOwner && !editing && (
            <>
              <button
                type="button"
                className="sb-btn"
                onClick={() => {
                  setConfirmDelete(false);
                  setActionFeedback(null);
                  setEditing(true);
                }}
              >
                Edit Project
              </button>
              <button
                type="button"
                className="sb-btn sb-btn-danger-outline"
                onClick={() => {
                  setActionFeedback(null);
                  setConfirmDelete(true);
                }}
              >
                Delete Project
              </button>
            </>
          )}
        </div>
      </div>

      {actionFeedback && (
        <div
          className={`sb-alert ${actionFeedback.tone === 'success' ? 'sb-alert-success' : 'sb-alert-error'}`}
          role={actionFeedback.tone === 'error' ? 'alert' : 'status'}
        >
          {actionFeedback.message}
        </div>
      )}

      {isOwner && confirmDelete && (
        <section
          className="sb-card sb-confirm-delete-card"
          role="region"
          aria-label="Confirm project deletion"
        >
          <div>
            <h2 className="sb-subsection-title">Delete "{project.title}"?</h2>
            <p className="sb-section-subtitle">
              This action permanently removes the project and its requirements and cannot be undone.
            </p>
          </div>
          <div className="sb-skill-actions">
            <button
              type="button"
              className="sb-btn sb-btn-danger"
              onClick={handleDeleteProject}
              disabled={deleting}
            >
              {deleting ? 'Deleting...' : 'Confirm Delete'}
            </button>
            <button
              type="button"
              className="sb-btn"
              onClick={() => setConfirmDelete(false)}
              disabled={deleting}
            >
              Cancel
            </button>
          </div>
        </section>
      )}

      {isOwner && editing ? (
        <section className="sb-card sb-panel" aria-label="Edit project form">
          <div className="sb-panel-header">
            <div>
              <h2 className="sb-section-title">Edit Project Details</h2>
              <p className="sb-section-subtitle">
                Update project metadata, team capacity, timeline, or status.
              </p>
            </div>
          </div>
          <ProjectForm
            mode="edit"
            initialProject={project}
            onSubmit={handleUpdateProject}
            onCancel={() => setEditing(false)}
          />
        </section>
      ) : (
        <section className="sb-card sb-panel" aria-label="Project overview">
          <div className="sb-panel-header">
            <h2 className="sb-section-title">Project Overview</h2>
          </div>

          <p className="sb-project-full-description">{project.description}</p>

          <dl className="sb-profile-dl">
            <div className="sb-profile-dl-item">
              <dt>Category</dt>
              <dd>{project.category || 'Software Engineering'}</dd>
            </div>
            <div className="sb-profile-dl-item">
              <dt>Owner</dt>
              <dd>{project.ownerName}</dd>
            </div>
            <div className="sb-profile-dl-item">
              <dt>Team capacity</dt>
              <dd>
                {members.length} / {project.maxTeamSize} members ({project.openSlots} slots open)
              </dd>
            </div>
            <div className="sb-profile-dl-item">
              <dt>Deadline</dt>
              <dd>{project.deadlineWeeks} weeks</dd>
            </div>
          </dl>

          {members.length > 0 && (
            <div className="sb-readonly-members">
              <h3 className="sb-subsection-title">Current Members</h3>
              <div className="sb-skill-chip-row">
                {members.map((member) => (
                  <span key={member.studentId} className="sb-skill-chip">
                    {member.fullName}
                    {member.projectRole ? ` · ${member.projectRole}` : ''}
                  </span>
                ))}
              </div>
            </div>
          )}
        </section>
      )}

      <ProjectRequirementsSection
        requirements={requirements}
        isOwner={isOwner}
        catalog={catalog}
        catalogLoading={catalogLoading}
        catalogError={catalogError}
        onRetryCatalog={loadCatalog}
        onAddRequirement={handleAddRequirement}
        onUpdateRequirement={handleUpdateRequirement}
        onRemoveRequirement={handleRemoveRequirement}
      />

      {isOwner && <ProjectMatchingPanel project={project} projectVersion={projectVersion} />}
    </div>
  );
}
