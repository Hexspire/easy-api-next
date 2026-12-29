import http from "node:http";
import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";
import { timingSafeEqual } from "node:crypto";

const ROOT = path.dirname(fileURLToPath(import.meta.url));
const PUBLIC_DIR = path.join(ROOT, "public");
const PROJECT_ID = /^[A-Za-z0-9._-]{1,80}$/;
const MAX_BODY_BYTES = 8 * 1024 * 1024;
const SCHEMA_VERSION = 1;

const MIME = {
  ".html": "text/html; charset=utf-8",
  ".js": "text/javascript; charset=utf-8",
  ".css": "text/css; charset=utf-8",
  ".svg": "image/svg+xml",
  ".json": "application/json; charset=utf-8",
};

export function startServer(options = {}) {
  const host = options.host ?? process.env.HOST ?? "127.0.0.1";
  const port = options.port ?? Number(process.env.PORT ?? 3780);
  const dataDir = path.resolve(options.dataDir ?? process.env.DOCS_DATA_DIR ?? path.join(ROOT, "data"));
  const token = options.token ?? process.env.DOCS_TOKEN ?? "";

  fs.mkdirSync(dataDir, { recursive: true });

  const server = http.createServer((req, res) => {
    handle(req, res, { dataDir, token, host, port }).catch((error) => {
      console.error("docs-portal request failed", error);
      if (!res.headersSent) {
        sendJson(res, 500, { ok: false, error: "internal error" });
      } else {
        res.end();
      }
    });
  });

  return new Promise((resolve, reject) => {
    server.once("error", reject);
    server.listen(port, host, () => {
      const address = server.address();
      const actualPort = typeof address === "object" && address ? address.port : port;
      const baseUrl = `http://${host === "0.0.0.0" ? "127.0.0.1" : host}:${actualPort}`;
      resolve({
        server,
        baseUrl,
        close: () =>
          new Promise((closeResolve, closeReject) => {
            server.close((error) => (error ? closeReject(error) : closeResolve()));
          }),
      });
    });
  });
}

async function handle(req, res, ctx) {
  const url = new URL(req.url ?? "/", `http://${req.headers.host ?? "127.0.0.1"}`);
  const method = req.method ?? "GET";

  if (method === "POST" && url.pathname === "/api/v1/publish") {
    await publish(req, res, ctx);
    return;
  }
  if (method === "GET" && url.pathname === "/api/v1/projects") {
    sendJson(res, 200, { ok: true, projects: listProjects(ctx.dataDir) });
    return;
  }
  const projectMatch = url.pathname.match(/^\/api\/v1\/projects\/([^/]+)$/);
  if (method === "GET" && projectMatch) {
    const id = decodeURIComponent(projectMatch[1]);
    if (!PROJECT_ID.test(id)) {
      sendJson(res, 400, { ok: false, error: "invalid project id" });
      return;
    }
    const catalog = readCatalog(ctx.dataDir, id);
    if (!catalog) {
      sendJson(res, 404, { ok: false, error: "project not found" });
      return;
    }
    sendJson(res, 200, catalog);
    return;
  }

  if (method === "GET" && (url.pathname === "/" || /^\/p\/[^/]+$/.test(url.pathname))) {
    sendFile(res, path.join(PUBLIC_DIR, "index.html"));
    return;
  }
  if (method === "GET" && url.pathname.startsWith("/")) {
    const relative = path.normalize(url.pathname).replace(/^(\.\.(\/|\\|$))+/, "");
    const file = path.join(PUBLIC_DIR, relative);
    if (file.startsWith(PUBLIC_DIR) && fs.existsSync(file) && fs.statSync(file).isFile()) {
      sendFile(res, file);
      return;
    }
  }

  sendJson(res, 404, { ok: false, error: "not found" });
}

async function publish(req, res, ctx) {
  if (ctx.token && !authorized(req, ctx.token)) {
    sendJson(res, 401, { ok: false, error: "unauthorized" });
    return;
  }

  let raw;
  try {
    raw = await readBody(req);
  } catch (error) {
    sendJson(res, error.status ?? 400, { ok: false, error: error.message });
    return;
  }

  let catalog;
  try {
    catalog = JSON.parse(raw);
  } catch {
    sendJson(res, 400, { ok: false, error: "body must be JSON" });
    return;
  }

  const problem = validateCatalog(catalog);
  if (problem) {
    sendJson(res, 400, { ok: false, error: problem });
    return;
  }

  const projectId = catalog.project.id;
  writeCatalog(ctx.dataDir, projectId, catalog);
  const hostHeader = req.headers.host ?? `${ctx.host}:${ctx.port}`;
  sendJson(res, 200, {
    ok: true,
    projectId,
    endpointCount: catalog.endpoints.length,
    url: `http://${hostHeader}/p/${encodeURIComponent(projectId)}`,
  });
}

function validateCatalog(catalog) {
  if (!catalog || typeof catalog !== "object" || Array.isArray(catalog)) return "catalog must be an object";
  if (catalog.schemaVersion !== SCHEMA_VERSION) return `unsupported schemaVersion, expected ${SCHEMA_VERSION}`;
  const project = catalog.project;
  if (!project || typeof project !== "object") return "project is required";
  if (typeof project.id !== "string" || !PROJECT_ID.test(project.id)) return "project.id is invalid";
  if (typeof project.name !== "string" || !project.name.trim()) return "project.name is required";
  if (!Array.isArray(catalog.endpoints)) return "endpoints must be an array";
  return null;
}

function authorized(req, token) {
  const header = req.headers.authorization ?? "";
  const expected = Buffer.from(`Bearer ${token}`);
  const actual = Buffer.from(header);
  if (actual.length !== expected.length) return false;
  return timingSafeEqual(actual, expected);
}

function readBody(req) {
  return new Promise((resolve, reject) => {
    const chunks = [];
    let size = 0;
    req.on("data", (chunk) => {
      size += chunk.length;
      if (size > MAX_BODY_BYTES) {
        const error = new Error("body too large");
        error.status = 413;
        reject(error);
        req.destroy();
        return;
      }
      chunks.push(chunk);
    });
    req.on("end", () => resolve(Buffer.concat(chunks).toString("utf8")));
    req.on("error", reject);
  });
}

function catalogPath(dataDir, projectId) {
  const file = path.resolve(dataDir, `${projectId}.json`);
  if (!file.startsWith(path.resolve(dataDir) + path.sep) && file !== path.resolve(dataDir)) {
    throw new Error("invalid catalog path");
  }
  return file;
}

function writeCatalog(dataDir, projectId, catalog) {
  const file = catalogPath(dataDir, projectId);
  const tmp = `${file}.tmp`;
  fs.writeFileSync(tmp, JSON.stringify(catalog, null, 2));
  fs.renameSync(tmp, file);
}

function readCatalog(dataDir, projectId) {
  const file = catalogPath(dataDir, projectId);
  if (!fs.existsSync(file)) return null;
  return JSON.parse(fs.readFileSync(file, "utf8"));
}

function listProjects(dataDir) {
  if (!fs.existsSync(dataDir)) return [];
  return fs
    .readdirSync(dataDir)
    .filter((name) => name.endsWith(".json"))
    .map((name) => {
      try {
        const catalog = JSON.parse(fs.readFileSync(path.join(dataDir, name), "utf8"));
        return {
          id: catalog.project?.id ?? name.replace(/\.json$/, ""),
          name: catalog.project?.name ?? name,
          description: catalog.project?.description ?? null,
          publishedAt: catalog.project?.publishedAt ?? null,
          endpointCount: Array.isArray(catalog.endpoints) ? catalog.endpoints.length : 0,
        };
      } catch {
        return null;
      }
    })
    .filter(Boolean)
    .sort((a, b) => String(b.publishedAt ?? "").localeCompare(String(a.publishedAt ?? "")));
}

function sendJson(res, status, body) {
  const payload = JSON.stringify(body);
  res.writeHead(status, {
    "content-type": "application/json; charset=utf-8",
    "cache-control": "no-store",
  });
  res.end(payload);
}

function sendFile(res, file) {
  const ext = path.extname(file);
  res.writeHead(200, { "content-type": MIME[ext] ?? "application/octet-stream" });
  fs.createReadStream(file).pipe(res);
}

const isMain = process.argv[1] && path.resolve(process.argv[1]) === fileURLToPath(import.meta.url);
if (isMain) {
  const started = await startServer();
  console.log(`EasyApi Docs Portal listening on ${started.baseUrl}`);
  if (!(process.env.DOCS_TOKEN ?? "")) {
    console.log("DOCS_TOKEN is empty: publish is open. Set a token before exposing this server.");
  }
}
