import { test } from "node:test";
import assert from "node:assert/strict";
import fs from "node:fs";
import os from "node:os";
import path from "node:path";
import { startServer } from "../server.js";

function sample(id = "demo") {
  return {
    schemaVersion: 1,
    project: {
      id,
      name: "Demo API",
      description: "sample",
      publishedAt: "2026-12-28T00:00:00Z",
    },
    endpoints: [
      {
        id: "http:GET:/users/{id}",
        name: "Get user",
        folder: "User",
        description: "Load one user",
        className: "UserController",
        protocol: "HTTP",
        method: "GET",
        path: "/users/{id}",
        contentType: null,
        parameters: [{ name: "id", in: "path", type: "text", required: true, description: "user id", example: null }],
        headers: [],
        requestBody: null,
        responseBody: { typeName: "User", example: { id: 1, name: "string" }, fields: [{ name: "id", type: "long", required: true, description: "", depth: 0 }] },
        grpc: null,
      },
    ],
  };
}

async function withServer(options, run) {
  const dataDir = fs.mkdtempSync(path.join(os.tmpdir(), "easyapi-docs-"));
  const started = await startServer({ port: 0, host: "127.0.0.1", dataDir, token: options.token ?? "" });
  try {
    await run(started, dataDir);
  } finally {
    await started.close();
    fs.rmSync(dataDir, { recursive: true, force: true });
  }
}

test("publish replaces the project catalog and the docs page is served", async () => {
  await withServer({}, async ({ baseUrl }) => {
    const first = await fetch(`${baseUrl}/api/v1/publish`, {
      method: "POST",
      headers: { "content-type": "application/json" },
      body: JSON.stringify(sample()),
    });
    assert.equal(first.status, 200);
    const published = await first.json();
    assert.equal(published.ok, true);
    assert.equal(published.endpointCount, 1);
    assert.match(published.url, /\/p\/demo$/);

    const listed = await (await fetch(`${baseUrl}/api/v1/projects`)).json();
    assert.equal(listed.projects.length, 1);
    assert.equal(listed.projects[0].name, "Demo API");

    const catalog = await (await fetch(`${baseUrl}/api/v1/projects/demo`)).json();
    assert.equal(catalog.endpoints[0].path, "/users/{id}");

    const page = await fetch(`${baseUrl}/p/demo`);
    assert.equal(page.status, 200);
    assert.match(await page.text(), /EasyApi Docs/);

    const replacement = sample();
    replacement.endpoints.push({
      ...replacement.endpoints[0],
      id: "http:POST:/users",
      method: "POST",
      path: "/users",
      name: "Create user",
    });
    const second = await fetch(`${baseUrl}/api/v1/publish`, {
      method: "POST",
      headers: { "content-type": "application/json" },
      body: JSON.stringify(replacement),
    });
    assert.equal((await second.json()).endpointCount, 2);
  });
});

test("rejects bad token, bad schema, bad json and path traversal ids", async () => {
  await withServer({ token: "secret" }, async ({ baseUrl }) => {
    const unauthorized = await fetch(`${baseUrl}/api/v1/publish`, {
      method: "POST",
      headers: { "content-type": "application/json" },
      body: JSON.stringify(sample()),
    });
    assert.equal(unauthorized.status, 401);

    const badJson = await fetch(`${baseUrl}/api/v1/publish`, {
      method: "POST",
      headers: { "content-type": "application/json", authorization: "Bearer secret" },
      body: "{",
    });
    assert.equal(badJson.status, 400);

    const badSchema = sample();
    badSchema.schemaVersion = 2;
    const schema = await fetch(`${baseUrl}/api/v1/publish`, {
      method: "POST",
      headers: { "content-type": "application/json", authorization: "Bearer secret" },
      body: JSON.stringify(badSchema),
    });
    assert.equal(schema.status, 400);

    const traversal = sample("../etc");
    const evil = await fetch(`${baseUrl}/api/v1/publish`, {
      method: "POST",
      headers: { "content-type": "application/json", authorization: "Bearer secret" },
      body: JSON.stringify(traversal),
    });
    assert.equal(evil.status, 400);

    const openRead = await fetch(`${baseUrl}/api/v1/projects`);
    assert.equal(openRead.status, 200);
  });
});

test("concurrent publishes leave a complete catalog", async () => {
  await withServer({}, async ({ baseUrl, }, dataDir) => {
    const jobs = Array.from({ length: 8 }, (_, index) => {
      const catalog = sample("race");
      catalog.project.name = `Race ${index}`;
      catalog.endpoints[0].name = `endpoint-${index}`;
      return fetch(`${baseUrl}/api/v1/publish`, {
        method: "POST",
        headers: { "content-type": "application/json" },
        body: JSON.stringify(catalog),
      });
    });
    const results = await Promise.all(jobs);
    for (const result of results) assert.equal(result.status, 200);
    const stored = JSON.parse(fs.readFileSync(path.join(dataDir, "race.json"), "utf8"));
    assert.equal(stored.schemaVersion, 1);
    assert.equal(stored.endpoints.length, 1);
    assert.match(stored.endpoints[0].name, /^endpoint-\d$/);
  });
});
