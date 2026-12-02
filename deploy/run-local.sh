#!/usr/bin/env bash
#
# Runs the whole platform on this machine: Kafka, MySQL and LocalStack in Docker, and every
# service as its own JVM on its default port. Client apps talk to the gateway on port 8080.
#
#   deploy/run-local.sh start    build if needed, start everything, wait until it answers
#   deploy/run-local.sh stop     stop the services and the containers
#   deploy/run-local.sh status   show which services answer
#   deploy/run-local.sh close-window [date]
#                                run the dealing window now instead of waiting for 14:05
#
# Logs and process ids go to target/local.

set -euo pipefail

root="$(cd "$(dirname "$0")/.." && pwd)"
run_dir="$root/target/local"
compose=(docker compose -f "$root/deploy/docker-compose.yml")

# name:module-directory:jar-classifier:port (the fake broker listens for FIX, not HTTP)
services=(
  "fake-bank:services/fake-bank::8090"
  "fake-broker:services/fake-broker:-exec:9878"
  "account-service:services/account-service::8081"
  "ledger-service:services/ledger-service::8082"
  "dealing-service:services/dealing-service::8083"
  "portfolio-service:services/portfolio-service::8084"
  "api-gateway:services/api-gateway::8080"
)

jar_of() {
  local name="$1" module="$2" classifier="$3"
  find "$root/$module/target" -maxdepth 1 -name "$name-*$classifier.jar" \
    ! -name "*-sources.jar" ! -name "*-javadoc.jar" 2>/dev/null | sort | head -n 1
}

port_open() {
  (exec 3<>"/dev/tcp/localhost/$1") 2>/dev/null
}

wait_for_port() {
  local name="$1" port="$2"
  for _ in $(seq 1 90); do
    if port_open "$port"; then
      return 0
    fi
    sleep 2
  done
  echo "$name did not open port $port. See $run_dir/$name.log" >&2
  return 1
}

start() {
  mkdir -p "$run_dir"
  "${compose[@]}" up -d kafka mysql localstack
  # MySQL only opens its port after the init script has created the schemas.
  wait_for_port "MySQL" 3306
  wait_for_port "Kafka" 9092
  wait_for_port "LocalStack" 4566

  local missing=false
  for entry in "${services[@]}"; do
    IFS=: read -r name module classifier _ <<<"$entry"
    [[ -n "$(jar_of "$name" "$module" "$classifier")" ]] || missing=true
  done
  if $missing; then
    echo "Building the services (first run only)..."
    (cd "$root" && ./mvnw -q -DskipTests package)
  fi

  for entry in "${services[@]}"; do
    IFS=: read -r name module classifier port <<<"$entry"
    if port_open "$port"; then
      echo "$name already answers on port $port"
      continue
    fi
    # Small heaps: seven JVMs share the machine with the containers.
    nohup java -Xmx256m -jar "$(jar_of "$name" "$module" "$classifier")" >"$run_dir/$name.log" 2>&1 &
    echo $! >"$run_dir/$name.pid"
    echo "Started $name on port $port"
  done

  for entry in "${services[@]}"; do
    IFS=: read -r name _ _ port <<<"$entry"
    wait_for_port "$name" "$port"
  done
  echo
  echo "The platform is up. Gateway: http://localhost:8080"
}

stop() {
  for entry in "${services[@]}"; do
    IFS=: read -r name _ _ _ <<<"$entry"
    local pid_file="$run_dir/$name.pid"
    if [[ -f "$pid_file" ]]; then
      kill "$(cat "$pid_file")" 2>/dev/null || true
      rm -f "$pid_file"
      echo "Stopped $name"
    fi
  done
  "${compose[@]}" down
}

status() {
  for entry in "${services[@]}"; do
    IFS=: read -r name _ _ port <<<"$entry"
    if port_open "$port"; then
      echo "up    $name ($port)"
    else
      echo "down  $name ($port)"
    fi
  done
}

close_window() {
  # Every order says which window executes it in its "dealingDate" field.
  local date="${1:-}"
  if [[ -z "$date" ]]; then
    echo "Usage: deploy/run-local.sh close-window <dealing date of the order, e.g. 2026-01-05>" >&2
    exit 1
  fi
  curl --fail --silent --show-error -X POST "http://localhost:8083/v1/dealing-windows/$date/close"
  echo
}

case "${1:-}" in
  start) start ;;
  stop) stop ;;
  status) status ;;
  close-window) close_window "${2:-}" ;;
  *)
    echo "Usage: deploy/run-local.sh start | stop | status | close-window <date>" >&2
    exit 1
    ;;
esac
