# Copper Basin | Golden records

Java 17, Spring Boot, JDBC and PostgreSQL. Only the five supplied synthetic exports are included. No live vendor access or messaging.

## Quick start
Run from the repository root with Java 17+, Maven 3.9 and Docker. Use a fresh local test database.

```sh
export API_KEY=$(openssl rand -hex 24)
export DB_PASSWORD=$(openssl rand -hex 24)
docker run -d --name basin-db -e POSTGRES_USER=basin -e POSTGRES_DB=basin -e POSTGRES_PASSWORD="$DB_PASSWORD" -p 127.0.0.1:5432:5432 -v basin-data:/var/lib/postgresql/data postgres:16
mvn clean package
java -jar target/basin-1.jar
```

Alternatively point DB_URL (JDBC), DB_USER and DB_PASSWORD at a dedicated database. Docker build runs tests. Render Blueprint provisions free Postgres and a web service with a generated API_KEY. Keep credentials out of Git. Set SECOND_KEY to enable an empty isolated test tenant. Run mvn test with no database for H2 integration and fixture tests.

Open / and enter API_KEY for aggregate status. /health checks the process and /ready checks DB connectivity. First boot loads fixtures if empty. For the deployed demo set BASE to the HTTPS origin and use the separately provided key.

```sh
BASE=${BASE:-http://localhost:8080}
api() { curl -fsS "$BASE/api/$1" -H "Authorization: Bearer $API_KEY" -H 'Content-Type: application/json' -d "$2"; }
api ingest '{}'
api search '{"name":"Prewitt","offset":0}'
api priority '{"manager":"Farouk S."}'
# Copy an id from search into the JSON below
api lookup '{"id":"REPLACE_WITH_ID"}'
curl -fsS -H "Authorization: Bearer $API_KEY" "$BASE/api/status"
```

Search is case-insensitive full-name substring matching. Search and priority pages accept a zero-based offset, up to 50 results. IDs and filters travel in request bodies. Credentials determine tenant. The secondary tenant cannot load Copper Basin exports. Logs contain aggregate counts only for successful ingestion.

## Acceptance checks

Replay the batch twice. Expect 115 source rows, 112 golden records, eight claims and four closed gaps. Only run time changes. See MergeTest for individual file replay in reversed order. Two people lose their final gap. The 29,000 population describes the full ACO, not this extract.

* Three pages form one snapshot with a terminal null next_page. Identical pages and exact rows collapse. Conflicting pages abort. A transaction replaces one tenant's snapshot instead of updating individual rows. This keeps replay simple at fixture scale but rewrites unchanged data.
* All member keys differ. Birth year alone or with phone is insufficient. Match normalized surname, birth year, phone and first name using explicit Pat/Patricia, Paco/Francisco and Bob/Robert aliases. This can miss other variants. Weak identifiers remain separate and ineligible. Preserve source keys for matching claims.
* Latest logged contact wins, falling back to update time. Missing times sort first in ascending order. For equal timestamps choose greatest SHA-256 of serialized row as a reproducible tie-break for these files. Pat has conflicting managers. Paco has conflicting gaps, so union tied gaps. Any opt-out or deceased status suppresses contact. Require all matching sources to allow phone. Unknown consent blocks outreach.
* Close only matching closes_gap codes with service dates after Dec 10. Other claims have no effect. Rank active, phone-eligible members with gaps and no wrong-number outcome by descending risk then gap count, oldest contact first (null first), then stable ID. Pending enrollment is held for verification. These ranking and eligibility choices are assumptions.
* The historical export is stale. Priority returns an empty live worklist plus readOnlyPreview IDs for evaluating ordering. Snapshot age uses New York calendar days and an 08:30 refresh deadline. Failed refreshes retain the previous data and block outreach. Replaying old files cannot make them fresh.

## Cuts
Fixed-file replay only. No live scheduler, outcome capture (owned downstream), UI worklist, manual review queue, metrics, dead-letter replay, audit history or streaming. Single application writer. Search scans a tenant in memory. No load test at production scale. Production would need stronger per-user authorization, retention controls and verification of source contracts. Never load real data here.
