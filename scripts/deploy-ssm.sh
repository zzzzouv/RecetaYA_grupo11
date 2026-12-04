#!/usr/bin/env bash

set -euo pipefail

export AWS_PAGER=""

: "${AWS_REGION:?Configura AWS_REGION}"
: "${EC2_INSTANCE_ID:?Configura EC2_INSTANCE_ID}"
: "${ECR_REPOSITORY:?Configura ECR_REPOSITORY}"
: "${ECR_REGISTRY:?Configura ECR_REGISTRY}"
: "${IMAGE_SHA:?Configura IMAGE_SHA}"

# Preparar el comando remoto sin enviar contrasenas
PARAMETERS=$(python3 - <<'PY'
import os
import json
import shlex
import base64
from pathlib import Path

variables = [
    "AWS_REGION",
    "ECR_REPOSITORY",
    "ECR_REGISTRY",
    "IMAGE_SHA"
]

exports = "\n".join(
    f"export {name}={shlex.quote(os.environ[name])}"
    for name in variables
)

compose = base64.b64encode(
    Path("docker-compose.yml").read_bytes()
).decode()

deploy = base64.b64encode(
    Path("scripts/swarm-deploy.sh").read_bytes()
).decode()

script = f"""
set -euo pipefail

{exports}

mkdir -p /opt/recetaya/scripts
cd /opt/recetaya

echo {shlex.quote(compose)} | base64 -d > docker-compose.yml
echo {shlex.quote(deploy)} | base64 -d > scripts/swarm-deploy.sh

test -f /etc/recetaya/deploy.env

set -a
source /etc/recetaya/deploy.env
set +a

export AUTH_IMAGE="$ECR_REGISTRY/$ECR_REPOSITORY:auth-$IMAGE_SHA"
export RECETAS_IMAGE="$ECR_REGISTRY/$ECR_REPOSITORY:recetas-$IMAGE_SHA"
export INVENTARIO_IMAGE="$ECR_REGISTRY/$ECR_REPOSITORY:inventario-$IMAGE_SHA"
export DISPENSACION_IMAGE="$ECR_REGISTRY/$ECR_REPOSITORY:dispensacion-$IMAGE_SHA"

aws ecr get-login-password --region "$AWS_REGION" |
    docker login --username AWS --password-stdin "$ECR_REGISTRY"

bash scripts/swarm-deploy.sh recetaya
"""

print(json.dumps({
    "commands": ["bash -c " + shlex.quote(script)],
    "executionTimeout": ["600"]
}))
PY
)

echo "Enviando despliegue al manager EC2..."

COMMAND_ID=$(aws ssm send-command \
    --instance-ids "$EC2_INSTANCE_ID" \
    --document-name "AWS-RunShellScript" \
    --comment "Deploy RecetaYA $IMAGE_SHA" \
    --parameters "$PARAMETERS" \
    --region "$AWS_REGION" \
    --query "Command.CommandId" \
    --output text)

echo "SSM Command ID: $COMMAND_ID"

for intento in $(seq 1 90); do

    STATUS=$(aws ssm get-command-invocation \
        --command-id "$COMMAND_ID" \
        --instance-id "$EC2_INSTANCE_ID" \
        --region "$AWS_REGION" \
        --query Status \
        --output text 2>/dev/null || true)

    case "$STATUS" in
        Success)
            echo "Despliegue ejecutado correctamente."

            aws ssm get-command-invocation \
                --command-id "$COMMAND_ID" \
                --instance-id "$EC2_INSTANCE_ID" \
                --region "$AWS_REGION" \
                --query StandardOutputContent \
                --output text

            exit 0
            ;;

        Failed|Cancelled|TimedOut|Cancelling)
            echo "El despliegue fallo: $STATUS"

            aws ssm get-command-invocation \
                --command-id "$COMMAND_ID" \
                --instance-id "$EC2_INSTANCE_ID" \
                --region "$AWS_REGION" \
                --query StandardErrorContent \
                --output text

            exit 1
            ;;

        *)
            echo "Estado del despliegue: ${STATUS:-Pendiente}"
            sleep 10
            ;;
    esac

done

echo "No se pudo confirmar el despliegue."
exit 1
