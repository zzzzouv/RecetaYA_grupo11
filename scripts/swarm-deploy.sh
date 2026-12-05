#!/usr/bin/env bash

set -euo pipefail

STACK_NAME=${1:-recetaya}

if [ "$(docker info --format '{{.Swarm.LocalNodeState}}')" != "active" ]; then
    echo "El nodo no pertenece a un cluster Swarm."
    exit 1
fi

if [ "$(docker info --format '{{.Swarm.ControlAvailable}}')" != "true" ]; then
    echo "El despliegue debe ejecutarse desde un nodo manager."
    exit 1
fi

: "${JWT_SECRET:?Debes configurar JWT_SECRET}"
: "${ADMIN_EMAIL:?Debes configurar ADMIN_EMAIL}"
: "${ADMIN_PASSWORD:?Debes configurar ADMIN_PASSWORD}"

if [ "${#JWT_SECRET}" -lt 32 ]; then
    echo "JWT_SECRET debe tener al menos 32 caracteres ASCII."
    exit 1
fi

export JWT_SECRET ADMIN_EMAIL ADMIN_PASSWORD

docker stack deploy \
    --with-registry-auth \
    --detach=false \
    -c docker-compose.yml \
    "$STACK_NAME"

docker stack services "$STACK_NAME"
