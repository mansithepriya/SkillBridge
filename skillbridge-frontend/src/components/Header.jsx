import { Link, useLocation } from 'react-router-dom';

function resolveRouteHeader(pathname) {
  if (pathname.startsWith('/projects/')) {
    const projectId = pathname.slice('/projects/'.length);
    return {
      section: 'Projects',
      title: projectId ? `Project #${projectId}` : 'Project Details',
    };
  }

  switch (pathname) {
    case '/dashboard':
      return { section: 'Workspace', title: 'Dashboard' };
    case '/profile':
      return { section: 'Account', title: 'My Profile' };
    case '/projects':
      return { section: 'Workspace', title: 'Projects' };
    case '/invitations':
      return { section: 'Collaboration', title: 'Invitations' };
    case '/teams':
      return { section: 'Collaboration', title: 'My Teams' };
    default:
      return { section: 'Workspace', title: 'SkillBridge' };
  }
}

function getInitials(fullName) {
  if (!fullName || typeof fullName !== 'string') {
    return 'SB';
  }
  const parts = fullName.trim().split(/\s+/).filter(Boolean);
  if (parts.length === 0) return 'SB';
  if (parts.length === 1) return parts[0].slice(0, 2).toUpperCase();
  return `${parts[0][0]}${parts[parts.length - 1][0]}`.toUpperCase();
}

export default function Header({ user, mobileNavOpen = false, onOpenMenu }) {
  const { pathname } = useLocation();
  const routeHeader = resolveRouteHeader(pathname);

  return (
    <header className="sb-topbar">
      <div className="sb-topbar-left">
        <button
          type="button"
          className="sb-mobile-menu-btn"
          onClick={onOpenMenu}
          aria-label="Open navigation menu"
          aria-expanded={mobileNavOpen}
          aria-controls="sb-primary-sidebar"
        >
          <svg
            width="20"
            height="20"
            viewBox="0 0 24 24"
            fill="none"
            stroke="currentColor"
            strokeWidth="2"
            strokeLinecap="round"
            aria-hidden="true"
          >
            <path d="M4 7h16M4 12h16M4 17h16" />
          </svg>
        </button>

        <div className="sb-breadcrumb">
          <span className="sb-breadcrumb-section">{routeHeader.section}</span>
          <span className="sb-breadcrumb-sep" aria-hidden="true">/</span>
          <span className="sb-breadcrumb-current">{routeHeader.title}</span>
        </div>
      </div>

      <div className="sb-topbar-actions">
        {user && (
          <Link
            to="/profile"
            className="sb-profile-link"
            aria-label={`Open profile for ${user.fullName}`}
          >
            <span className="sb-avatar" aria-hidden="true">
              {getInitials(user.fullName)}
            </span>
            <span className="sb-user-chip">
              <span className="sb-user-chip-name">{user.fullName}</span>
              <span className="sb-user-chip-meta">
                {user.department} · Year {user.academicYear}
              </span>
            </span>
          </Link>
        )}
      </div>
    </header>
  );
}
