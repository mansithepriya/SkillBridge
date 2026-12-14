// @vitest-environment node
import fs from 'node:fs/promises';
import os from 'node:os';
import path from 'node:path';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import {
  createSkillBridgeServer,
  normalizeBackendOrigin,
  resolveTrustedClientIp,
  sanitizeUpstreamSetCookie,
} from '../../server.mjs';

describe('Node.js frontend server and /api reverse proxy', () => {
  let tempDistDir;
  let server;
  let baseUrl;
  let fetchMock;
  const proxySecret = 'test-node-proxy-secret-32-characters-min';

  beforeEach(async () => {
    tempDistDir = await fs.mkdtemp(path.join(os.tmpdir(), 'skillbridge-dist-'));
    await fs.mkdir(path.join(tempDistDir, 'assets'), { recursive: true });
    await fs.writeFile(path.join(tempDistDir, 'index.html'), '<!doctype html><html><body>SkillBridge SPA</body></html>');
    await fs.writeFile(path.join(tempDistDir, 'assets', 'app-123.js'), 'console.log("ok");');
    fetchMock = vi.fn();
  });

  afterEach(async () => {
    if (server) {
      await new Promise((resolve) => server.close(resolve));
      server = null;
    }
    if (tempDistDir) {
      await fs.rm(tempDistDir, { recursive: true, force: true });
    }
  });

  async function startTestServer(overrides = {}) {
    server = createSkillBridgeServer({
      distDir: tempDistDir,
      backendOrigin: 'https://skillbridge-web-staging.up.railway.app/',
      proxySecret,
      fetchImpl: fetchMock,
      ...overrides,
    });
    await new Promise((resolve) => server.listen(0, '127.0.0.1', resolve));
    const { port } = server.address();
    baseUrl = `http://127.0.0.1:${port}`;
  }

  it('serves /healthz as 200 when build and proxy config exist and 503 when missing', async () => {
    await startTestServer();
    const okRes = await fetch(`${baseUrl}/healthz`);
    expect(okRes.status).toBe(200);
    expect(await okRes.json()).toEqual({ status: 'UP', service: 'skillbridge-frontend' });

    await new Promise((resolve) => server.close(resolve));
    await startTestServer({ proxySecret: '' });
    const downRes = await fetch(`${baseUrl}/healthz`);
    expect(downRes.status).toBe(503);
    expect(await downRes.json()).toEqual({ status: 'DOWN', service: 'skillbridge-frontend' });
  });

  it('serves built assets with immutable cache and SPA fallback without hijacking missing asset files', async () => {
    await startTestServer();

    const assetRes = await fetch(`${baseUrl}/assets/app-123.js`);
    expect(assetRes.status).toBe(200);
    expect(assetRes.headers.get('cache-control')).toContain('immutable');
    expect(await assetRes.text()).toContain('console.log("ok")');

    const spaRes = await fetch(`${baseUrl}/projects/42`);
    expect(spaRes.status).toBe(200);
    expect(spaRes.headers.get('cache-control')).toBe('no-cache');
    expect(await spaRes.text()).toContain('SkillBridge SPA');

    const missingAssetRes = await fetch(`${baseUrl}/assets/does-not-exist.js`);
    expect(missingAssetRes.status).toBe(404);
  });

  it('proxies /api/* securely: strips spoofed headers, adds secret + client IP, and preserves Set-Cookie', async () => {
    const upstreamHeaders = new Headers({
      'Content-Type': 'application/json',
      'Content-Encoding': 'gzip',
      'Content-Length': '999',
    });
    upstreamHeaders.append(
      'Set-Cookie',
      'SKILLBRIDGE_SESSION=sess-123; Path=/; Domain=skillbridge-web-staging.up.railway.app; Secure; HttpOnly; SameSite=Lax'
    );
    upstreamHeaders.append('Set-Cookie', 'XSRF-TOKEN=csrf-456; Path=/; Secure; SameSite=Lax');

    fetchMock.mockResolvedValue(
      new Response(JSON.stringify({ id: 7, fullName: 'Aarav' }), {
        status: 200,
        headers: upstreamHeaders,
      })
    );

    await startTestServer();
    const res = await fetch(`${baseUrl}/api/auth/login?mode=web`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Cookie: 'XSRF-TOKEN=csrf-456',
        'X-XSRF-TOKEN': 'csrf-456',
        'X-SkillBridge-Proxy-Secret': 'spoofed',
        'X-SkillBridge-Client-Ip': '1.2.3.4',
        'X-Forwarded-For': '9.9.9.9, 198.51.100.24',
      },
      body: JSON.stringify({ email: 'aarav@skillbridge.edu', password: 'pw' }),
    });

    expect(res.status).toBe(200);
    expect(res.headers.get('content-encoding')).toBeNull();
    expect(fetchMock).toHaveBeenCalledTimes(1);

    const [targetUrl, init] = fetchMock.mock.calls[0];
    expect(targetUrl).toBe('https://skillbridge-web-staging.up.railway.app/api/auth/login?mode=web');
    expect(init.method).toBe('POST');
    expect(init.redirect).toBe('manual');
    expect(init.headers.get('x-skillbridge-proxy-secret')).toBe(proxySecret);
    expect(init.headers.get('x-skillbridge-client-ip')).toBe('198.51.100.24');
    expect(init.headers.get('x-forwarded-for')).toBeNull();
    expect(init.headers.get('cookie')).toBe('XSRF-TOKEN=csrf-456');
    expect(init.headers.get('x-xsrf-token')).toBe('csrf-456');

    const cookies = res.headers.getSetCookie();
    expect(cookies).toEqual([
      'SKILLBRIDGE_SESSION=sess-123; Path=/; Secure; HttpOnly; SameSite=Lax',
      'XSRF-TOKEN=csrf-456; Path=/; Secure; SameSite=Lax',
    ]);
    expect(await res.json()).toEqual({ id: 7, fullName: 'Aarav' });
  });

  it('rejects open-proxy URL tricks and non-HTTPS backend origins in production mode', async () => {
    expect(normalizeBackendOrigin('http://skillbridge-web-staging.up.railway.app')).toBeNull();
    expect(normalizeBackendOrigin('https://user:pass@skillbridge-web-staging.up.railway.app')).toBeNull();
    expect(normalizeBackendOrigin('https://skillbridge-web-staging.up.railway.app/')).toBe(
      'https://skillbridge-web-staging.up.railway.app'
    );
    expect(sanitizeUpstreamSetCookie('A=1; Path=/; Domain=x.railway.app; HttpOnly')).toBe('A=1; Path=/; HttpOnly');
    expect(resolveTrustedClientIp({ 'x-forwarded-for': 'bad, 203.0.113.10' }, '127.0.0.1')).toBe('203.0.113.10');

    await startTestServer({ backendOrigin: 'http://insecure.example.com' });
    const badCfgRes = await fetch(`${baseUrl}/api/health`);
    expect(badCfgRes.status).toBe(502);
    expect(fetchMock).not.toHaveBeenCalled();

    await new Promise((resolve) => server.close(resolve));
    fetchMock.mockResolvedValue(new Response(JSON.stringify({ ok: true }), { status: 200 }));
    await startTestServer();

    const doubleSlashRes = await fetch(`${baseUrl}//evil.example/api/health`, { redirect: 'manual' });
    expect(doubleSlashRes.status).toBe(400);

    const apiDoubleSlashRes = await fetch(`${baseUrl}/api//evil.example/steal`, { redirect: 'manual' });
    expect(apiDoubleSlashRes.status).toBe(200);
    expect(new URL(fetchMock.mock.calls[fetchMock.mock.calls.length - 1][0]).origin).toBe(
      'https://skillbridge-web-staging.up.railway.app'
    );
  });
});
