# Activity Command Center

A private, owner-only dashboard, published as a hosted File at
https://files.instinct.com/0p2pgk4888kn (generation 12). It is the owner's one
working picture of his own projects: what is open, what is late, what was
decided, and what the next action is.

## What the code does

- `src/App.tsx` - the whole UI in one component tree: overview KPIs, projects,
  per-project mind maps, tasks, videos, accounts, standing instructions, the
  activity log, an intelligence view, files, a daily audit and settings.
- `src/engine.ts` - pure functions over the stored records: KPIs, integrity
  checks, overdue detection, search, CSV export, and the local operation log
  that records edits made in the browser.
- `src/data.ts` - the data snapshot, generated from the owner's real records on
  2026-12-04T23:01:35Z (projects, requests, tasks, instructions, videos,
  accounts, files, events). Its own header says to regenerate it rather than
  hand-edit it.
- `src/MindMap.tsx`, `src/style.css`, `src/main.tsx` - the mind-map view, styles
  and the entry point.

## State

- Source recovered on 8 December 2026 by restoring the published revision of the
  File (generation 12). That is the same revision that serves the live page
  today. There is no earlier git history: this is the first commit.
- Edits made in the app never reach this repository. They are kept in the
  browser's local storage under `acc-ops.v1` and applied over `data.ts` when the
  page loads.
- **It will not build or run on its own.** The code imports `@instinct/files`
  (`FileRouter`, `useLocalState`, `CopyButton`), the host's component library,
  which is not a public package, and the File's source has no `package.json`,
  lockfile or build config. Nothing was invented to fill that gap.
- Not included: a rendered copy of the page, and the File's own data records.
