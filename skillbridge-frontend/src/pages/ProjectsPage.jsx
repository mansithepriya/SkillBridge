import { useCallback, useEffect, useState } from 'react';
import { Link, useLocation } from 'react-router-dom';
import {
  createProject,
  listProjects,
  PROJECT_STATUS_LABELS,
  PROJECT_STATUSES,
} from '../api/projectsApi';
import EmptyState from '../components/EmptyState';
import ErrorState from '../components/ErrorState';
import LoadingSkeleton from '../components/LoadingSkeleton';
import ProjectCard from '../components/ProjectCard';
import ProjectForm from '../components/ProjectForm';

export default function ProjectsPage() {
  const location = useLocation();
  const deletedNotice = location.state?.deletedNotice || '';

  const [projects, setProjects] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);

  const [searchInput, setSearchInput] = useState('');
  const [appliedSearch, setAppliedSearch] = useState('');
  const [statusFilter, setStatusFilter] = useState('');
  const [mineOnly, setMineOnly] = useState(false);

  const [showCreateForm, setShowCreateForm] = useState(false);
  const [createdProject, setCreatedProject] = useState(null);

  const loadProjects = useCallback(async (filters) => {
    setLoading(true);
    setError(null);
    try {
      const items = await listProjects(filters);
      setProjects(Array.isArray(items) ? items : []);
    } catch (err) {
      setError(err?.message || 'Unable to load projects right now.');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadProjects({
      search: appliedSearch,
      status: statusFilter,
      mine: mineOnly,
    });
  }, [loadProjects, appliedSearch, statusFilter, mineOnly]);

  function handleSearchSubmit(event) {
    event.preventDefault();
    setAppliedSearch(searchInput.trim());
  }

  function handleClearFilters() {
    setSearchInput('');
    setAppliedSearch('');
    setStatusFilter('');
    setMineOnly(false);
  }

  async function handleCreateProject(payload) {
    const created = await createProject(payload);
    setShowCreateForm(false);
    setCreatedProject(created);
    setProjects((prev) => [created, ...prev]);
    return created;
  }

  const hasActiveFilters = Boolean(appliedSearch || statusFilter || mineOnly);

  return (
    <div className="sb-dashboard-stack">
      <div className="sb-page-header">
        <div>
          <h1 className="sb-page-title">Projects</h1>
          <p className="sb-page-description">
            Discover collaboration projects, filter by status or membership, and publish new projects.
          </p>
        </div>

        <button
          type="button"
          className="sb-btn sb-btn-primary"
          onClick={() => {
            setCreatedProject(null);
            setShowCreateForm((prev) => !prev);
          }}
        >
          {showCreateForm ? 'Close Form' : 'Create Project'}
        </button>
      </div>

      {deletedNotice && (
        <div className="sb-alert sb-alert-success" role="status">
          {deletedNotice}
        </div>
      )}

      {createdProject && (
        <div className="sb-alert sb-alert-success sb-banner-with-link" role="status">
          <span>
            Created project <strong>{createdProject.title}</strong>.
          </span>
          <Link className="sb-inline-link" to={`/projects/${createdProject.id}`}>
            Open project details
          </Link>
        </div>
      )}

      {showCreateForm && (
        <section className="sb-card sb-panel" aria-label="Create project form">
          <div className="sb-panel-header">
            <div>
              <h2 className="sb-section-title">Create New Project</h2>
              <p className="sb-section-subtitle">
                New projects open immediately for skill requirements and discovery.
              </p>
            </div>
          </div>
          <ProjectForm
            mode="create"
            onSubmit={handleCreateProject}
            onCancel={() => setShowCreateForm(false)}
          />
        </section>
      )}

      <section className="sb-card sb-filter-bar" aria-label="Project filters">
        <form className="sb-filter-search-group" onSubmit={handleSearchSubmit}>
          <label className="sb-sr-only" htmlFor="projects-search">
            Search projects
          </label>
          <input
            id="projects-search"
            type="search"
            className="sb-input"
            placeholder="Search by title, category, description, or skill..."
            value={searchInput}
            onChange={(e) => setSearchInput(e.target.value)}
          />
          <button type="submit" className="sb-btn">
            Search
          </button>
        </form>

        <div className="sb-filter-controls">
          <div className="sb-filter-select-wrap">
            <label className="sb-sr-only" htmlFor="projects-status-filter">
              Filter by status
            </label>
            <select
              id="projects-status-filter"
              className="sb-select"
              value={statusFilter}
              onChange={(e) => setStatusFilter(e.target.value)}
            >
              <option value="">All statuses</option>
              {PROJECT_STATUSES.map((st) => (
                <option key={st} value={st}>
                  {PROJECT_STATUS_LABELS[st]}
                </option>
              ))}
            </select>
          </div>

          <label className="sb-checkbox-label sb-filter-toggle" htmlFor="projects-mine-filter">
            <input
              id="projects-mine-filter"
              type="checkbox"
              checked={mineOnly}
              onChange={(e) => setMineOnly(e.target.checked)}
            />
            <span>My Projects</span>
          </label>

          {hasActiveFilters && (
            <button type="button" className="sb-btn sb-btn-sm" onClick={handleClearFilters}>
              Clear filters
            </button>
          )}
        </div>
      </section>

      {loading ? (
        <LoadingSkeleton label="Loading projects directory" />
      ) : error ? (
        <ErrorState
          title="Unable to load projects"
          message={error}
          onRetry={() =>
            loadProjects({
              search: appliedSearch,
              status: statusFilter,
              mine: mineOnly,
            })
          }
        />
      ) : projects.length === 0 ? (
        <div className="sb-card">
          <EmptyState
            title={hasActiveFilters ? 'No projects match your filters' : 'No projects yet'}
            description={
              hasActiveFilters
                ? 'Try clearing your search keyword or status filters to see more projects.'
                : 'Create the first collaboration project to start gathering skilled teammates.'
            }
            action={
              hasActiveFilters ? (
                <button type="button" className="sb-btn" onClick={handleClearFilters}>
                  Reset Filters
                </button>
              ) : (
                <button
                  type="button"
                  className="sb-btn sb-btn-primary"
                  onClick={() => setShowCreateForm(true)}
                >
                  Create Project
                </button>
              )
            }
          />
        </div>
      ) : (
        <div className="sb-projects-grid" aria-label="Projects list">
          {projects.map((project) => (
            <ProjectCard key={project.id} project={project} />
          ))}
        </div>
      )}
    </div>
  );
}
