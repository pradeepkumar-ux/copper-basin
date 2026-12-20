CREATE TABLE IF NOT EXISTS runs (
 tenant varchar(80) primary key, snapshot date, completed timestamp with time zone,
 raw_count int, golden_count int, claim_count int, closed_count int, candidate_count int,
 failed boolean not null default false
);
CREATE TABLE IF NOT EXISTS golden (
 tenant varchar(80) not null, id varchar(64) not null, manager text not null,
 eligible boolean not null, payload text not null, primary key(tenant,id)
);
CREATE INDEX IF NOT EXISTS manager_lookup ON golden(tenant,manager,eligible);
