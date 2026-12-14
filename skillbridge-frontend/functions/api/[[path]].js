/**
 * Cloudflare Pages Function reverse proxy for /api/* -> ${env.BACKEND_ORIGIN}/api/*.
 *
 * Security & runtime guarantees:
 * - Requires HTTPS BACKEND_ORIGIN and PROXY_SHARED_SECRET (never exposed to browser JS).
 * - Strips client-spoofed forwarding, proxy-secret, and client-IP headers before attaching
 *   edge-verified CF-Connecting-IP and X-SkillBridge-Proxy-Secret.
 * - Uses fetch(..., { duplex: 'half' }) when streaming request bodies per Fetch/workerd spec.
 * - Preserves multiple Set-Cookie headers independently via getSetCookie() and strips
 *   any backend Domain attribute so cookies remain host-only on the Pages origin.
 * - Handles null-body HTTP statuses (204, 304, 1xx) safely per Fetch/workerd spec.
 */

const STRIPPED_REQUEST_HEADERS = new Set([
  'host',
  'connection',
  'content-length',
  'transfer-encoding',
  'keep-alive',
  'proxy-authenticate',
  'proxy-authorization',
  'te',
  'trailer',
  'upgrade',
  // Strip spoofable proxy/client headers before reconstructing from Cloudflare edge metadata
  'x-forwarded-for',
  'x-forwarded-host',
  'x-forwarded-proto',
  'x-forwarded-port',
  'forwarded',
  'x-real-ip',
  'true-client-ip',
  'x-skillbridge-proxy-secret',
  'x-skillbridge-client-ip',
]);

const HOP_BY_HOP_RESPONSE_HEADERS = new Set([
  'connection',
  'transfer-encoding',
  'keep-alive',
  'proxy-authenticate',
  'proxy-authorization',
  'te',
  'trailer',
  'upgrade',
]);

const NULL_BODY_STATUSES = new Set([204, 205, 304]);

function jsonProxyError(status, error, message) {
  return new Response(JSON.stringify({ status, error, message }), {
    status,
    headers: { 'Content-Type': 'application/json; charset=utf-8' },
  });
}

function normalizeBackendOrigin(rawOrigin) {
  if (typeof rawOrigin !== 'string' || !rawOrigin.trim()) {
    return null;
  }
  const trimmed = rawOrigin.trim().replace(/\/+$/, '');
  let parsed;
  try {
    parsed = new URL(trimmed);
  } catch {
    return null;
  }
  if (parsed.protocol !== 'https:') {
    return null;
  }
  return `${parsed.protocol}//${parsed.host}`;
}

function hasNullBodyStatus(status) {
  return NULL_BODY_STATUSES.has(status) || (status >= 100 && status < 200);
}

/**
 * Removes any backend-specific Domain attribute so cookies remain host-only
 * for the browser's public Cloudflare Pages origin, keeping Path and security flags intact.
 */
export function sanitizeUpstreamSetCookie(setCookieHeader) {
  return setCookieHeader.replace(/;\s*Domain=[^;]*/gi, '');
}

export async function onRequest(context) {
  const { request, env } = context;

  const backendOrigin = normalizeBackendOrigin(env?.BACKEND_ORIGIN);
  const proxySecret = typeof env?.PROXY_SHARED_SECRET === 'string' ? env.PROXY_SHARED_SECRET.trim() : '';
  if (!backendOrigin || !proxySecret) {
    return jsonProxyError(
      502,
      'Bad Gateway',
      'Upstream API proxy configuration is incomplete.'
    );
  }

  const incomingUrl = new URL(request.url);
  const upstreamUrl = new URL(`${incomingUrl.pathname}${incomingUrl.search}`, backendOrigin);

  const forwardedHeaders = new Headers();
  for (const [key, value] of request.headers.entries()) {
    if (!STRIPPED_REQUEST_HEADERS.has(key.toLowerCase())) {
      forwardedHeaders.append(key, value);
    }
  }

  const clientIp = request.headers.get('CF-Connecting-IP');
  if (clientIp && clientIp.trim()) {
    forwardedHeaders.set('X-SkillBridge-Client-Ip', clientIp.trim());
  }
  forwardedHeaders.set('X-SkillBridge-Proxy-Secret', proxySecret);
  forwardedHeaders.set('X-Forwarded-Host', incomingUrl.host);
  forwardedHeaders.set('X-Forwarded-Proto', incomingUrl.protocol.replace(':', '') || 'https');

  const method = request.method.toUpperCase();
  const hasBody = method !== 'GET' && method !== 'HEAD' && request.body !== null && request.body !== undefined;

  const fetchInit = {
    method,
    headers: forwardedHeaders,
    redirect: 'manual',
  };
  if (hasBody) {
    fetchInit.body = request.body;
    fetchInit.duplex = 'half';
  }

  let upstreamResponse;
  try {
    upstreamResponse = await fetch(upstreamUrl.toString(), fetchInit);
  } catch {
    return jsonProxyError(502, 'Bad Gateway', 'Unable to reach SkillBridge API backend.');
  }

  const responseHeaders = new Headers();
  for (const [key, value] of upstreamResponse.headers.entries()) {
    const lower = key.toLowerCase();
    if (!HOP_BY_HOP_RESPONSE_HEADERS.has(lower) && lower !== 'set-cookie') {
      responseHeaders.append(key, value);
    }
  }

  // Preserve multiple Set-Cookie headers individually (SKILLBRIDGE_SESSION + XSRF-TOKEN)
  if (typeof upstreamResponse.headers.getSetCookie === 'function') {
    for (const cookie of upstreamResponse.headers.getSetCookie()) {
      responseHeaders.append('Set-Cookie', sanitizeUpstreamSetCookie(cookie));
    }
  } else {
    const fallbackCookie = upstreamResponse.headers.get('Set-Cookie');
    if (fallbackCookie) {
      responseHeaders.append('Set-Cookie', sanitizeUpstreamSetCookie(fallbackCookie));
    }
  }

  const responseBody = hasNullBodyStatus(upstreamResponse.status) ? null : upstreamResponse.body;
  return new Response(responseBody, {
    status: upstreamResponse.status,
    statusText: upstreamResponse.statusText,
    headers: responseHeaders,
  });
}
