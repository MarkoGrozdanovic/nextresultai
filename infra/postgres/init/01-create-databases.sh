#!/usr/bin/env bash
# Creates one database and one user per service. Each user owns its own database and cannot
# connect to any other. PostgreSQL runs this script only when the data volume is empty.
set -euo pipefail

run_sql() {
  psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname postgres "$@"
}

create_database() {
  local database="$1" user="$2" password="$3"

  run_sql -v database="$database" -v user="$user" -v password="$password" <<'SQL'
CREATE ROLE :"user" LOGIN PASSWORD :'password';
CREATE DATABASE :"database" OWNER :"user";
REVOKE ALL ON DATABASE :"database" FROM PUBLIC;
SQL
}

# By default every user may connect to every database.
run_sql <<'SQL'
REVOKE ALL ON DATABASE postgres FROM PUBLIC;
REVOKE ALL ON DATABASE template1 FROM PUBLIC;
SQL

create_database match_db "$MATCH_DB_USER" "$MATCH_DB_PASSWORD"
create_database odds_db "$ODDS_DB_USER" "$ODDS_DB_PASSWORD"
create_database prediction_db "$PREDICTION_DB_USER" "$PREDICTION_DB_PASSWORD"
create_database insight_db "$INSIGHT_DB_USER" "$INSIGHT_DB_PASSWORD"
create_database comment_db "$COMMENT_DB_USER" "$COMMENT_DB_PASSWORD"
create_database user_db "$USER_DB_USER" "$USER_DB_PASSWORD"
create_database notification_db "$NOTIFICATION_DB_USER" "$NOTIFICATION_DB_PASSWORD"
create_database keycloak_db "$KEYCLOAK_DB_USER" "$KEYCLOAK_DB_PASSWORD"
