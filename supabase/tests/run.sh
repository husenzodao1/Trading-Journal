#!/usr/bin/env bash
# Санҷиши миграцияҳо дар PostgreSQL-и маҳаллӣ (бо pgvector). Истифода: PGPORT=5499 PGHOST=/tmp ./run.sh
set -euo pipefail
cd "$(dirname "$0")"
P="psql -U ${PGUSER:-postgres} -q -v ON_ERROR_STOP=1"
$P -c "drop database if exists tj_test" -c "create database tj_test"
P="$P -d tj_test"
$P -f supabase_shim.sql
for f in ../migrations/*.sql; do $P -f "$f"; done
for f in ../migrations/*.sql; do $P -f "$f"; done   # идемпотентӣ
$P -f immutability_test.sql
echo "✓ Ҳамаи санҷишҳои база гузаштанд"
