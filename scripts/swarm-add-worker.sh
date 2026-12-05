#!/usr/bin/env bash
set -euo pipefail

if [ "$#" -ne 2 ]; then
  echo "Uso: bash scripts/swarm-add-worker.sh <IP_MANAGER>:2377 <WORKER_TOKEN>"
  exit 1
fi

if ! docker info >/dev/null 2>&1; then
  echo "Docker no esta disponible. Inicia Docker Desktop o Docker Engine."
  exit 1
fi

docker swarm join --token "$2" "$1"
docker info --format 'Estado Swarm: {{.Swarm.LocalNodeState}}'
