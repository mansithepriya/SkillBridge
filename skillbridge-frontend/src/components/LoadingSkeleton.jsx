export default function LoadingSkeleton({ label = 'Loading workspace...' }) {
  return (
    <div className="sb-dashboard-stack" role="status" aria-busy="true" aria-label={label}>
      <div className="sb-metrics-grid">
        {[0, 1, 2, 3].map((item) => (
          <div key={item} className="sb-card sb-skeleton-card">
            <div className="sb-skeleton sb-skeleton-sm" />
            <div className="sb-skeleton sb-skeleton-lg" />
            <div className="sb-skeleton sb-skeleton-md" />
          </div>
        ))}
      </div>

      <div className="sb-dashboard-columns">
        {[0, 1].map((col) => (
          <div key={col} className="sb-card sb-skeleton-section">
            <div className="sb-skeleton sb-skeleton-title" />
            <div className="sb-skeleton sb-skeleton-row" />
            <div className="sb-skeleton sb-skeleton-row" />
            <div className="sb-skeleton sb-skeleton-row" />
          </div>
        ))}
      </div>
    </div>
  );
}
