import { NavLink } from 'react-router-dom';

function NavIcon({ name }) {
  const commonProps = {
    width: 18,
    height: 18,
    viewBox: '0 0 24 24',
    fill: 'none',
    stroke: 'currentColor',
    strokeWidth: 1.75,
    strokeLinecap: 'round',
    strokeLinejoin: 'round',
    'aria-hidden': 'true',
    className: 'sb-nav-icon',
  };

  switch (name) {
    case 'dashboard':
      return (
        <svg {...commonProps}>
          <rect x="3" y="3" width="7" height="9" rx="1.5" />
          <rect x="14" y="3" width="7" height="5" rx="1.5" />
          <rect x="14" y="12" width="7" height="9" rx="1.5" />
          <rect x="3" y="16" width="7" height="5" rx="1.5" />
        </svg>
      );
    case 'profile':
      return (
        <svg {...commonProps}>
          <circle cx="12" cy="8" r="4" />
          <path d="M4 20c0-3.5 3.6-6 8-6s8 2.5 8 6" />
        </svg>
      );
    case 'projects':
      return (
        <svg {...commonProps}>
          <path d="M3 7a2 2 0 0 1 2-2h5l2 2h7a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V7z" />
        </svg>
      );
    case 'invitations':
      return (
        <svg {...commonProps}>
          <rect x="3" y="5" width="18" height="14" rx="2" />
          <path d="m3 7 9 6 9-6" />
        </svg>
      );
    case 'teams':
      return (
        <svg {...commonProps}>
          <path d="M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2" />
          <circle cx="9" cy="7" r="4" />
          <path d="M22 21v-2a4 4 0 0 0-3-3.87" />
          <path d="M16 3.13a4 4 0 0 1 0 7.75" />
        </svg>
      );
    default:
      return null;
  }
}

const NAV_ITEMS = [
  { to: '/dashboard', label: 'Dashboard', icon: 'dashboard' },
  { to: '/profile', label: 'My Profile', icon: 'profile' },
  { to: '/projects', label: 'Projects', icon: 'projects' },
  { to: '/invitations', label: 'Invitations', icon: 'invitations' },
  { to: '/teams', label: 'My Teams', icon: 'teams' },
];

export default function Sidebar({ isOpen, onClose, onLogout, signingOut }) {
  return (
    <>
      {isOpen && (
        <div
          className="sb-sidebar-backdrop"
          onClick={onClose}
          aria-hidden="true"
        />
      )}

      <aside
        id="sb-primary-sidebar"
        className={`sb-sidebar ${isOpen ? 'sb-sidebar-open' : ''}`}
        aria-label="Primary navigation"
      >
        <div className="sb-sidebar-top">
          <div className="sb-brand-row">
            <div className="sb-brand">
              <div className="sb-brand-title">SkillBridge</div>
              <div className="sb-brand-subtitle">Collaboration Workspace</div>
            </div>
            <button
              type="button"
              className="sb-sidebar-close-btn"
              onClick={onClose}
              aria-label="Close navigation menu"
            >
              ×
            </button>
          </div>

          <nav className="sb-nav">
            <span className="sb-nav-section-label">Workspace</span>
            {NAV_ITEMS.map((item) => (
              <NavLink
                key={item.to}
                to={item.to}
                onClick={onClose}
                className={({ isActive }) =>
                  isActive ? 'sb-nav-link sb-nav-link-active' : 'sb-nav-link'
                }
              >
                <NavIcon name={item.icon} />
                <span>{item.label}</span>
              </NavLink>
            ))}
          </nav>
        </div>

        <div className="sb-sidebar-footer">
          <button
            type="button"
            className="sb-btn sb-sidebar-logout-btn"
            onClick={onLogout}
            disabled={signingOut}
          >
            {signingOut ? 'Signing out...' : 'Sign Out'}
          </button>
        </div>
      </aside>
    </>
  );
}
