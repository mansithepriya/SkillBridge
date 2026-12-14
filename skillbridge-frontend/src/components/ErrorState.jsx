export default function ErrorState({
  title = 'Unable to load dashboard',
  message = 'Something went wrong while fetching your workspace data.',
  onRetry = null,
}) {
  return (
    <div className="sb-card sb-error-state" role="alert">
      <h2 className="sb-error-title">{title}</h2>
      <p className="sb-error-message">{message}</p>
      {onRetry && (
        <div>
          <button type="button" className="sb-btn sb-btn-primary" onClick={onRetry}>
            Try Again
          </button>
        </div>
      )}
    </div>
  );
}
