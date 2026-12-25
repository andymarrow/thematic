#!/usr/bin/env bash
# Runs collect.sql, battle.sql, extras.sql, notes_pics.sql, insights.sql, blog.sql, people.sql and gifts.sql twice on a fresh database, then the tests. Needs a Postgres 15+ server.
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
q -f "$here/../battle.sql" >/dev/null
q -f "$here/../collect.sql" >/dev/null   # both again, in order, as after an update
q -f "$here/../battle.sql" >/dev/null
q -f "$here/../extras.sql" >/dev/null
q -f "$here/../extras.sql" >/dev/null    # and again
q -f "$here/../notes_pics.sql" >/dev/null
q -f "$here/../notes_pics.sql" >/dev/null
q -f "$here/../insights.sql" >/dev/null
q -f "$here/../insights.sql" >/dev/null
q -f "$here/../blog.sql" >/dev/null
q -f "$here/../blog.sql" >/dev/null
q -f "$here/../people.sql" >/dev/null
q -f "$here/../people.sql" >/dev/null
q -f "$here/../gifts.sql" >/dev/null
q -f "$here/../gifts.sql" >/dev/null
# gifts.sql carries a copy of extras.sql's payment hook function: the two must say the same
hook() { awk '/^create or replace function private.pass_set\(/,/^end \$\$;/' "$1"; }
if ! diff <(hook "$here/../extras.sql") <(hook "$here/../gifts.sql") >/dev/null; then
  echo "private.pass_set differs between extras.sql and gifts.sql" >&2; exit 1
fi
q -o /dev/null -f "$here/test.sql"
q -o /dev/null -f "$here/battle_test.sql"
q -o /dev/null -f "$here/extras_test.sql"
q -o /dev/null -f "$here/notes_pics_test.sql"
q -o /dev/null -f "$here/insights_test.sql"
q -o /dev/null -f "$here/blog_test.sql"
q -o /dev/null -f "$here/people_test.sql"
q -o /dev/null -f "$here/gifts_test.sql"
echo "all tests passed"
