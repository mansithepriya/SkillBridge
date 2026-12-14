export default function EmptyState({ title, description, action = null }) {
  return (
    <div className="sb-empty-state">
      <h3 className="sb-empty-title">{title}</h3>
      <p className="sb-empty-description">{description}</p>
      {action && <div className="sb-empty-action">{action}</div>}
    </div>
  );
}
