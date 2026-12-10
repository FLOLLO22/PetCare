// Servidor de desarrollo sin dependencias: sirve dist/ y redirige /api al backend (mismo origen, como nginx).
// localhost es un "contexto seguro", así que el Service Worker funciona sin HTTPS durante el desarrollo.
import { createServer, request } from 'node:http';
import { createReadStream, existsSync, statSync } from 'node:fs';
import { extname, join, normalize } from 'node:path';

const dist = new URL('../dist', import.meta.url).pathname;
const api = new URL(process.env.API_URL || 'http://localhost:8080');
const port = Number(process.env.PORT || 5173);
const types = { '.html': 'text/html; charset=utf-8', '.js': 'text/javascript', '.mjs': 'text/javascript', '.css': 'text/css',
  '.json': 'application/json', '.webmanifest': 'application/manifest+json', '.png': 'image/png', '.svg': 'image/svg+xml',
  '.woff2': 'font/woff2', '.woff': 'font/woff' };

createServer((req, res) => {
  if (req.url.startsWith('/api/')) {
    const p = request({ host: api.hostname, port: api.port, path: req.url, method: req.method,
      headers: { ...req.headers, host: api.host, 'x-forwarded-for': req.socket.remoteAddress } }, (r) => {
      res.writeHead(r.statusCode, r.headers);
      r.pipe(res);
    });
    p.on('error', () => { res.writeHead(502); res.end('{"message":"Backend no disponible","error":true,"status":502}'); });
    req.pipe(p);
    return;
  }
  const path = normalize(decodeURIComponent(req.url.split('?')[0])).replace(/^(\.\.[/\\])+/, '');
  let file = join(dist, path === '/' ? 'index.html' : path);
  if (!file.startsWith(dist) || !existsSync(file) || statSync(file).isDirectory()) file = join(dist, 'index.html');
  res.writeHead(200, { 'Content-Type': types[extname(file)] || 'application/octet-stream', 'Cache-Control': 'no-cache' });
  createReadStream(file).pipe(res);
}).listen(port, () => console.log(`PetCare dev: http://localhost:${port} (API → ${api.href})`));
