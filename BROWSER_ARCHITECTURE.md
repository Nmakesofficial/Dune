# Headless AI Internet Search & Research Engine

This document describes the architecture of Dune's headless AI internet search and web research engine (`com.example.browser.*`). There is no user-facing browser UI, WebView overlay, tab bar, or reader screen — the engine exists purely so the AI can autonomously search the web in any language whenever a prompt needs live information.

## Package Structure
- `browser/models/`
  - `SearchResult.kt`: Structured search result and per-provider outcome models.
  - `WebPage.kt`: Extracted page metadata, headings/paragraphs/lists/quotes blocks, and pagination link.
  - `WebSource.kt`: Grounded citation record persisted with chat messages.
  - `ResearchResult.kt`: `ResearchDepth` (`QUICK`, `STANDARD`, `DEEP`), `BrowserActivityStage`, `EvidenceItem`, `SourceComparisonNote`, and `ResearchResult`.
- `browser/fetch/`
  - `RedirectValidator.kt`: Reuses `AiBrowserSecurityGuard` and `OutboundUrlGuard` to block unsafe schemes, private/loopback/metadata IPs, embedded credentials, dangerous downloads, and unsafe redirects, plus OkHttp `Dns` pinning to mitigate DNS rebinding.
  - `PageFetcher.kt`: Cancellation-aware OkHttp client with connect/read/call timeouts, streamed response-size caps, MIME filtering, optional `robots.txt` check, and no cookies/auth tokens sent.
  - `MetadataExtractor.kt`: Jsoup metadata extractor (title, canonical URL, site, description, author, publication/modified date, language).
  - `ContentExtractor.kt`: Jsoup main-article extractor stripping nav/ads/scripts/styles/footer/forms, detecting `rel="next"` pagination, and framing untrusted content via `AiBrowserSecurityGuard.wrapUntrustedWebContent`.
- `browser/cache/`
  - `BrowserCacheStore.kt`: Local SQLite store (`SQLiteOpenHelper`) for bounded page caching (20 min TTL) and `robots.txt` caching (6 hr TTL), cleared on sign-out/account switch.
- `browser/search/`
  - `SearchLanguage.kt`: Language normalization, script-based auto-detection (`ar`, `ja`, `ko`, `zh`, `ru`, `hi`, `el`, `he`, `th`, fallback `en`), `Accept-Language` headers, DuckDuckGo regions, and Google News RSS locales across 15+ languages with global fallback (`wt-wt`).
  - `SearchProvider.kt`: Independent search provider interface accepting `languageCode`.
  - `DuckDuckGoProvider.kt`: OkHttp + Jsoup parser for DuckDuckGo HTML/Lite with `uddg` unwrap and CAPTCHA/bot challenge reporting.
  - `RssProvider.kt`: OkHttp + Jsoup XML parser for RSS 2.0 and Atom feeds (including localized public news RSS search).
  - `WikipediaProvider.kt`: Multilingual MediaWiki JSON search API (`https://<lang>.wikipedia.org`).
  - `SearchCoordinator.kt`: Multi-provider fallback, failure reporting, URL deduplication, and optional `TinyFishSearchService` proxy support when explicitly configured.
- `browser/research/`
  - `QueryPlanner.kt`: Query understanding, alternate query planning, time-sensitivity detection, depth limits.
  - `SourceRanker.kt`: Relevance, authority/diversity ranking, and deduplication.
  - `EvidenceCollector.kt`: Key-point extraction and cross-source comparison (outdated dates, differing numeric claims, limited evidence).
  - `CitationBuilder.kt`: Grounded `WebSource` creation and structured `<untrusted_web_content>` AI context blocks.
  - `ResearchAgent.kt`: Full staged pipeline with bounded concurrency, configurable time/page/size limits, live `BrowserActivityState` callbacks, and coroutine cancellation.
- `browser/`
  - `BrowserController.kt`: Headless engine owner creating per-turn `BrowserTool` instances and clearing cached session data.
  - `BrowserTool.kt`: Exposes `web_search`, `open_url`, `read_page`, `research_topic`, and `get_page_metadata` as Gemini `FunctionDeclaration`s (with optional `language` parameter) using `GeminiAiService.runChatWithTools`.
- `browser/ui/`
  - `BrowserChatComponents.kt`: Lightweight inline `BrowserActivityIndicator` (with Cancel) shown while the AI searches, and compact clickable `WebSourcesStrip` beneath AI replies.

## AI Tool-Calling Integration
- `GeminiChatReplyRepository` (`ReplyMode.CHAT`) combines `BrowserTool.declarations` with `ColabMcpAgentContext.declarations` (when active) inside `GeminiAiService.runChatWithTools(...)`.
- The AI autonomously decides in any language whether a prompt needs live internet search (e.g., latest updates, news, releases, prices) even if the user does not explicitly say "search", skips searching for timeless requests, and replies in the user's language.
- Fetched content is wrapped as untrusted data and verified `WebSource` citations are attached to `ReplyResult.webSources` / `ChatMessage.webSources`.
- Tapping a citation chip or inline link validates HTTPS via `AiBrowserSecurityGuard.validateNavigationUrl(...)` and opens directly in the system browser.

## Dependencies Added
- `com.squareup.okhttp3:okhttp:4.12.0` (matches existing `mockwebserver:4.12.0`)
- `org.jsoup:jsoup:1.18.3`
