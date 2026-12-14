export default function StatusBadge({ tone = 'info', children }) {
  const toneClass =
    tone === 'success'
      ? 'sb-badge-success'
      : tone === 'warning'
        ? 'sb-badge-warning'
        : 'sb-badge-info';

  return <span className={`sb-badge ${toneClass}`}>{children}</span>;
}
