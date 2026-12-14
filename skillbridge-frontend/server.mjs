import fs from 'node:fs/promises';
import http from 'node:http';
import path from 'node:path';
import { Readable } from 'node:stream';
import { fileURLToPath } from 'node:url';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);

const DEFAULT_DIST_DIR = path.resolve(__dirname, 'dist');
const MAX_PROXY_BODY_BYTES = 5 * 1024 * 1024; // 5 MiB request payload cap
const NULL_BODY_STATUSES = new Set([204, 205, 304]);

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
  // Strip spoofable forwarding / proxy trust headers; only server-derived values go upstream
  'x-forwarded-for',
  'x-forwarded-host',
  'x-forwarded-proto',
  'x-forwarded-port',
  'forwarded',
  'x-real-ip',
  'true-client-ip',
  'cf-connecting-ip',
  'x-skillbridge-proxy-secret',
  'x-skillbridge-client-ip',
]);

const STRIPPED_RESPONSE_HEADERS = new Set([
  'connection',
  'transfer-encoding',
  'keep-alive',
  'proxy-authenticate',
  'proxy-authorization',
  'te',
  'trailer',
  'upgrade',
  'set-cookie',
  // Node fetch() transparently decodes compressed streams, so forwarding these causes decoding failures
  'content-encoding',
  'content-length',
]);

const MIME_TYPES = {
  '.html': 'text/html; charset=utf-8',
  '.js': 'application/javascript; charset=utf-8',
  '.mjs': 'application/javascript; charset=utf-8',
  '.css': 'text/css; charset=utf-8',
  '.json': 'application/json; charset=utf-8',
  '.svg': 'image/svg+xml',
  '.png': 'image/png',
  '.jpg': 'image/jpeg',
  '.jpeg': 'image/jpeg',
  '.webp': 'image/webp',
  '.ico': 'image/x-icon',
  '.woff': 'font/woff',
  '.woff2': 'font/woff2',
  '.txt': 'text/plain; charset=utf-8',
  '.map': 'application/json; charset=utf-8',
};

const IPV4_RE = /^(25[0-5]|2[0-4]\d|1\d\d|[1-9]?\d)(\.(25[0-5]|2[0-4]\d|1\d\d|[1-9]?\d)){3}$/;
const IPV6_RE = /^[0-9a-fA-F:]{2,45}$/;

export function sanitizeUpstreamSetCookie(setCookieHeader) {
  return String(setCookieHeader).replace(/;\s*Domain=[^;]*/gi, '');
}

export function normalizeBackendOrigin(rawOrigin, { allowHttp = false } = {}) {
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
  const allowedProtocol = parsed.protocol === 'https:' || (allowHttp && parsed.protocol === 'http:');
  if (!allowedProtocol || parsed.username || parsed.password) {
    return null;
  }
  return `${parsed.protocol}//${parsed.host}`;
}

function isValidIpLiteral(value) {
  if (typeof value !== 'string') {
    return false;
  }
  const trimmed = value.trim();
  if (!trimmed || trimmed.length > 45) {
    return false;
  }
  return IPV4_RE.test(trimmed) || (trimmed.includes(':') && IPV6_RE.test(trimmed));
}

function normalizeRemoteAddr(addr) {
  if (typeof addr !== 'string') {
    return null;
  }
  const stripped = addr.startsWith('::ffff:') ? addr.slice(7) : addr;
  return isValidIpLiteral(stripped) ? stripped : null;
}

export function resolveTrustedClientIp(headers, remoteAddress) {
  // Railway's edge appends the true peer IP as the last X-Forwarded-For entry (or sets X-Real-IP).
  const realIp = headers['x-real-ip'];
  if (typeof realIp === 'string' && isValidIpLiteral(realIp)) {
    return realIp.trim();
  }
  const xff = headers['x-forwarded-for'];
  if (typeof xff === 'string' && xff.trim()) {
    const parts = xff.split(',').map((part) => part.trim()).filter(Boolean);
    for (let i = parts.length - 1; i >= 0; i -= 1) {
      const normalized = normalizeRemoteAddr(parts[i]);
      if (normalized) {
        return normalized;
      }
    }
  }
  return normalizeRemoteAddr(remoteAddress);
}

function hasNullBodyStatus(status) {
  return NULL_BODY_STATUSES.has(status) || (status >= 100 && status < 200);
}

function sendJson(res, status, payload) {
  const body = JSON.stringify(payload);
  res.writeHead(status, {
    'Content-Type': 'application/json; charset=utf-8',
    'Cache-Control': 'no-store',
    'Content-Length': Buffer.byteLength(body),
  });
  res.end(body);
}

async function readRequestBody(req, maxBytes = MAX_PROXY_BODY_BYTES) {
  const chunks = [];
  let total = 0;
  for await (const chunk of req) {
    const buf = Buffer.isBuffer(chunk) ? chunk : Buffer.from(chunk);
    total += buf.length;
    if (total > maxBytes) {
      const err = new Error('Request body exceeds maximum allowed size.');
      err.code = 'PAYLOAD_TOO_LARGE';
      throw err;
    }
    chunks.push(buf);
  }
  return chunks.length > 0 ? Buffer.concat(chunks) : undefined;
}

function shouldProxyPath(pathname) {
  return pathname === '/api' || pathname.startsWith('/api/');
}

async function fileExistsRegular(filePath) {
  try {
    const stat = await fs.stat(filePath);
    return stat.isFile();
  } catch {
    return false;
  }
}

export function createSkillBridgeServer({
  distDir = DEFAULT_DIST_DIR,
  backendOrigin: rawBackendOrigin = process.env.BACKEND_ORIGIN,
  proxySecret: rawProxySecret = process.env.PROXY_SHARED_SECRET,
  allowHttpBackend = false,
  fetchImpl = globalThis.fetch,
} = {}) {
  const resolvedDistDir = path.resolve(distDir);
  const distPrefix = resolvedDistDir.endsWith(path.sep) ? resolvedDistDir : `${resolvedDistDir}${path.sep}`;
  const indexHtmlPath = path.join(resolvedDistDir, 'index.html');

  async function handleHealthz(req, res) {
    if (req.method !== 'GET' && req.method !== 'HEAD') {
      res.writeHead(405, { Allow: 'GET, HEAD' });
      res.end();
      return;
    }
    const backendOrigin = normalizeBackendOrigin(rawBackendOrigin, { allowHttp: allowHttpBackend });
    const proxySecret = typeof rawProxySecret === 'string' ? rawProxySecret.trim() : '';
    const hasIndex = await fileExistsRegular(indexHtmlPath);

    if (!hasIndex || !backendOrigin || !proxySecret) {
      sendJson(res, 503, { status: 'DOWN', service: 'skillbridge-frontend' });
      return;
    }
    if (req.method === 'HEAD') {
      res.writeHead(200, { 'Content-Type': 'application/json; charset=utf-8', 'Cache-Control': 'no-store' });
      res.end();
      return;
    }
    sendJson(res, 200, { status: 'UP', service: 'skillbridge-frontend' });
  }

  async function handleApiProxy(req, res, parsedUrl) {
    const backendOrigin = normalizeBackendOrigin(rawBackendOrigin, { allowHttp: allowHttpBackend });
    const proxySecret = typeof rawProxySecret === 'string' ? rawProxySecret.trim() : '';

    if (!backendOrigin || !proxySecret) {
      sendJson(res, 502, {
        status: 502,
        error: 'Bad Gateway',
        message: 'Upstream API proxy configuration is incomplete.',
      });
      return;
    }

    let upstreamUrl;
    try {
      upstreamUrl = new URL(`${parsedUrl.pathname}${parsedUrl.search}`, backendOrigin);
    } catch {
      sendJson(res, 400, { status: 400, error: 'Bad Request', message: 'Invalid API request path.' });
      return;
    }

    if (upstreamUrl.origin !== backendOrigin || !shouldProxyPath(upstreamUrl.pathname)) {
      sendJson(res, 400, { status: 400, error: 'Bad Request', message: 'Disallowed proxy target.' });
      return;
    }

    const method = (req.method || 'GET').toUpperCase();
    const hasBody = method !== 'GET' && method !== 'HEAD';
    let body;
    if (hasBody) {
      try {
        body = await readRequestBody(req);
      } catch (err) {
        if (err?.code === 'PAYLOAD_TOO_LARGE') {
          sendJson(res, 413, { status: 413, error: 'Payload Too Large', message: 'Request body is too large.' });
          return;
        }
        sendJson(res, 400, { status: 400, error: 'Bad Request', message: 'Unable to read request body.' });
        return;
      }
    }

    const forwardedHeaders = new Headers();
    for (const [key, rawValue] of Object.entries(req.headers)) {
      if (rawValue === undefined || STRIPPED_REQUEST_HEADERS.has(key.toLowerCase())) {
        continue;
      }
      if (Array.isArray(rawValue)) {
        for (const item of rawValue) {
          forwardedHeaders.append(key, item);
        }
      } else {
        forwardedHeaders.append(key, rawValue);
      }
    }

    forwardedHeaders.set('X-SkillBridge-Proxy-Secret', proxySecret);
    const clientIp = resolveTrustedClientIp(req.headers, req.socket?.remoteAddress);
    if (clientIp) {
      forwardedHeaders.set('X-SkillBridge-Client-Ip', clientIp);
    }

    let upstreamResponse;
    try {
      upstreamResponse = await fetchImpl(upstreamUrl.toString(), {
        method,
        headers: forwardedHeaders,
        body,
        redirect: 'manual',
      });
    } catch {
      sendJson(res, 502, {
        status: 502,
        error: 'Bad Gateway',
        message: 'Unable to reach SkillBridge API backend.',
      });
      return;
    }

    for (const [key, value] of upstreamResponse.headers.entries()) {
      if (!STRIPPED_RESPONSE_HEADERS.has(key.toLowerCase())) {
        res.setHeader(key, value);
      }
    }

    // Preserve multiple Set-Cookie headers individually (SKILLBRIDGE_SESSION + XSRF-TOKEN)
    let setCookies = [];
    if (typeof upstreamResponse.headers.getSetCookie === 'function') {
      setCookies = upstreamResponse.headers.getSetCookie().map(sanitizeUpstreamSetCookie);
    } else {
      const single = upstreamResponse.headers.get('set-cookie');
      if (single) {
        setCookies = [sanitizeUpstreamSetCookie(single)];
      }
    }
    if (setCookies.length > 0) {
      res.setHeader('Set-Cookie', setCookies);
    }

    res.statusCode = upstreamResponse.status;

    if (method === 'HEAD' || hasNullBodyStatus(upstreamResponse.status) || !upstreamResponse.body) {
      res.end();
      return;
    }

    try {
      const nodeStream = Readable.fromWeb(upstreamResponse.body);
      nodeStream.on('error', () => {
        if (!res.writableEnded) {
          res.destroy();
        }
      });
      nodeStream.pipe(res);
    } catch {
      const buf = Buffer.from(await upstreamResponse.arrayBuffer());
      res.end(buf);
    }
  }

  async function handleStaticOrSpa(req, res, parsedUrl) {
    if (req.method !== 'GET' && req.method !== 'HEAD') {
      res.writeHead(405, { Allow: 'GET, HEAD' });
      res.end();
      return;
    }

    let decodedPath;
    try {
      decodedPath = decodeURIComponent(parsedUrl.pathname);
    } catch {
      res.writeHead(400);
      res.end('Bad Request');
      return;
    }

    const relativePath = decodedPath.replace(/^\/+/, '');
    const candidatePath = path.resolve(resolvedDistDir, relativePath || 'index.html');
    if (candidatePath !== resolvedDistDir && !candidatePath.startsWith(distPrefix)) {
      res.writeHead(403);
      res.end('Forbidden');
      return;
    }

    let fileToServe = null;
    if (relativePath && (await fileExistsRegular(candidatePath))) {
      fileToServe = candidatePath;
    } else if (relativePath && path.extname(relativePath)) {
      // Missing static asset (e.g. .js/.css/.png) must 404 rather than return index.html
      res.writeHead(404, { 'Content-Type': 'text/plain; charset=utf-8' });
      res.end('Not Found');
      return;
    } else if (await fileExistsRegular(indexHtmlPath)) {
      fileToServe = indexHtmlPath;
    }

    if (!fileToServe) {
      res.writeHead(503, { 'Content-Type': 'text/plain; charset=utf-8' });
      res.end('Frontend build output is unavailable.');
      return;
    }

    const ext = path.extname(fileToServe).toLowerCase();
    const contentType = MIME_TYPES[ext] || 'application/octet-stream';
    const isHashedAsset = fileToServe.startsWith(path.join(resolvedDistDir, 'assets') + path.sep);
    const cacheControl = isHashedAsset ? 'public, max-age=31536000, immutable' : 'no-cache';

    const content = await fs.readFile(fileToServe);
    res.writeHead(200, {
      'Content-Type': contentType,
      'Cache-Control': cacheControl,
      'Content-Length': content.length,
      'X-Content-Type-Options': 'nosniff',
    });
    if (req.method === 'HEAD') {
      res.end();
      return;
    }
    res.end(content);
  }

  return http.createServer(async (req, res) => {
    try {
      const rawUrl = req.url || '/';
      if (!rawUrl.startsWith('/') || rawUrl.startsWith('//')) {
        sendJson(res, 400, { status: 400, error: 'Bad Request', message: 'Invalid request path.' });
        return;
      }
      const parsedUrl = new URL(rawUrl, 'http://localhost');
      if (parsedUrl.pathname === '/healthz') {
        await handleHealthz(req, res);
        return;
      }
      if (shouldProxyPath(parsedUrl.pathname)) {
        await handleApiProxy(req, res, parsedUrl);
        return;
      }
      await handleStaticOrSpa(req, res, parsedUrl);
    } catch {
      if (!res.headersSent) {
        sendJson(res, 500, { status: 500, error: 'Internal Server Error', message: 'Unexpected server error.' });
      } else if (!res.writableEnded) {
        res.end();
      }
    }
  });
}

const isEntryPoint = process.argv[1] && path.resolve(process.argv[1]) === __filename;
if (isEntryPoint) {
  const port = Number(process.env.PORT || 3000);
  const host = process.env.HOST || '0.0.0.0';
  const server = createSkillBridgeServer();
  server.listen(port, host, () => {
    const hasBackendOrigin = Boolean(normalizeBackendOrigin(process.env.BACKEND_ORIGIN));
    const hasProxySecret = Boolean(process.env.PROXY_SHARED_SECRET && process.env.PROXY_SHARED_SECRET.trim());
    console.log(
      `SkillBridge frontend server listening on port ${port} (proxyReady=${hasBackendOrigin && hasProxySecret})`
    );
  });
}
