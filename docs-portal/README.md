# EasyApi Docs Portal

A small documentation site that receives the API catalog published by the EasyApi plugin and shows it the way an API docs product does: project list, folder tree, and per-endpoint detail.

This is not a full Apifox clone. It does not mock, debug, or manage teams. It is the place the plugin pushes a project's complete API catalog so other people can read it.

## Run

```bash
cd docs-portal
node server.js
```

Open [http://127.0.0.1:3780](http://127.0.0.1:3780).

Optional environment variables:

| Variable | Default | Meaning |
|----------|---------|---------|
| `PORT` | `3780` | Listen port |
| `HOST` | `127.0.0.1` | Bind address |
| `DOCS_TOKEN` | *(empty)* | When set, `POST /api/v1/publish` requires `Authorization: Bearer <token>`. Reading docs stays public. |
| `DOCS_DATA_DIR` | `docs-portal/data` | Directory that stores published catalogs |

## Publish contract

`POST /api/v1/publish`

- Body: catalog JSON, `schemaVersion` must be `1`
- `project.id` must match `[A-Za-z0-9._-]{1,80}`
- A successful publish **replaces** the previous catalog for that project id
- Response:

```json
{
  "ok": true,
  "projectId": "demo",
  "endpointCount": 12,
  "url": "http://127.0.0.1:3780/p/demo"
}
```

Other routes:

- `GET /api/v1/projects` — published projects
- `GET /api/v1/projects/:id` — one catalog
- `GET /p/:id` — documentation page

## Test

```bash
cd docs-portal
npm test
```
