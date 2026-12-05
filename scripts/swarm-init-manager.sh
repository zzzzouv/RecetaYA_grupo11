#!/usr/bin/env bash
set -euo pipefail

if ! docker info >/dev/null 2>&1; then
  echo "Docker no esta disponible. Inicia Docker Desktop o Docker Engine."
  exit 1
fi

if docker info --format '{{.Swarm.LocalNodeState}}' | grep -q '^active$'; then
  echo "Este nodo ya participa en un clúster Swarm."
else
  docker swarm init
fi

MANAGER_IP=$(docker info --format '{{.Swarm.NodeAddr}}')
WORKER_TOKEN=$(docker swarm join-token -q worker)

echo "Nodo manager inicializado."
echo "IP del manager: ${MANAGER_IP}"
echo "Token worker: ${WORKER_TOKEN}"
echo ""
echo "Para añadir un worker, en el equipo worker ejecuta:"
echo "  bash scripts/swarm-add-worker.sh ${MANAGER_IP}:2377 ${WORKER_TOKEN}"
echo ""
docker node ls
