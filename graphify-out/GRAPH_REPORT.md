# Graph Report - ShadowToolsProject  (2026-12-27)

## Corpus Check
- Corpus is ~23,844 words - fits in a single context window. You may not need a graph.

## Summary
- 217 nodes · 535 edges · 14 communities (3 shown, 11 thin omitted)
- Extraction: 99% EXTRACTED · 1% INFERRED · 0% AMBIGUOUS · INFERRED: 5 edges (avg confidence: 0.81)
- Token cost: 90,321 input · 0 output

## Community Hubs (Navigation)
- BTCH Fallback Downloader (ShadowApi)
- Frontend App Controller (app.js)
- AM Premium UI Flow
- Anti-Clone Integrity Checks
- AM Premium Session API
- WebView Security Config
- JS-Native Bridge
- Download Listener & Query Parsing

## God Nodes (most connected - your core abstractions)
1. `ShadowApi` - 60 edges
2. `MainActivity` - 16 edges
3. `escapeHtml()` - 10 edges
4. `selectTool()` - 10 edges
5. `renderPlaylistResult()` - 8 edges
6. `Shadow Tools App Shell (index.html)` - 8 edges
7. `AM Premium Card (.amprem-card)` - 8 edges
8. `renderComposerOptions()` - 7 edges
9. `updateInputHints()` - 7 edges
10. `renderResult()` - 7 edges

## Surprising Connections (you probably didn't know these)
- `renderHistory()` --calls--> `getTool()`  [EXTRACTED]
  app/src/main/assets/www/js/app.js → app/src/main/assets/www/js/tools.js
- `renderComposerOptions()` --calls--> `detectPlatformClient()`  [EXTRACTED]
  app/src/main/assets/www/js/app.js → app/src/main/assets/www/js/tools.js
- `updateInputHints()` --calls--> `detectPlatformClient()`  [EXTRACTED]
  app/src/main/assets/www/js/app.js → app/src/main/assets/www/js/tools.js
- `updateInputHints()` --calls--> `getTool()`  [EXTRACTED]
  app/src/main/assets/www/js/app.js → app/src/main/assets/www/js/tools.js
- `selectTool()` --calls--> `getTool()`  [EXTRACTED]
  app/src/main/assets/www/js/app.js → app/src/main/assets/www/js/tools.js

## Import Cycles
- None detected.

## Hyperedges (group relationships)
- **AM Premium 2-Step Claim Flow** — app_src_main_assets_www_index_amprem_steps, app_src_main_assets_www_index_amprem_timer_box, app_src_main_assets_www_index_amprem_form_link, app_src_main_assets_www_index_amprem_form_claim, app_src_main_assets_www_index_amprem_feedback [INFERRED 0.85]
- **Downloader Composer Flow** — app_src_main_assets_www_index_download_form, app_src_main_assets_www_index_media_input, app_src_main_assets_www_index_detect_bar, app_src_main_assets_www_index_result_area, app_src_main_assets_www_index_empty_state [INFERRED 0.85]

## Communities (14 total, 11 thin omitted)

### Community 1 - "Frontend App Controller (app.js)"
Cohesion: 0.12
Nodes (37): applyTheme(), bindCommonResultActions(), checkAmpremSession(), closeMobileSidebar(), copyText(), el, escapeHtml(), initTheme() (+29 more)

### Community 2 - "AM Premium UI Flow"
Cohesion: 0.07
Nodes (30): AM Premium Card (.amprem-card), AM Premium Feedback Banner (#amprem-feedback), Claim Verification Form (#amprem-form-claim, Step 2), Magic Link Request Form (#amprem-form-link, Step 1), 2-Step Mode Toggle (#amprem-mode-guided), Quick Mode Toggle (#amprem-mode-quick), AM Premium Stepper (#amprem-steps, Steps 1-2), Countdown Timer Box (#amprem-timer-box, 5-min limit) (+22 more)

### Community 6 - "AM Premium Session API"
Cohesion: 0.30
Nodes (3): AmPremSession, ApiResponse, HttpResult

## Knowledge Gaps
- **16 isolated node(s):** `Mobile Menu Toggle Button (#btn-menu-toggle)`, `Sidebar Backdrop (#sidebar-backdrop)`, `Sidebar Nav List (#sidebar-nav, populated by app.js)`, `Theme Toggle Button (#btn-theme-toggle)`, `Media URL/Keyword Input (#media-input)` (+11 more)
  These have ≤1 connection - possible missing edges. (Counts symbols only; 65 node(s) total have ≤1 connection when file, concept and rationale nodes are included.)
- **11 thin communities (<3 nodes) omitted from report** — run `graphify query` to explore isolated nodes.

## Suggested Questions
_Questions this graph is uniquely positioned to answer:_

- **Why does `ShadowApi` connect `BTCH Fallback Downloader (ShadowApi)` to `Per-Platform Fetch Methods`, `AM Premium Session API`, `Download Listener & Query Parsing`?**
  _High betweenness centrality (0.121) - this node is a cross-community bridge._
- **What connects `Mobile Menu Toggle Button (#btn-menu-toggle)`, `Sidebar Backdrop (#sidebar-backdrop)`, `Sidebar Nav List (#sidebar-nav, populated by app.js)` to the rest of the system?**
  _16 weakly-connected nodes found - possible missing edges._
- **Should `Frontend App Controller (app.js)` be split into smaller, more focused modules?**
  _Cohesion score 0.12073170731707317 - nodes in this community are weakly interconnected._
- **Why does `MainActivity` connect `Anti-Clone Integrity Checks` to `MainActivity Core & WebView Host`, `WebView Security Config`, `JS-Native Bridge`?**
  _High betweenness centrality (0.060) - this node is a cross-community bridge._
- **Should `AM Premium UI Flow` be split into smaller, more focused modules?**
  _Cohesion score 0.0735632183908046 - nodes in this community are weakly interconnected._
- **Should `MainActivity Core & WebView Host` be split into smaller, more focused modules?**
  _Cohesion score 0.08 - nodes in this community are weakly interconnected._
- **Should `Per-Platform Fetch Methods` be split into smaller, more focused modules?**
  _Cohesion score 0.09090909090909091 - nodes in this community are weakly interconnected._