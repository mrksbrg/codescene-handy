# CodeScene Handy

An Android app that shows CodeScene reports as mobile-friendly visualizations, using the hosted
**CodeScene MCP** server (`https://codescene.io/mcp`) as its backend.

## Screens

- **Projects**: the projects you can read, with analysis freshness.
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

Discovered from `https://codescene.io/.well-known/oauth-protected-resource/mcp`:

| | |
|---|---|
| Authorization server | `https://codescene.io` |
| Authorize / token | `/oauth2/auth`, `/oauth2/token` |
| Scope | `remote-mcp.read` |
| Client type | public client, PKCE S256, refresh tokens |
| Registration | **Client ID Metadata Document**: the `client_id` is an HTTPS URL serving the client's metadata JSON (no dynamic registration) |

The client metadata document lives in `docs/` and is served by GitHub Pages at
`https://mrksbrg.github.io/codescene-handy/client.json` (that URL is the `client_id`). It registers two
redirect URIs: `codescene-handy://oauth` and an HTTPS fallback, `docs/callback.html`, which forwards to the app.

The app signs in with a Custom Tab, exchanges the code at the token endpoint and keeps refreshed tokens in
private SharedPreferences. When signed in, `AppViewModel` uses `McpToolCaller` instead of `FixtureToolCaller`.

## Build

Open in Android Studio, or:

```sh
./gradlew installDebug
```

Built with AGP 9.5.3, Gradle 9.9.3, Kotlin 2.4.10 and Compose BOM 2026.06.01 (compileSdk 36). Newer Compose
releases require compileSdk 37.
