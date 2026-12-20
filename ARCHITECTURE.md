# Scaling to five million records per tenant

Use PostgreSQL for durable consent, transactional publication and indexed lookup by tenant and golden ID. A single primary limits write throughput. Index maintenance and snapshot replacement amplify writes. Replace full rewrites with versioned, incremental updates and benchmark p95 against the 200 ms target under simultaneous ingestion.

Schedule the 120 feeds backwards from 08:30 America/New_York. At 50 rows per page and five requests per second, a shared quota needs at least 5 hours 33 minutes for five million rows. Confirm quota scope and prefer source watermarks plus overlap for late arrivals. Reserve capacity for consent and claims. Reconcile periodically against full exports.

Queue tenant, feed, version and page references to encrypted staging objects. Apply per-source rate limits. Bound worker concurrency by database capacity and slow producers when queue age or pool saturation rises. Honor Retry-After on 429. Retry transient failures with capped exponential backoff and jitter. Quarantine permanent errors for controlled replay.

Persist tenant-scoped event fingerprints under unique constraints before acknowledging messages. Recompute only affected identities, preserving consent suppressions across versions. Fence concurrent runs with a generation number. Publish a version pointer transactionally after page completeness and claims checks. Keep the previous snapshot readable with its age and block outreach when stale.

Index manager, eligibility and rank for keyset pagination. Monitor lag, suppression counts, unmatched claims, merge rates and lookup latency. Alert before the morning deadline. Avoid continuous streaming costs until freshness measurements justify them.
