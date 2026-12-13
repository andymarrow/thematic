#!/usr/bin/env bash
# Runs collect.sql twice on a fresh database, then the tests. Needs a Postgres 15+ server.
#   PGHOST=/path/to/socket PGPORT=5499 PGUSER=postgres supabase/test/run.sh
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
db=floofs_test
export PGOPTIONS="-c client_min_messages=warning"
psql -qX -d postgres -c "drop database if exists $db" -c "create database $db" >/dev/null
q() { psql -qX -v ON_ERROR_STOP=1 -d "$db" "$@"; }
q -f "$here/stub.sql" >/dev/null
q -f "$here/../collect.sql" >/dev/null
q -f "$here/../collect.sql" >/dev/null   # running it again must be harmless
for f in "$here"/../battle.sql; do [ -f "$f" ] && { q -f "$f" >/dev/null; q -f "$f" >/dev/null; }; done
q -o /dev/null -f "$here/test.sql"
echo "all tests passed"
