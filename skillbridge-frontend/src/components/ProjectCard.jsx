import { Link } from 'react-router-dom';
import { PROJECT_STATUS_LABELS } from '../api/projectsApi';
import StatusBadge from './StatusBadge';

function statusTone(status) {
  switch (status) {
    case 'OPEN':
      return 'success';
    case 'IN_PROGRESS':
      return 'info';
    case 'COMPLETED':
      return 'info';
    case 'CLOSED':
      return 'warning';
    default:
      return 'info';
  }
}

export default function ProjectCard({ project }) {
  const requirements = Array.isArray(project.requirements) ? project.requirements : [];
  const members = Array.isArray(project.members) ? project.members : [];
  const memberCount = members.length;

  return (
    <article className="sb-card sb-project-card">
      <div className="sb-item-header">
        <div className="sb-item-title-group">
          <div className="sb-item-title-row">
            <h2 className="sb-item-title">
              <Link className="sb-project-title-link" to={`/projects/${project.id}`}>
                {project.title}
              </Link>
            </h2>
            {project.ownedByCurrentUser && <StatusBadge tone="info">Owner</StatusBadge>}
          </div>
          <div className="sb-item-meta">
            <span>{project.category || 'Software Engineering'}</span>
            <span aria-hidden="true">·</span>
            <span>Led by {project.ownerName}</span>
          </div>
        </div>

        <StatusBadge tone={statusTone(project.status)}>
          {PROJECT_STATUS_LABELS[project.status] || project.status}
        </StatusBadge>
      </div>

      {project.description && (
        <p className="sb-project-card-desc">{project.description}</p>
      )}

      {requirements.length > 0 && (
        <div className="sb-skill-chip-row" aria-label="Required skills">
          {requirements.slice(0, 4).map((req) => (
            <span
              key={req.skillId}
              className={`sb-skill-chip ${req.mandatory ? 'sb-skill-chip-met' : ''}`}
            >
              {req.skillName} · L{req.minProficiency}
              {req.mandatory ? ' (Req)' : ''}
            </span>
          ))}
          {requirements.length > 4 && (
            <span className="sb-skill-chip">+{requirements.length - 4} more</span>
          )}
        </div>
      )}

      <div className="sb-item-footer">
        <span className="sb-item-footnote">
          Team: {memberCount}/{project.maxTeamSize} ({project.openSlots} open) · {project.deadlineWeeks}{' '}
          wks
        </span>
        <Link className="sb-inline-link" to={`/projects/${project.id}`}>
          View details
        </Link>
      </div>
    </article>
  );
}
