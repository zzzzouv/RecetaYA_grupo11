#!/usr/bin/env bash
set -euo pipefail

if [ "$#" -ne 2 ]; then
  echo "Uso: bash scripts/swarm-scale.sh <auth|recetas|inventario|dispensacion> <REPLICAS>"
  exit 1
fi

STACK_NAME=${STACK_NAME:-recetaya}
SERVICE="$1"
REPLICAS="$2"

if ! [[ "$REPLICAS" =~ ^[0-9]+$ ]]; then
  echo "El número de réplicas debe ser un entero."
  exit 1
fi

docker service scale "${STACK_NAME}_${SERVICE}=${REPLICAS}"
docker service ls
