const DEFAULT_DEV_API_BASE_URL = 'http://localhost:8080';
const STATE_CHANGING_METHODS = new Set(['POST', 'PUT', 'PATCH', 'DELETE']);
const unauthorizedListeners = new Set();

export function onUnauthorizedResponse(listener) {
  unauthorizedListeners.add(listener);
  return () => unauthorizedListeners.delete(listener);
}

function notifyUnauthorized(path) {
  for (const listener of unauthorizedListeners) {
    listener(path);
  }
}

export function resolveApiBaseUrl() {
  const configured = import.meta.env.VITE_API_BASE_URL;
  if (configured !== undefined && configured !== null) {
    const trimmed = String(configured).trim();
    return trimmed.endsWith('/') ? trimmed.slice(0, -1) : trimmed;
  }
  return import.meta.env.PROD ? '' : DEFAULT_DEV_API_BASE_URL;
}

export class ApiError extends Error {
  constructor({ status, error, message, fieldErrors = {} }) {
    super(message || error || `Request failed with status ${status}`);
    this.name = 'ApiError';
    this.status = status;
    this.error = error;
    this.fieldErrors = fieldErrors;
  }
}

export function getCookieValue(name) {
  if (typeof document === 'undefined' || !document.cookie) {
    return null;
  }
  const cookies = document.cookie.split(';');
  for (const rawCookie of cookies) {
    const trimmed = rawCookie.trim();
    const separatorIndex = trimmed.indexOf('=');
    if (separatorIndex === -1) {
      continue;
    }
    const cookieName = trimmed.slice(0, separatorIndex);
    if (cookieName === name) {
      return decodeURIComponent(trimmed.slice(separatorIndex + 1));
    }
  }
  return null;
}

async function ensureCsrfToken(baseUrl) {
  const existing = getCookieValue('XSRF-TOKEN');
  if (existing) {
    return existing;
  }
  // GET /api/health is permitAll and triggers Spring Security's CookieCsrfTokenRepository.
  await fetch(`${baseUrl}/api/health`, {
    method: 'GET',
    credentials: 'include',
    headers: { Accept: 'application/json' },
  });
  return getCookieValue('XSRF-TOKEN');
}

async function parseResponseBody(response) {
  const contentType = response.headers.get('content-type') || '';
  if (response.status === 204) {
    return null;
  }
  if (contentType.includes('application/json')) {
    return response.json();
  }
  const text = await response.text();
  if (!text) {
    return null;
  }
  try {
    return JSON.parse(text);
  } catch {
    return { message: text };
  }
}

/**
 * Reusable HTTP client configured for Spring Security session cookies and XSRF-TOKEN CSRF headers.
 * Never persists passwords, session IDs, or tokens in localStorage or sessionStorage.
 */
export async function apiRequest(path, options = {}) {
  const baseUrl = resolveApiBaseUrl();
  const normalizedPath = path.startsWith('/') ? path : `/${path}`;
  const method = (options.method || 'GET').toUpperCase();

  const headers = {
    Accept: 'application/json',
    ...options.headers,
  };

  let body = options.body;
  if (body !== undefined && body !== null && !(body instanceof FormData) && typeof body !== 'string') {
    headers['Content-Type'] = headers['Content-Type'] || 'application/json';
    body = JSON.stringify(body);
  }

  if (STATE_CHANGING_METHODS.has(method)) {
    const csrfToken = await ensureCsrfToken(baseUrl);
    if (csrfToken) {
      headers['X-XSRF-TOKEN'] = csrfToken;
    }
  }

  const response = await fetch(`${baseUrl}${normalizedPath}`, {
    ...options,
    method,
    headers,
    body,
    credentials: 'include',
  });

  const payload = await parseResponseBody(response);

  if (!response.ok) {
    if (response.status === 401 && !options.skipUnauthorizedEvent) {
      notifyUnauthorized(normalizedPath);
    }
    throw new ApiError({
      status: payload?.status ?? response.status,
      error: payload?.error ?? response.statusText,
      message: payload?.message ?? `Request failed with status ${response.status}.`,
      fieldErrors: payload?.fieldErrors ?? {},
    });
  }

  return payload;
}

export const apiClient = {
  get: (path, options) => apiRequest(path, { ...options, method: 'GET' }),
  post: (path, body, options) => apiRequest(path, { ...options, method: 'POST', body }),
  put: (path, body, options) => apiRequest(path, { ...options, method: 'PUT', body }),
  delete: (path, options) => apiRequest(path, { ...options, method: 'DELETE' }),
};
