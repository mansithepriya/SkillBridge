export default function MetricCard({ label, value, helper, accent = false }) {
  return (
    <article className={`sb-card sb-metric-card ${accent ? 'sb-metric-card-accent' : ''}`}>
      <div className="sb-metric-label">{label}</div>
      <div className="sb-metric-value">{value}</div>
      {helper && <div className="sb-metric-helper">{helper}</div>}
    </article>
  );
}
