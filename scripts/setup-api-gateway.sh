#!/usr/bin/env bash

set -euo pipefail

export AWS_PAGER=""

AWS_REGION="${AWS_REGION:-us-east-1}"
API_NAME="${API_NAME:-recetaya-api}"

: "${AUTH_BACKEND_URL:?Configura AUTH_BACKEND_URL}"
: "${RECETAS_BACKEND_URL:?Configura RECETAS_BACKEND_URL}"
: "${INVENTARIO_BACKEND_URL:?Configura INVENTARIO_BACKEND_URL}"
: "${DISPENSACION_BACKEND_URL:?Configura DISPENSACION_BACKEND_URL}"

if ! command -v aws >/dev/null 2>&1; then
    echo "Error: AWS CLI no esta instalado."
    exit 1
fi

echo "Verificando credenciales AWS..."

aws sts get-caller-identity \
    --region "$AWS_REGION"

echo "Comprobando si la API ya existe..."

EXISTING_API=$(aws apigatewayv2 get-apis \
    --region "$AWS_REGION" \
    --query "Items[?Name=='${API_NAME}'].ApiId" \
    --output text)

if [[ -n "$EXISTING_API" && "$EXISTING_API" != "None" ]]; then
    echo "La API ya existe: $EXISTING_API"
    echo "No se crearan recursos duplicados."
    exit 1
fi

echo "Creando API Gateway..."

API_ID=$(aws apigatewayv2 create-api \
    --name "$API_NAME" \
    --protocol-type HTTP \
    --region "$AWS_REGION" \
    --query 'ApiId' \
    --output text)

crear_rutas() {

    local recurso="$1"
    local backend="${2%/}"

    echo "Configurando /api/$recurso..."

    local integration_id

    integration_id=$(aws apigatewayv2 create-integration \
        --api-id "$API_ID" \
        --integration-type HTTP_PROXY \
        --integration-method ANY \
        --integration-uri "$backend/api/$recurso" \
        --payload-format-version 1.0 \
        --region "$AWS_REGION" \
        --query 'IntegrationId' \
        --output text)

    aws apigatewayv2 create-route \
        --api-id "$API_ID" \
        --route-key "ANY /api/$recurso" \
        --target "integrations/$integration_id" \
        --region "$AWS_REGION" \
        --output text

    local proxy_id

    proxy_id=$(aws apigatewayv2 create-integration \
        --api-id "$API_ID" \
        --integration-type HTTP_PROXY \
        --integration-method ANY \
        --integration-uri "$backend/api/$recurso/{proxy}" \
        --payload-format-version 1.0 \
        --region "$AWS_REGION" \
        --query 'IntegrationId' \
        --output text)

    aws apigatewayv2 create-route \
        --api-id "$API_ID" \
        --route-key "ANY /api/$recurso/{proxy+}" \
        --target "integrations/$proxy_id" \
        --region "$AWS_REGION" \
        --output text
}

crear_rutas usuarios "$AUTH_BACKEND_URL"
crear_rutas recetas "$RECETAS_BACKEND_URL"
crear_rutas inventario "$INVENTARIO_BACKEND_URL"
crear_rutas dispensacion "$DISPENSACION_BACKEND_URL"

echo "Creando stage..."

aws apigatewayv2 create-stage \
    --api-id "$API_ID" \
    --stage-name '$default' \
    --auto-deploy \
    --region "$AWS_REGION"

API_ENDPOINT=$(aws apigatewayv2 get-api \
    --api-id "$API_ID" \
    --region "$AWS_REGION" \
    --query 'ApiEndpoint' \
    --output text)

echo ""
echo "======================================"
echo "API Gateway creado correctamente"
echo "API ID: $API_ID"
echo "URL: $API_ENDPOINT"
echo "======================================"

aws apigatewayv2 get-routes \
    --api-id "$API_ID" \
    --region "$AWS_REGION" \
    --output table
