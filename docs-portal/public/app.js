const app = document.getElementById("app");

function escapeHtml(value) {
  return String(value ?? "")
    .replaceAll("&", "&amp;")
    .replaceAll("<", "&lt;")
    .replaceAll(">", "&gt;")
    .replaceAll('"', "&quot;");
}

function methodOf(endpoint) {
  if (endpoint.protocol === "gRPC") return "GRPC";
  return endpoint.method || "NO_METHOD";
}

function badge(endpoint) {
  const method = methodOf(endpoint);
  return `<span class="badge ${escapeHtml(method)}">${escapeHtml(method === "GRPC" ? "gRPC" : method)}</span>`;
}

async function loadJson(url) {
  const response = await fetch(url);
  if (!response.ok) throw new Error(`请求失败 ${response.status}`);
  return response.json();
}

function renderHome(projects) {
  const cards = projects
    .map(
      (project) => `
      <a class="card" href="/p/${encodeURIComponent(project.id)}">
        <h2>${escapeHtml(project.name)}</h2>
        <p>${escapeHtml(project.description || "从 EasyApi 发布的接口文档")}</p>
        <div class="meta">
          <span>${project.endpointCount} 个接口</span>
          <span>${escapeHtml(project.publishedAt || "")}</span>
        </div>
      </a>`
    )
    .join("");

  app.innerHTML = `
    <header class="topbar">
      <div class="brand">EasyApi Docs <span>接口文档站</span></div>
    </header>
    <main class="home">
      <section class="hero">
        <h1>已发布的 API 文档</h1>
        <p>在 IDEA 里打开 API Explorer，确认接口齐全后，点击 Publish Docs，把当前项目的完整接口推送到这个站点。</p>
      </section>
      ${
        projects.length
          ? `<div class="grid">${cards}</div>`
          : `<div class="empty">
              还没有项目。先启动本站点，再在插件里发布：
              <br />1. <code>node docs-portal/server.js</code>
              <br />2. IDEA → Tools → Publish API Docs
              <br />3. 地址填 <code>http://127.0.0.1:3780</code>
            </div>`
      }
    </main>
  `;
}

function groupEndpoints(endpoints) {
  const groups = new Map();
  for (const endpoint of endpoints) {
    const folder = endpoint.folder || endpoint.className || "未分组";
    if (!groups.has(folder)) groups.set(folder, []);
    groups.get(folder).push(endpoint);
  }
  return groups;
}

function matches(endpoint, query) {
  if (!query) return true;
  const haystack = [endpoint.name, endpoint.path, endpoint.method, endpoint.folder, endpoint.description, endpoint.className]
    .filter(Boolean)
    .join(" ")
    .toLowerCase();
  return haystack.includes(query);
}

function renderTable(headers, rows) {
  if (!rows.length) return `<p class="hint">无</p>`;
  return `<table><thead><tr>${headers.map((h) => `<th>${h}</th>`).join("")}</tr></thead><tbody>${rows.join("")}</tbody></table>`;
}

function renderFields(body) {
  if (!body) return `<p class="hint">无</p>`;
  const fields = body.fields || [];
  const rows = fields.map(
    (field) => `<tr>
      <td style="padding-left:${8 + (field.depth || 0) * 16}px">${escapeHtml(field.name)}</td>
      <td>${escapeHtml(field.type || "")}</td>
      <td class="${field.required ? "req" : ""}">${field.required ? "是" : "否"}</td>
      <td>${escapeHtml(field.description || "")}</td>
    </tr>`
  );
  return `
    ${renderTable(["名称", "类型", "必填", "说明"], rows)}
    <div class="section"><h3>示例</h3><pre>${escapeHtml(pretty(body.example))}</pre></div>
  `;
}

function pretty(value) {
  if (value == null) return "";
  if (typeof value === "string") {
    try {
      return JSON.stringify(JSON.parse(value), null, 2);
    } catch {
      return value;
    }
  }
  return JSON.stringify(value, null, 2);
}

function renderEndpoint(endpoint) {
  if (!endpoint) return `<p class="hint">从左侧选择一个接口。</p>`;
  const params = (endpoint.parameters || []).map(
    (param) => `<tr>
      <td>${escapeHtml(param.name)}</td>
      <td>${escapeHtml(param.in || "")}</td>
      <td>${escapeHtml(param.type || "")}</td>
      <td class="${param.required ? "req" : ""}">${param.required ? "是" : "否"}</td>
      <td>${escapeHtml(param.description || param.example || "")}</td>
    </tr>`
  );
  const headers = (endpoint.headers || []).map(
    (header) => `<tr>
      <td>${escapeHtml(header.name)}</td>
      <td>${escapeHtml(header.value || "")}</td>
      <td class="${header.required ? "req" : ""}">${header.required ? "是" : "否"}</td>
      <td>${escapeHtml(header.description || "")}</td>
    </tr>`
  );
  const grpc = endpoint.grpc
    ? `<div class="section"><h3>gRPC</h3>
        <p class="hint">${escapeHtml(endpoint.grpc.packageName || "")}.${escapeHtml(endpoint.grpc.service || "")} / ${escapeHtml(endpoint.grpc.method || "")} · ${escapeHtml(endpoint.grpc.streaming || "")}</p>
      </div>`
    : "";

  return `
    <h2>${escapeHtml(endpoint.name || endpoint.path)}</h2>
    <div class="pathline">${badge(endpoint)}<code>${escapeHtml(endpoint.path)}</code></div>
    <p class="desc">${escapeHtml(endpoint.description || "暂无说明")}</p>
    ${grpc}
    <div class="section"><h3>请求参数</h3>${renderTable(["名称", "位置", "类型", "必填", "说明"], params)}</div>
    <div class="section"><h3>请求头</h3>${renderTable(["名称", "值", "必填", "说明"], headers)}</div>
    <div class="section"><h3>请求体${endpoint.contentType ? ` · ${escapeHtml(endpoint.contentType)}` : ""}</h3>${renderFields(endpoint.requestBody)}</div>
    <div class="section"><h3>响应</h3>${renderFields(endpoint.responseBody)}</div>
  `;
}

function renderDocs(catalog) {
  const state = { query: "", selectedId: catalog.endpoints[0]?.id ?? null };

  const paint = () => {
    const query = state.query.trim().toLowerCase();
    const visible = catalog.endpoints.filter((endpoint) => matches(endpoint, query));
    const groups = groupEndpoints(visible);
    const selected = catalog.endpoints.find((endpoint) => endpoint.id === state.selectedId) || visible[0] || null;
    if (selected) state.selectedId = selected.id;

    const tree = [...groups.entries()]
      .map(([folder, endpoints]) => {
        const items = endpoints
          .map(
            (endpoint) => `
            <button class="item ${endpoint.id === state.selectedId ? "active" : ""}" data-id="${escapeHtml(endpoint.id)}">
              ${badge(endpoint)}
              <span class="name">${escapeHtml(endpoint.name || endpoint.path)}</span>
            </button>`
          )
          .join("");
        return `<div class="folder">${escapeHtml(folder)}</div>${items}`;
      })
      .join("");

    app.innerHTML = `
      <header class="topbar">
        <div class="brand">EasyApi Docs <span>${escapeHtml(catalog.project.name)}</span></div>
        <a href="/">全部项目</a>
      </header>
      <div class="docs">
        <aside class="sidebar">
          <div class="sidebar-head">
            <h1>${escapeHtml(catalog.project.name)}</h1>
            <p>${catalog.endpoints.length} 个接口 · ${escapeHtml(catalog.project.publishedAt || "")}</p>
          </div>
          <input class="search" id="search" placeholder="搜索路径、名称、方法" value="${escapeHtml(state.query)}" />
          <div class="tree">${tree || `<p class="hint" style="padding:12px">没有匹配的接口</p>`}</div>
        </aside>
        <section class="detail">${renderEndpoint(selected)}</section>
      </div>
    `;

    const search = document.getElementById("search");
    search.addEventListener("input", (event) => {
      state.query = event.target.value;
      const cursor = event.target.selectionStart;
      paint();
      const next = document.getElementById("search");
      next.focus();
      next.setSelectionRange(cursor, cursor);
    });
    app.querySelectorAll(".item").forEach((button) => {
      button.addEventListener("click", () => {
        state.selectedId = button.dataset.id;
        paint();
      });
    });
  };

  paint();
}

async function boot() {
  const match = location.pathname.match(/^\/p\/([^/]+)$/);
  try {
    if (!match) {
      const data = await loadJson("/api/v1/projects");
      renderHome(data.projects || []);
      return;
    }
    const catalog = await loadJson(`/api/v1/projects/${encodeURIComponent(decodeURIComponent(match[1]))}`);
    document.title = `${catalog.project.name} · EasyApi Docs`;
    renderDocs(catalog);
  } catch (error) {
    app.innerHTML = `<main class="home"><div class="empty">${escapeHtml(error.message)}</div></main>`;
  }
}

boot();
