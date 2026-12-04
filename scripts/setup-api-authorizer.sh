#!/usr/bin/env bash

set -euo pipefail

export AWS_PAGER=""

AWS_REGION="${AWS_REGION:-us-east-1}"

: "${API_ID:?Configura API_ID}"
: "${AUTHORIZER_LAMBDA_ARN:?Configura AUTHORIZER_LAMBDA_ARN}"

ACCOUNT_ID=$(aws sts get-caller-identity \
    --query Account \
    --output text)

AUTHORIZER_URI="arn:aws:apigateway:${AWS_REGION}:lambda:path/2015-03-31/functions/${AUTHORIZER_LAMBDA_ARN}/invocations"

echo "Creando Lambda Authorizer..."

AUTHORIZER_ID=$(aws apigatewayv2 create-authorizer \
    --api-id "$API_ID" \
    --name recetaya-jwt-authorizer \
    --authorizer-type REQUEST \
    --authorizer-uri "$AUTHORIZER_URI" \
    --identity-source '$request.header.Authorization' \
    --authorizer-payload-format-version 2.0 \
    --enable-simple-responses \
    --authorizer-result-ttl-in-seconds 0 \
    --region "$AWS_REGION" \
    --query AuthorizerId \
    --output text)

echo "Configurando permisos de invocacion..."

aws lambda add-permission \
    --function-name "$AUTHORIZER_LAMBDA_ARN" \
    --statement-id "recetaya-authorizer-${API_ID}" \
    --action lambda:InvokeFunction \
    --principal apigateway.amazonaws.com \
    --source-arn "arn:aws:execute-api:${AWS_REGION}:${ACCOUNT_ID}:${API_ID}/authorizers/${AUTHORIZER_ID}" \
    --region "$AWS_REGION"

echo "Configurando ruta publica de login..."

AUTH_PROXY_TARGET=$(aws apigatewayv2 get-routes \
    --api-id "$API_ID" \
    --region "$AWS_REGION" \
    --query "Items[?RouteKey=='ANY /api/usuarios/{proxy+}'].Target | [0]" \
    --output text)

if [[ -z "$AUTH_PROXY_TARGET" || "$AUTH_PROXY_TARGET" == "None" ]]; then
    echo "No se encontro la integracion de autenticacion."
    exit 1
fi

LOGIN_INTEGRATION_ID=$(aws apigatewayv2 create-integration \
    --api-id "$API_ID" \
    --integration-type HTTP_PROXY \
    --integration-method POST \
    --integration-uri "${AUTH_BACKEND_URL:?Configura AUTH_BACKEND_URL}/api/usuarios/login" \
    --payload-format-version 1.0 \
    --region "$AWS_REGION" \
    --query IntegrationId \
    --output text)

aws apigatewayv2 create-route \
    --api-id "$API_ID" \
    --route-key "POST /api/usuarios/login" \
    --authorization-type NONE \
    --target "integrations/$LOGIN_INTEGRATION_ID" \
    --region "$AWS_REGION"

echo "Protegiendo las demas rutas..."

ROUTE_IDS=$(aws apigatewayv2 get-routes \
    --api-id "$API_ID" \
    --region "$AWS_REGION" \
    --query "Items[?RouteKey!='POST /api/usuarios/login'].RouteId" \
    --output text)

for ROUTE_ID in $ROUTE_IDS; do

    aws apigatewayv2 update-route \
        --api-id "$API_ID" \
        --route-id "$ROUTE_ID" \
        --authorization-type CUSTOM \
        --authorizer-id "$AUTHORIZER_ID" \
        --region "$AWS_REGION"

done

echo "API Gateway protegido correctamente."
echo "Authorizer ID: $AUTHORIZER_ID"
