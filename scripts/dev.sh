#!/usr/bin/env bash
#
# Starts and stops the whole local setup: infrastructure, Java services and frontend. The services
# run as local processes, or with "docker" as containers.
# Run it without arguments for the usage. Needs Linux or WSL.

set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
readonly ROOT
readonly LOG_DIR="$ROOT/.dev/logs"
readonly PID_DIR="$ROOT/.dev/pids"
readonly JAR_DIR="$ROOT/.dev/jars"

# The first start of Keycloak creates its tables, which takes about a minute.
readonly INFRA_TIMEOUT=180
readonly START_TIMEOUT=90
readonly STOP_TIMEOUT=15
readonly DOCKER_TIMEOUT=300

# In start order. They are stopped in reverse order. The live gateway comes after the services that
# create its topics.
readonly SERVICES=(ingestion-service match-service prediction-service comment-service live-gateway frontend)
readonly -A PORTS=(
    [ingestion-service]=8081
    [match-service]=8082
    [prediction-service]=8084
    [comment-service]=8085
    [live-gateway]=8083
    [frontend]=5173
)

# --- Output ---------------------------------------------------------------------------------

info() { printf '%s\n' "$*"; }
step() { printf '\n==> %s\n' "$*"; }
fail() {
    printf 'ERROR: %s\n' "$*" >&2
    exit 1
}

usage() {
    cat <<USAGE
Usage: ./scripts/dev.sh <command>

  start           start the infrastructure, build, then start all services and the frontend
  stop [--all]    stop what this script started; --all also stops the Docker containers
  status          show what is running
  logs <name>     follow the log of one service
  restart <name>  build and restart one service

  docker up            build the images and run everything in Docker
  docker down [--all]  remove the containers of the services; --all also those of the infrastructure
  docker logs [name]   follow the logs of all containers or of one service

Names: ${SERVICES[*]}
USAGE
}

# --- State of a service ---------------------------------------------------------------------

log_file() { printf '%s/%s.log' "$LOG_DIR" "$1"; }
pid_file() { printf '%s/%s.pid' "$PID_DIR" "$1"; }

service_dir() {
    if [[ $1 == frontend ]]; then
        printf '%s/frontend' "$ROOT"
    else
        printf '%s/services/%s' "$ROOT" "$1"
    fi
}

# Prints the PID if the process that this script started is still running. After a reboot, the PID
# can belong to another program, so the working directory must match too.
running_pid() {
    local pid
    [[ -f $(pid_file "$1") ]] || return 1
    pid="$(<"$(pid_file "$1")")"
    [[ $pid =~ ^[0-9]+$ ]] || return 1
    [[ $(readlink "/proc/$pid/cwd" 2>/dev/null) == "$(service_dir "$1")" ]] || return 1
    printf '%s' "$pid"
}

# Prints a port from .env, or the default.
env_port() {
    local port
    port="$(sed -n "s/^$1=\([0-9]*\).*/\1/p" "$ROOT/.env" 2>/dev/null || true)"
    printf '%s' "${port:-$2}"
}

keycloak_url() { printf 'http://localhost:%s' "$(env_port KEYCLOAK_PORT 18081)"; }

# Keycloak is a container, so it is not in SERVICES. It is up when it serves the imported realm.
keycloak_status() {
    if curl -fs -m 2 -o /dev/null "$(keycloak_url)/realms/nextresultai"; then
        echo "UP (Docker)"
    elif [[ -n $(ss -ltnH "sport = :$(env_port KEYCLOAK_PORT 18081)") ]]; then
        echo "NOT HEALTHY (Docker)"
    else
        echo "STOPPED"
    fi
}

port_in_use() { [[ -n $(ss -ltnH "sport = :${PORTS[$1]}") ]]; }

is_healthy() {
    local url="http://localhost:${PORTS[$1]}"
    if [[ $1 == frontend ]]; then
        curl -fs -m 2 -o /dev/null "$url"
    else
        curl -fs -m 2 "$url/actuator/health" 2>/dev/null | grep -q '"status":"UP"'
    fi
}

status_of() {
    if running_pid "$1" >/dev/null; then
        if is_healthy "$1"; then echo "UP"; else echo "NOT HEALTHY"; fi
    elif port_in_use "$1"; then
        if is_healthy "$1"; then echo "UP (not started by dev.sh)"; else echo "PORT IN USE"; fi
    else
        echo "STOPPED"
    fi
}

require_service() {
    [[ -n ${1:-} ]] || fail "Name missing. Use one of: ${SERVICES[*]}"
    [[ -n ${PORTS[$1]:-} ]] || fail "Unknown name '$1'. Use one of: ${SERVICES[*]}"
}

# --- Infrastructure and build ---------------------------------------------------------------

require_docker() {
    timeout 15 docker info >/dev/null 2>&1 ||
        fail "Docker is not reachable. Start Docker Desktop, wait until it is ready, then try again."
}

# Compose with the containers of the application, which are in the profile "app".
compose_app() { docker compose --profile app "$@"; }

# Two ingestion services must never run at the same time, so the application runs either as
# processes or in Docker.
require_no_app_containers() {
    local running
    running="$(compose_app ps --services --status running --status restarting "${SERVICES[@]}")" ||
        fail "Cannot list the containers."
    [[ -z $running ]] ||
        fail "The application runs in Docker. Stop it first with: ./scripts/dev.sh docker down"
}

require_no_processes() {
    local name
    for name in "${SERVICES[@]}"; do
        if running_pid "$name" >/dev/null; then
            fail "$name runs as a local process. Stop it first with: ./scripts/dev.sh stop"
        fi
    done
}

require_env_file() {
    [[ -f $ROOT/.env ]] || fail "No .env file. Create it with: cp .env.example .env"
}

start_infrastructure() {
    step "Starting the infrastructure"
    require_docker
    require_env_file
    require_no_app_containers
    docker compose up -d --wait --wait-timeout "$INFRA_TIMEOUT" || {
        docker compose ps -a
        fail "Not all containers are healthy. See: docker compose logs <service>"
    }
}

install_frontend_packages() {
    [[ -d $ROOT/frontend/node_modules ]] && return
    step "Installing the frontend packages"
    (cd "$ROOT/frontend" && npm install) || fail "npm install failed."
}

# --- Start and stop -------------------------------------------------------------------------

# Runs a copy of the jar, because a later build replaces the original while the service runs.
copy_jar() {
    local jars
    jars=("$(service_dir "$1")/target/$1"-*.jar)
    [[ ${#jars[@]} -eq 1 && -f ${jars[0]} ]] ||
        fail "Expected exactly one jar of $1 in its target folder. Try: ./mvnw clean install -DskipTests"
    mkdir -p "$JAR_DIR"
    cp "${jars[0]}" "$JAR_DIR/$1.jar"
}

# Starts the process in its own session. It then survives a closed terminal, and its PID is also
# the id of the process group, so that npm and its child processes can be stopped together.
launch() {
    local name=$1 command
    if [[ $name == frontend ]]; then
        command=(npm run dev)
    else
        copy_jar "$name"
        command=("${JAVA_HOME:+$JAVA_HOME/bin/}java" -jar "$JAR_DIR/$name.jar")
    fi
    mkdir -p "$LOG_DIR" "$PID_DIR"
    (cd "$(service_dir "$name")" && exec setsid "${command[@]}") \
        >"$(log_file "$name")" 2>&1 </dev/null &
    echo $! >"$(pid_file "$name")"
}

wait_until_healthy() {
    local name=$1 reason="was not healthy after $START_TIMEOUT s"
    local deadline=$((SECONDS + START_TIMEOUT))
    while ((SECONDS < deadline)); do
        sleep 1
        if ! running_pid "$name" >/dev/null; then
            reason="stopped during startup"
            break
        fi
        if is_healthy "$name"; then
            info "$name is up on port ${PORTS[$name]}"
            return
        fi
    done
    printf '\nLast 20 lines of %s:\n' "$(log_file "$name")" >&2
    tail -n 20 "$(log_file "$name")" >&2
    # Do not leave a broken process that blocks the port at the next start.
    stop_service "$name" >&2
    fail "$name $reason. What started before it is still running."
}

start_service() {
    local name=$1
    if running_pid "$name" >/dev/null; then
        info "$name is already running, skipped"
        return
    fi
    if port_in_use "$name"; then
        info "$name skipped: port ${PORTS[$name]} is already in use by a process that dev.sh did not start"
        return
    fi
    info "Starting $name ..."
    launch "$name"
    wait_until_healthy "$name"
}

stop_service() {
    local name=$1 pid deadline
    if ! pid="$(running_pid "$name")"; then
        rm -f "$(pid_file "$name")"
        info "$name was not started by dev.sh or has already stopped"
        return
    fi
    # A negative PID means the whole process group.
    kill -TERM -- "-$pid" 2>/dev/null || true
    deadline=$((SECONDS + STOP_TIMEOUT))
    while kill -0 -- "-$pid" 2>/dev/null && ((SECONDS < deadline)); do
        sleep 0.2
    done
    if kill -0 -- "-$pid" 2>/dev/null; then
        kill -KILL -- "-$pid" 2>/dev/null || true
        info "$name killed after $STOP_TIMEOUT s"
    else
        info "$name stopped"
    fi
    rm -f "$(pid_file "$name")"
}

# --- Commands -------------------------------------------------------------------------------

cmd_start() {
    local name
    start_infrastructure
    step "Building"
    ./mvnw install -DskipTests -q || fail "The build failed."
    install_frontend_packages
    step "Starting the services"
    for name in "${SERVICES[@]}"; do
        start_service "$name"
    done
    cmd_status
}

cmd_stop() {
    local i
    [[ -z ${1:-} || $1 == --all ]] || fail "Unknown option '$1'. Only --all is allowed."
    step "Stopping the services"
    for ((i = ${#SERVICES[@]} - 1; i >= 0; i--)); do
        stop_service "${SERVICES[i]}"
    done
    if [[ ${1:-} == --all ]]; then
        step "Stopping the infrastructure"
        require_docker
        compose_app stop
    fi
}

cmd_status() {
    local name

    printf '\n%-20s %-6s %s\n' NAME PORT STATUS
    for name in "${SERVICES[@]}"; do
        printf '%-20s %-6s %s\n' "$name" "${PORTS[$name]}" "$(status_of "$name")"
    done
    printf '%-20s %-6s %s\n' keycloak "$(env_port KEYCLOAK_PORT 18081)" "$(keycloak_status)"
    cat <<URLS

Frontend                http://localhost:${PORTS[frontend]}
Swagger UI, matches     http://localhost:${PORTS[match-service]}/swagger-ui.html
Swagger UI, predictions http://localhost:${PORTS[prediction-service]}/swagger-ui.html
Swagger UI, comments    http://localhost:${PORTS[comment-service]}/swagger-ui.html
Kafka UI                http://localhost:$(env_port KAFKA_UI_PORT 18080)
Keycloak, account       $(keycloak_url)/realms/nextresultai/account
Keycloak, admin console $(keycloak_url)/admin
URLS
}

cmd_logs() {
    require_service "${1:-}"
    [[ -f $(log_file "$1") ]] || fail "No log of $1 yet. Start it first."
    # -F also follows the new log after a restart.
    exec tail -n 50 -F "$(log_file "$1")"
}

cmd_restart() {
    local name=${1:-}
    require_service "$name"
    # If it already runs as a process, the application is not in Docker.
    running_pid "$name" >/dev/null || require_no_app_containers
    if ! running_pid "$name" >/dev/null && port_in_use "$name"; then
        fail "Port ${PORTS[$name]} is used by a process that dev.sh did not start. Stop it yourself first."
    fi
    # Build first: if the build fails, the old version keeps running.
    if [[ $name == frontend ]]; then
        install_frontend_packages
    else
        step "Building $name"
        ./mvnw -pl "services/$name" -am install -DskipTests -q ||
            fail "The build failed. $name was not restarted."
    fi
    step "Restarting $name"
    stop_service "$name"
    start_service "$name"
}

cmd_docker() {
    case "${1:-}" in
        up) docker_up ;;
        down) docker_down "${2:-}" ;;
        logs) docker_logs "${2:-}" ;;
        *) fail "Use: docker up, docker down [--all] or docker logs [name]" ;;
    esac
}

docker_up() {
    require_docker
    require_env_file
    require_no_processes
    step "Building the images"
    compose_app build || fail "The build failed. Containers that already run were not changed."
    step "Starting the containers"
    compose_app up -d --wait --wait-timeout "$DOCKER_TIMEOUT" || {
        compose_app ps -a
        fail "Not all containers are healthy. See: ./scripts/dev.sh docker logs <name>"
    }
    compose_app ps --format 'table {{.Service}}\t{{.Status}}'
    info ""
    info "Website                 http://localhost:8080"
    info "Keycloak, account       $(keycloak_url)/realms/nextresultai/account"
    info "Keycloak, admin console $(keycloak_url)/admin"
}

docker_down() {
    [[ -z ${1:-} || $1 == --all ]] || fail "Unknown option '$1'. Only --all is allowed."
    require_docker
    # Without -v, so the data is always kept.
    if [[ ${1:-} == --all ]]; then
        compose_app down
    else
        compose_app down "${SERVICES[@]}"
    fi
}

docker_logs() {
    require_docker
    if [[ -n ${1:-} ]]; then
        require_service "$1"
        compose_app logs -f --tail 50 "$1"
    else
        compose_app logs -f --tail 50
    fi
}

main() {
    cd "$ROOT"
    case "${1:-}" in
        start) cmd_start ;;
        stop) cmd_stop "${2:-}" ;;
        status) cmd_status ;;
        logs) cmd_logs "${2:-}" ;;
        restart) cmd_restart "${2:-}" ;;
        docker) cmd_docker "${@:2}" ;;
        help | -h | --help) usage ;;
        *)
            usage >&2
            exit 1
            ;;
    esac
}

main "$@"
