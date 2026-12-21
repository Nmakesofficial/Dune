package com.example.data

import com.example.model.DevAgentProject
import com.example.model.DevFileItem
import com.example.model.GeneratedFileAttachment
import java.util.Locale
import java.util.UUID

/**
 * Generates a complete, deployable Website + built-in Streamable HTTP MCP Server project
 * (Cloudflare Worker + static frontend + KV state + Bearer token verification).
 *
 * Once deployed, paste the resulting `https://<worker>.workers.dev/mcp` endpoint and token
 * into Dune's AI Task Hub to manage site headlines, sections, and pages directly from chat.
 */
object WebsiteMcpTemplateBuilder {

    fun buildProject(
        siteNameRaw: String,
        siteGoalRaw: String,
        isArabic: Boolean
    ): Pair<DevAgentProject, List<GeneratedFileAttachment>> {
        val siteName = siteNameRaw.trim().ifBlank { if (isArabic) "موقعي الجديد" else "My Dune Site" }.take(60)
        val siteGoal = siteGoalRaw.trim().ifBlank {
            if (isArabic) "موقع حديث يدعم الإدارة المباشرة عبر خادم MCP." else "Modern site managed directly through a built-in MCP server."
        }.take(240)
        val slug = siteName.lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
            .ifBlank { "dune-mcp-site" }
            .take(36)
        val escapedName = escapeHtml(siteName)
        val escapedGoal = escapeHtml(siteGoal)

        val workerJs = buildWorkerJs(siteName, siteGoal)
        val indexHtml = buildIndexHtml(escapedName, escapedGoal, isArabic)
        val stylesCss = buildStylesCss()
        val appJs = buildAppJs()
        val wranglerToml = buildWranglerToml(slug)
        val readmeMd = buildReadme(siteName, slug, isArabic)

        val files = listOf(
            DevFileItem("src/worker.js", "js", workerJs),
            DevFileItem("public/index.html", "html", indexHtml),
            DevFileItem("public/styles.css", "css", stylesCss),
            DevFileItem("public/app.js", "js", appJs),
            DevFileItem("wrangler.toml", "toml", wranglerToml),
            DevFileItem("README.md", "md", readmeMd)
        )

        val projectId = "web_mcp_${UUID.randomUUID().toString().take(8)}"
        val totalBytes = files.sumOf { it.content.toByteArray(Charsets.UTF_8).size }
        val sizeLabel = "${(totalBytes / 1024).coerceAtLeast(1)} KB"
        val entries = files.associate { it.path to it.content }

        val project = DevAgentProject(
            id = projectId,
            projectName = siteName,
            stackLabel = "Website + MCP Worker",
            summary = if (isArabic) {
                "تم إنشاء مشروع موقع **$siteName** مع خادم MCP مدمج (`/mcp`) يتيح للذكاء الاصطناعي قراءة وتعديل العنوان والأقسام والصفحات مباشرة عبر Bearer Token."
            } else {
                "Scaffolded **$siteName** with a built-in Streamable HTTP MCP server (`/mcp`) so Dune can inspect and update your hero, sections, and pages directly."
            },
            progressPercent = 100,
            completedSteps = 6,
            totalSteps = 6,
            activeStage = if (isArabic) "جاهز للنشر والربط عبر MCP" else "Ready to deploy & connect via MCP",
            cliCommand = "npx wrangler secret put MCP_AUTH_TOKEN && npx wrangler deploy",
            apiSnippet = "POST https://$slug.<your-subdomain>.workers.dev/mcp  (Authorization: Bearer <token>)",
            promptNote = siteGoal,
            files = files,
            selectedFilePath = "src/worker.js",
            runLogs = listOf(
                "[builder] Generated src/worker.js with 6 MCP tools (constant-time Bearer auth)",
                "[builder] Generated responsive public/index.html, styles.css, app.js (safe textContent rendering)",
                "[builder] Generated wrangler.toml & README.md deploy guide"
            ),
            editSteps = if (isArabic) {
                listOf(
                    "بناء خادم MCP المدمج (`src/worker.js`)",
                    "إضافة واجهة الموقع (`public/index.html`)",
                    "إعداد تنسيق CSS وربط البيانات (`public/app.js`)",
                    "إضافة إعدادات النشر (`wrangler.toml` و `README.md`)"
                )
            } else {
                listOf(
                    "Scaffolded MCP server (`src/worker.js`)",
                    "Built responsive site markup (`public/index.html`)",
                    "Added CSS theme & safe DOM loader (`public/app.js`)",
                    "Generated deploy config (`wrangler.toml` & `README.md`)"
                )
            },
            touchedFilePaths = files.map { it.path },
            isArabic = isArabic
        )

        val zipAttachment = GeneratedFileAttachment(
            id = "${projectId}_zip",
            fileName = "$slug-mcp-site.zip",
            extension = "zip",
            mimeType = "application/zip",
            sizeLabel = sizeLabel,
            badgeLabel = "ZIP",
            isZipArchive = true,
            zipEntries = entries
        )

        return project to listOf(zipAttachment)
    }

    private fun escapeHtml(value: String): String =
        value
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&#39;")

    private fun escapeJsString(value: String): String =
        value
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", "\\n")
            .replace("\r", "")

    private fun buildWorkerJs(siteName: String, siteGoal: String): String = """
        // Cloudflare Worker: Website + Built-in MCP Server (Streamable HTTP JSON-RPC 2.0)
        // Set secret before deploy: npx wrangler secret put MCP_AUTH_TOKEN
        const DEFAULT_STATE = {
          siteName: "${escapeJsString(siteName)}",
          heroTitle: "${escapeJsString(siteName)}",
          heroSubtitle: "${escapeJsString(siteGoal)}",
          ctaLabel: "Get Started",
          sections: [
            { id: "about", title: "About", body: "Managed live by Dune AI through the built-in /mcp endpoint." },
            { id: "features", title: "Capabilities", body: "Update headlines, publish sections, and add pages anytime." }
          ],
          pages: [
            { slug: "home", title: "Home", content: "Welcome to ${escapeJsString(siteName)}." }
          ],
          updatedAt: new Date().toISOString()
        };

        const MCP_TOOLS = [
          {
            name: "get_site_content",
            description: "Returns the full current site content, sections, and pages.",
            inputSchema: { type: "object", properties: {} }
          },
          {
            name: "update_hero",
            description: "Updates the website hero headline, subtitle, and primary CTA label.",
            inputSchema: {
              type: "object",
              properties: {
                title: { type: "string" },
                subtitle: { type: "string" },
                ctaLabel: { type: "string" }
              }
            }
          },
          {
            name: "upsert_section",
            description: "Adds or updates a content section on the landing page.",
            inputSchema: {
              type: "object",
              required: ["id", "title", "body"],
              properties: {
                id: { type: "string" },
                title: { type: "string" },
                body: { type: "string" }
              }
            }
          },
          {
            name: "list_pages",
            description: "Lists all published pages and their slugs.",
            inputSchema: { type: "object", properties: {} }
          },
          {
            name: "upsert_page",
            description: "Creates or updates a page by slug.",
            inputSchema: {
              type: "object",
              required: ["slug", "title", "content"],
              properties: {
                slug: { type: "string" },
                title: { type: "string" },
                content: { type: "string" }
              }
            }
          },
          {
            name: "get_site_status",
            description: "Returns health status, last update timestamp, and item counts.",
            inputSchema: { type: "object", properties: {} }
          }
        ];

        async function timingSafeEqual(a, b) {
          const enc = new TextEncoder();
          const bufA = await crypto.subtle.digest("SHA-256", enc.encode(a));
          const bufB = await crypto.subtle.digest("SHA-256", enc.encode(b));
          const viewA = new Uint8Array(bufA);
          const viewB = new Uint8Array(bufB);
          let diff = 0;
          for (let i = 0; i < viewA.length; i++) diff |= viewA[i] ^ viewB[i];
          return diff === 0;
        }

        async function isAuthorized(request, env) {
          const expected = env.MCP_AUTH_TOKEN;
          if (!expected || expected.length < 16) return false;
          const header = request.headers.get("Authorization") || "";
          if (!header.startsWith("Bearer ")) return false;
          const provided = header.slice(7).trim();
          return timingSafeEqual(provided, expected);
        }

        async function loadState(env) {
          if (env.SITE_KV) {
            const raw = await env.SITE_KV.get("site_state", "json");
            if (raw && typeof raw === "object") return raw;
          }
          return structuredClone(DEFAULT_STATE);
        }

        async function saveState(env, state) {
          state.updatedAt = new Date().toISOString();
          if (env.SITE_KV) {
            await env.SITE_KV.put("site_state", JSON.stringify(state));
          }
          return state;
        }

        function jsonResponse(obj, status = 200) {
          return new Response(JSON.stringify(obj), {
            status,
            headers: { "Content-Type": "application/json; charset=utf-8" }
          });
        }

        function mcpTextResult(id, text, isError = false) {
          return jsonResponse({
            jsonrpc: "2.0",
            id,
            result: {
              content: [{ type: "text", text }],
              isError
            }
          });
        }

        async function handleMcp(request, env) {
          if (!(await isAuthorized(request, env))) {
            return jsonResponse({ jsonrpc: "2.0", error: { code: -32001, message: "Unauthorized" } }, 401);
          }
          let body;
          try {
            body = await request.json();
          } catch {
            return jsonResponse({ jsonrpc: "2.0", error: { code: -32700, message: "Parse error" } }, 400);
          }
          const { id = null, method, params = {} } = body;

          if (method === "initialize") {
            return jsonResponse({
              jsonrpc: "2.0",
              id,
              result: {
                protocolVersion: "2024-11-05",
                capabilities: { tools: {} },
                serverInfo: { name: "${escapeJsString(siteName)} MCP", version: "1.0.0" }
              }
            });
          }
          if (method === "notifications/initialized") {
            return new Response(null, { status: 204 });
          }
          if (method === "tools/list") {
            return jsonResponse({ jsonrpc: "2.0", id, result: { tools: MCP_TOOLS } });
          }
          if (method === "tools/call") {
            const name = String(params.name || "");
            const args = params.arguments || {};
            const state = await loadState(env);

            switch (name) {
              case "get_site_content":
                return mcpTextResult(id, JSON.stringify(state, null, 2));
              case "update_hero": {
                if (typeof args.title === "string") state.heroTitle = args.title.slice(0, 120);
                if (typeof args.subtitle === "string") state.heroSubtitle = args.subtitle.slice(0, 400);
                if (typeof args.ctaLabel === "string") state.ctaLabel = args.ctaLabel.slice(0, 40);
                await saveState(env, state);
                return mcpTextResult(id, "Updated hero: " + state.heroTitle);
              }
              case "upsert_section": {
                const secId = String(args.id || "").trim().slice(0, 40);
                const title = String(args.title || "").trim().slice(0, 120);
                const bodyText = String(args.body || "").trim().slice(0, 2000);
                if (!secId || !title) return mcpTextResult(id, "id and title are required", true);
                const idx = state.sections.findIndex(s => s.id === secId);
                if (idx >= 0) state.sections[idx] = { id: secId, title, body: bodyText };
                else state.sections.push({ id: secId, title, body: bodyText });
                await saveState(env, state);
                return mcpTextResult(id, "Saved section '" + secId + "'.");
              }
              case "list_pages":
                return mcpTextResult(id, JSON.stringify(state.pages, null, 2));
              case "upsert_page": {
                const slug = String(args.slug || "").trim().toLowerCase().replace(/[^a-z0-9-]/g, "-").slice(0, 60);
                const title = String(args.title || "").trim().slice(0, 120);
                const content = String(args.content || "").trim().slice(0, 8000);
                if (!slug || !title) return mcpTextResult(id, "slug and title are required", true);
                const idx = state.pages.findIndex(p => p.slug === slug);
                if (idx >= 0) state.pages[idx] = { slug, title, content };
                else state.pages.push({ slug, title, content });
                await saveState(env, state);
                return mcpTextResult(id, "Saved page '/" + slug + "'.");
              }
              case "get_site_status":
                return mcpTextResult(id, JSON.stringify({
                  ok: true,
                  siteName: state.siteName,
                  sectionsCount: state.sections.length,
                  pagesCount: state.pages.length,
                  updatedAt: state.updatedAt
                }, null, 2));
              default:
                return mcpTextResult(id, "Unknown tool: " + name, true);
            }
          }
          return jsonResponse({ jsonrpc: "2.0", id, error: { code: -32601, message: "Method not found" } }, 404);
        }

        export default {
          async fetch(request, env) {
            const url = new URL(request.url);
            if (url.pathname === "/mcp" && request.method === "POST") {
              return handleMcp(request, env);
            }
            if (url.pathname === "/api/content" && request.method === "GET") {
              const state = await loadState(env);
              return jsonResponse(state);
            }
            if (env.ASSETS) {
              return env.ASSETS.fetch(request);
            }
            return new Response("Site asset binding missing", { status: 404 });
          }
        };
    """.trimIndent()

    private fun buildIndexHtml(escapedName: String, escapedGoal: String, isArabic: Boolean): String {
        val dir = if (isArabic) "rtl" else "ltr"
        val lang = if (isArabic) "ar" else "en"
        return """
            <!doctype html>
            <html lang="$lang" dir="$dir">
            <head>
              <meta charset="utf-8" />
              <meta name="viewport" content="width=device-width, initial-scale=1" />
              <title>$escapedName</title>
              <link rel="stylesheet" href="/styles.css" />
            </head>
            <body>
              <main class="shell">
                <header class="topbar">
                  <span class="brand" id="site-brand">$escapedName</span>
                  <span class="badge">MCP Live</span>
                </header>
                <section class="hero">
                  <h1 id="hero-title">$escapedName</h1>
                  <p id="hero-subtitle">$escapedGoal</p>
                  <button class="cta" id="hero-cta" type="button">${if (isArabic) "ابدأ الآن" else "Get Started"}</button>
                </section>
                <section class="grid" id="sections-grid"></section>
                <section class="pages" id="pages-list"></section>
              </main>
              <script src="/app.js" defer></script>
            </body>
            </html>
        """.trimIndent()
    }

    private fun buildStylesCss(): String = """
        :root { color-scheme: light dark; font-family: Inter, system-ui, sans-serif; }
        * { box-sizing: border-box; }
        body { margin: 0; background: #faf8f4; color: #161616; }
        .shell { max-width: 880px; margin: 0 auto; padding: 32px 20px 64px; }
        .topbar { display: flex; justify-content: space-between; align-items: center; margin-bottom: 48px; }
        .brand { font-weight: 700; font-size: 18px; }
        .badge { font-size: 12px; padding: 6px 12px; border-radius: 999px; background: #ecebe6; }
        .hero h1 { font-size: clamp(32px, 6vw, 52px); line-height: 1.08; margin: 0 0 14px; }
        .hero p { font-size: 18px; line-height: 1.55; color: #525258; max-width: 620px; }
        .cta { margin-top: 20px; padding: 12px 24px; border-radius: 999px; border: 0; background: #141416; color: #fff; font-weight: 600; cursor: pointer; }
        .grid { display: grid; gap: 16px; grid-template-columns: repeat(auto-fit, minmax(240px, 1fr)); margin-top: 44px; }
        .card { background: #fff; border: 1px solid #e5e5e8; border-radius: 20px; padding: 20px; }
        .card h3 { margin: 0 0 8px; }
        .card p { margin: 0; color: #525258; line-height: 1.5; }
        .pages { margin-top: 40px; display: grid; gap: 12px; }
        @media (prefers-color-scheme: dark) {
          body { background: #0d0d0f; color: #f5f5f7; }
          .badge { background: #222226; }
          .hero p, .card p { color: #b4b4bc; }
          .cta { background: #f5f5f7; color: #0e0e10; }
          .card { background: #17171a; border-color: #2b2b30; }
        }
    """.trimIndent()

    private fun buildAppJs(): String = """
        async function hydrateSite() {
          try {
            const res = await fetch("/api/content");
            if (!res.ok) return;
            const data = await res.json();
            const setText = (id, value) => {
              const el = document.getElementById(id);
              if (el && typeof value === "string") el.textContent = value;
            };
            setText("site-brand", data.siteName);
            setText("hero-title", data.heroTitle);
            setText("hero-subtitle", data.heroSubtitle);
            setText("hero-cta", data.ctaLabel);

            const grid = document.getElementById("sections-grid");
            if (grid && Array.isArray(data.sections)) {
              grid.replaceChildren();
              for (const sec of data.sections) {
                const card = document.createElement("article");
                card.className = "card";
                const h = document.createElement("h3");
                h.textContent = String(sec.title || "");
                const p = document.createElement("p");
                p.textContent = String(sec.body || "");
                card.append(h, p);
                grid.append(card);
              }
            }

            const pagesEl = document.getElementById("pages-list");
            if (pagesEl && Array.isArray(data.pages)) {
              pagesEl.replaceChildren();
              for (const page of data.pages) {
                const card = document.createElement("article");
                card.className = "card";
                const h = document.createElement("h3");
                h.textContent = String(page.title || page.slug || "");
                const p = document.createElement("p");
                p.textContent = String(page.content || "");
                card.append(h, p);
                pagesEl.append(card);
              }
            }
          } catch (err) {
            console.warn("Could not load live content:", err);
          }
        }
        hydrateSite();
    """.trimIndent()

    private fun buildWranglerToml(slug: String): String = """
        name = "$slug"
        main = "src/worker.js"
        compatibility_date = "2026-01-01"

        [assets]
        directory = "./public"
        binding = "ASSETS"

        # Optional KV binding for durable live edits from Dune AI:
        # Run: npx wrangler kv namespace create SITE_KV
        # [[kv_namespaces]]
        # binding = "SITE_KV"
        # id = "<your-kv-namespace-id>"
    """.trimIndent()

    private fun buildReadme(siteName: String, slug: String, isArabic: Boolean): String = if (isArabic) {
        """
        # $siteName — موقع مع خادم MCP مدمج

        ## خطوات النشر والربط مع Dune
        1. أنشئ رمز وصول قوي وخزّنه كسر في Cloudflare:
           `npx wrangler secret put MCP_AUTH_TOKEN`
        2. انشر الموقع مع خادم MCP:
           `npx wrangler deploy`
        3. افتح **مهمة AI (أيقونة الخبز) ← موقع MCP** في Dune، ثم الصق الرابط:
           `https://$slug.<your-subdomain>.workers.dev/mcp`
           ومعه نفس رمز Bearer Token لتعديل العنوان والأقسام والصفحات مباشرة من التطبيق.
        """.trimIndent()
    } else {
        """
        # $siteName — Website + Built-in MCP Server

        ## Deploy & Connect to Dune
        1. Generate a strong secret token (16+ chars) and store it on Cloudflare:
           `npx wrangler secret put MCP_AUTH_TOKEN`
        2. Deploy the site and its built-in `/mcp` endpoint:
           `npx wrangler deploy`
        3. Open **AI Task (bread icon) → Website MCP** inside Dune and connect:
           `https://$slug.<your-subdomain>.workers.dev/mcp`
           Paste your token for this session to manage headlines, sections, and pages directly from Dune.
        """.trimIndent()
    }
}
