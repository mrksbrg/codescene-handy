# CodeScene Handy

An Android app that shows CodeScene reports as mobile-friendly visualizations, using the hosted
**CodeScene MCP** server (`https://codescene.io/mcp`) as its backend.

## Screens

- **Projects**: the projects you can read, with analysis freshness.
- **Campaign** (opens first): uplift campaign progress toward a goal you set per project (scope: all code or one folder; target 9, 9.5 or 10). Lines left to uplift,
  a healthy-share ring, the 30-day pace and a projected finish date; milestones (hotspots, code, files, average);
  momentum chart with the goal line; files that crossed the line in the last 30 days; remaining work by folder;
  common blockers (files sharing one score, with the issue looked up via `review_analyzed_file`); CodeScene's uplift targets. Built from every file of the latest analysis (`explore_project_files`, all pages).
- **Overview**: animated Average and Hotspot Code Health gauges with benchmark ticks; trend chart with
  health bands, industry-average line and drag-to-scrub; health mix; a before/after slope chart of every
  frequently changed file; alerts; languages.
- **Hotspots**: squarified treemap grouped by folder (area = change frequency or LOC, color = Code Health,
  outlined = uplift target), tap for file details; top hotspots list with sparklines.
- **Refactor**: prioritized refactorings per hotspot, with complexity bars and Code Health issues.
- **PRs**: Code Health safeguard outcomes as a bubble timeline (up = healthier, size = files, color = outcome).

## Data

`data/ToolCaller` abstracts one MCP tool call returning the tool's JSON text.

- `FixtureToolCaller` (default, demo mode) serves recorded responses from `app/src/main/assets/fixtures/`
  for project `ImageMagick-uplift` (86619). These were captured from the CodeScene MCP and trimmed.
  The PR list is a 32-PR subset.
- `McpToolCaller` speaks MCP Streamable HTTP (JSON-RPC `initialize` + `tools/call`) to
  `https://codescene.io/mcp` with a bearer token. Not wired up yet: it needs OAuth (below).

Tools used: `list_projects`, `assess_project_code_health`, `get_code_health_trend`,
`explore_project_files`, `list_prioritized_refactorings`, `list_code_health_alerts`,
`get_pull_request_safeguard_outcomes`.

## Live data: OAuth

Sign-in is OAuth 2.1 with PKCE against `https://codescene.io` (scope `remote-mcp.read`, resource
`https://codescene.io/mcp`).

**Current prototype:** the app signs in as CodeScene's built-in public client `cs-remote-mcp`, the documented
client id for user-configured MCP clients. It accepts loopback redirects, so the app starts a one-shot HTTP
listener on `http://127.0.0.1:<random port>/callback` (`LoopbackReceiver`), opens the login in a Custom Tab,
exchanges the code, and keeps refreshed tokens in private SharedPreferences. The page served on the loopback sends
the user back to the app via `codescene-handy://oauth`.

**Before wider distribution:** use the app's own Client ID Metadata Document instead, so account admins can approve
and revoke it separately. It is in `docs/` (served by GitHub Pages at
`https://mrksbrg.github.io/codescene-handy/client.json`). CodeScene only accepts CIMD clients on an account's
allowlist (ADR-0006 in the CodeScene repo); an admin adds it with
`POST /api/account/config/mcp/clients` `{"clientId": "https://mrksbrg.github.io/codescene-handy/client.json"}`.
CIMD redirect URIs must be https or loopback; `docs/callback.html` is the https one.

## Build

Open in Android Studio, or:

```sh
./gradlew installDebug
```

Built with AGP 9.5.3, Gradle 9.9.3, Kotlin 2.4.10 and Compose BOM 2026.06.01 (compileSdk 36). Newer Compose
releases require compileSdk 37.
