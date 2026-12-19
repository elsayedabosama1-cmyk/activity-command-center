# PERSONAL RADAR — Product & Technical Specification

## Objective
Build a private, Arabic-first monitoring workspace inside Activity Command Center. It tracks user-defined topics, collects items from configured sources, clusters duplicate coverage, detects meaningful updates, issues explainable alerts, and prepares a daily digest.

## Product principles
- Private, single-owner by default; reuse the existing application's authentication and authorization. Do not create a second login flow.
- Monitoring is read-only. It never grants publishing permission and never publishes content.
- No fabricated live counts, source status, alerts, or summaries. Show connection and last-success timestamps from real execution data only.
- Every item retains its source URL, publisher, publication time, retrieval time, and processing status.
- Arabic RTL interface, responsive on mobile and desktop.
- Fail safely when a source is unavailable; preserve prior collected records and show the error.

## Core modules
1. Topics: create, edit, pause, archive; keywords, exact phrases, excluded terms, language, region, priority, and source selection.
2. Sources: RSS/Atom feeds and approved public APIs first; per-source enable/disable, health, last fetch, and error details. Do not scrape restricted sites or bypass paywalls/login.
3. Inbox: chronological feed, topic filters, source filters, unread/saved states, search, and original-source links.
4. Story clusters: group likely duplicate reports into one story with a lead item and all source links. Preserve distinct reporting and conflicting claims rather than collapsing them into a single asserted fact.
5. Development tracking: attach later reports to an existing story when they add a new fact, official statement, decision, figure, denial, or material change. Keep a timestamped event timeline.
6. Importance alerts: configurable priority and transparent reasons (topic match, source reliability, novelty, official confirmation, reach/impact signals when available). Distinguish urgent alerts from routine updates.
7. Daily digest: Arabic summary by topic, top developments, what changed since the previous digest, source list, and unresolved/conflicting claims. Every summary statement links to supporting sources.
8. Settings and audit: polling cadence, digest time/time zone, alert thresholds, source health, and processing history.

## Collection and processing pipeline
1. Scheduler triggers source polling at a configurable interval.
2. Fetch only supported public feeds/APIs with timeouts, rate limits, and conditional requests where supported.
3. Normalize title, excerpt, canonical URL, publisher, timestamps, language, and topic matches.
4. Deduplicate exact canonical URLs and normalized content hashes; then cluster near-duplicates using title/content similarity. Keep cluster membership reversible.
5. Detect updates by comparing new items with existing clusters and extracting changed claims/entities/numbers where possible.
6. Score importance using explainable rules. AI classification/summarization is an assistive layer, not a source of facts.
7. Store source evidence and processing outcomes; update inbox, alerts, and digest.

## Data entities
- Topic: id, name, keywords, excluded_terms, language, region, priority, enabled, created_at, updated_at.
- Source: id, name, type, feed_url, enabled, trust_level, last_checked_at, last_success_at, last_error.
- NewsItem: id, source_id, title, excerpt, canonical_url, published_at, fetched_at, content_hash, language, topic_ids, status.
- StoryCluster: id, lead_item_id, topic_ids, first_seen_at, last_updated_at, importance_score, status.
- StoryEvent: id, cluster_id, item_id, event_type, summary, occurred_at, evidence_urls.
- Alert: id, cluster_id, severity, reason_codes, created_at, read_at, delivery_status.
- Digest: id, period_start, period_end, generated_at, content, evidence_item_ids.

## MVP acceptance criteria
- User can create and manage topics and add supported feed/API sources.
- Collector records real fetch timestamps and visible source errors.
- Inbox shows real collected items with working original links.
- Exact duplicates are suppressed; near-duplicate clustering is reviewable and reversible.
- Material updates are distinguished from repeated coverage.
- Alerts show why an item was flagged and link to evidence.
- Daily digest can be generated on demand and scheduled after scheduler/storage are connected.
- Empty or disconnected states are explicit; no demo metrics are presented as live data.
- Automated tests cover normalization, URL deduplication, clustering thresholds, update detection, alert scoring, and digest evidence links.

## Delivery sequence
Phase 1: inspect current application and hosting constraints; map existing news-intelligence placeholder and storage/auth patterns.
Phase 2: implement topic/source management and a working RSS/Atom collection path.
Phase 3: implement normalization, deduplication, clusters, and development timelines.
Phase 4: implement explainable alerts and evidence-linked daily digest.
Phase 5: verify mobile UX, security, scheduler behavior, failure recovery, and end-to-end tests.

## Explicitly out of scope for MVP
- Automatic publishing or posting to any social account.
- Unverified predictions presented as facts.
- Restricted scraping, paywall bypass, or credential harvesting.
- External alert delivery (email/Telegram/WhatsApp) until the user explicitly chooses and connects a channel.
