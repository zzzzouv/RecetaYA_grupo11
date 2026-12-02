#!/usr/bin/env bash
set -euo pipefail

STACK_NAME=${1:-recetaya}

if [ "$(docker info --format '{{.Swarm.LocalNodeState}}')" != "active" ]; then
  echo "El nodo no pertenece a un clúster Swarm. Ejecuta primero scripts/swarm-init-manager.sh."
  exit 1
fi

docker stack deploy -c docker-compose.yml "$STACK_NAME"
docker stack services "$STACK_NAME"
