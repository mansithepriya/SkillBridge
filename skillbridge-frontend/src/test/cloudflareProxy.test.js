import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { onRequest, sanitizeUpstreamSetCookie } from '../../functions/api/[[path]]';
import { resolveApiBaseUrl } from '../api/apiClient';

describe('Cloudflare Pages /api reverse proxy function', () => {
  let fetchMock;
  const proxyEnv = {
    BACKEND_ORIGIN: 'https://skillbridge-api.up.railway.app/',
    PROXY_SHARED_SECRET: 'test-cloudflare-proxy-secret-32-chars-min',
  };

  beforeEach(() => {
    fetchMock = vi.fn();
    vi.stubGlobal('fetch', fetchMock);
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    vi.unstubAllEnvs();
  });

  it('strips spoofable headers, injects proxy secret & client IP, sends duplex half, and preserves Set-Cookie independently', async () => {
    const upstreamHeaders = new Headers({
      'Content-Type': 'application/json',
      'X-RateLimit-Remaining': '14',
    });
    upstreamHeaders.getSetCookie = () => [
      'SKILLBRIDGE_SESSION=sess-abc; Path=/; Domain=api.up.railway.app; Secure; HttpOnly; SameSite=Lax',
      'XSRF-TOKEN=csrf-xyz; Path=/; Secure; SameSite=Lax',
    ];

    fetchMock.mockResolvedValue({
      status: 200,
      statusText: 'OK',
      headers: upstreamHeaders,
      body: JSON.stringify({ id: 1, email: 'aarav@skillbridge.edu' }),
    });

    const request = new Request('https://skillbridge.pages.dev/api/auth/login?remember=false', {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Cookie: 'XSRF-TOKEN=csrf-xyz',
        'X-XSRF-TOKEN': 'csrf-xyz',
        Origin: 'https://skillbridge.pages.dev',
        'CF-Connecting-IP': '203.0.113.45',
        // Spoof attempts from client must be stripped cleanly before forwarding
        'X-Forwarded-For': '127.0.0.1',
        'X-SkillBridge-Proxy-Secret': 'spoofed-secret',
        'X-SkillBridge-Client-Ip': '1.2.3.4',
        'X-Real-IP': '5.6.7.8',
      },
      body: JSON.stringify({ email: 'aarav@skillbridge.edu', password: 'secret' }),
    });

    const response = await onRequest({
      request,
      env: proxyEnv,
    });

    expect(response.status).toBe(200);
    expect(fetchMock).toHaveBeenCalledTimes(1);

    const [targetUrl, fetchInit] = fetchMock.mock.calls[0];
    expect(targetUrl).toBe('https://skillbridge-api.up.railway.app/api/auth/login?remember=false');
    expect(fetchInit.method).toBe('POST');
    expect(fetchInit.redirect).toBe('manual');
    expect(fetchInit.duplex).toBe('half');
    expect(fetchInit.headers.get('Cookie')).toBe('XSRF-TOKEN=csrf-xyz');
    expect(fetchInit.headers.get('X-XSRF-TOKEN')).toBe('csrf-xyz');
    expect(fetchInit.headers.get('X-Forwarded-Host')).toBe('skillbridge.pages.dev');
    expect(fetchInit.headers.get('X-Forwarded-Proto')).toBe('https');
    expect(fetchInit.headers.get('X-Forwarded-For')).toBeNull();
    expect(fetchInit.headers.get('X-Real-IP')).toBeNull();
    expect(fetchInit.headers.get('X-SkillBridge-Client-Ip')).toBe('203.0.113.45');
    expect(fetchInit.headers.get('X-SkillBridge-Proxy-Secret')).toBe(proxyEnv.PROXY_SHARED_SECRET);

    const setCookies = response.headers.getSetCookie();
    expect(setCookies).toHaveLength(2);
    expect(setCookies[0]).toBe('SKILLBRIDGE_SESSION=sess-abc; Path=/; Secure; HttpOnly; SameSite=Lax');
    expect(setCookies[1]).toBe('XSRF-TOKEN=csrf-xyz; Path=/; Secure; SameSite=Lax');
    expect(sanitizeUpstreamSetCookie('SKILLBRIDGE_SESSION=s; Path=/; Domain=x.railway.app; Secure; HttpOnly'))
      .toBe('SKILLBRIDGE_SESSION=s; Path=/; Secure; HttpOnly');
    expect(await response.json()).toEqual({ id: 1, email: 'aarav@skillbridge.edu' });
  });

  it('handles 204 No Content safely with null response body', async () => {
    fetchMock.mockResolvedValue({
      status: 204,
      statusText: 'No Content',
      headers: new Headers(),
      body: 'should-be-nulled-for-204',
    });

    const req = new Request('https://skillbridge.pages.dev/api/projects/1', { method: 'DELETE' });
    const response = await onRequest({ request: req, env: proxyEnv });
    expect(response.status).toBe(204);
    expect(response.body).toBeNull();
  });

  it('rejects missing, non-HTTPS BACKEND_ORIGIN, or missing PROXY_SHARED_SECRET with 502', async () => {
    const req = new Request('https://skillbridge.pages.dev/api/health', { method: 'GET' });

    const missing = await onRequest({ request: req, env: {} });
    expect(missing.status).toBe(502);

    const insecure = await onRequest({
      request: req,
      env: { ...proxyEnv, BACKEND_ORIGIN: 'http://skillbridge-api.up.railway.app' },
    });
    expect(insecure.status).toBe(502);

    const missingSecret = await onRequest({
      request: req,
      env: { BACKEND_ORIGIN: proxyEnv.BACKEND_ORIGIN },
    });
    expect(missingSecret.status).toBe(502);
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it('uses relative /api requests when VITE_API_BASE_URL is empty or in production mode', () => {
    vi.stubEnv('VITE_API_BASE_URL', '');
    expect(resolveApiBaseUrl()).toBe('');

    vi.stubEnv('VITE_API_BASE_URL', undefined);
    vi.stubEnv('PROD', true);
    expect(resolveApiBaseUrl()).toBe('');
  });
});
