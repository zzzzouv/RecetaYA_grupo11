#!/usr/bin/env python3
"""Provision SQS and Lambda; optionally create/reuse and protect HTTP API.
Requires AWS CLI v2 and preconfigured IAM execution roles. No secrets printed.
"""
import argparse
import json
import os
from pathlib import Path
import subprocess
import tempfile
import zipfile

ROOT = Path(__file__).resolve().parent.parent
REGION = os.getenv('AWS_REGION', 'us-east-1')


def required(name):
    value = os.environ.get(name, '')
    if not value or 'REEMPLAZAR' in value or 'example.com' in value:
        raise SystemExit(f'Configura {name}')
    return value


def aws(*args, missing=()):
    p = subprocess.run(['aws', *args, '--region', REGION, '--output', 'json', '--no-cli-pager'],
                       capture_output=True, text=True)
    if p.returncode:
        if any(f'({code})' in p.stderr for code in missing):
            return None
        # Avoid echoing credentials or Lambda environment from CLI errors.
        raise SystemExit(f'Falló AWS CLI: {args[0]} {args[1]}. Revisa permisos y configuración.')
    return json.loads(p.stdout) if p.stdout.strip() else {}


def unique(items, label):
    if len(items) > 1:
        raise SystemExit(f'Más de un recurso coincide: {label}')
    return items[0] if items else None


def deploy_function(name, source, role, env, timeout, folder):
    package = folder / (name + '.zip')
    with zipfile.ZipFile(package, 'w', zipfile.ZIP_DEFLATED) as z:
        z.write(ROOT / 'lambda' / source / 'lambda_function.py', 'lambda_function.py')
    config = folder / (name + '.json')
    config.write_text(json.dumps({'Variables': env}), encoding='utf-8')
    existing = aws('lambda', 'get-function', '--function-name', name,
                   missing=('ResourceNotFoundException',))
    common = ['--function-name', name, '--runtime', 'python3.12', '--role', role,
              '--handler', 'lambda_function.lambda_handler', '--timeout', str(timeout),
              '--environment', 'file://' + str(config)]
    if existing is None:
        aws('lambda', 'create-function', *common, '--zip-file', 'fileb://' + str(package))
        aws('lambda', 'wait', 'function-active-v2', '--function-name', name)
    else:
        aws('lambda', 'wait', 'function-updated-v2', '--function-name', name)
        aws('lambda', 'update-function-code', '--function-name', name, '--zip-file', 'fileb://' + str(package))
        aws('lambda', 'wait', 'function-updated-v2', '--function-name', name)
        aws('lambda', 'update-function-configuration', *common)
        aws('lambda', 'wait', 'function-updated-v2', '--function-name', name)
    return aws('lambda', 'get-function-configuration', '--function-name', name)['FunctionArn']


def protect_api(api_id, authorizer_arn, auth_url, account):
    args = ['--api-id', api_id]
    routes = aws('apigatewayv2', 'get-routes', *args)['Items']
    login = unique([r for r in routes if r['RouteKey'] == 'POST /api/usuarios/login'], 'login')
    if login is None:
        integration = aws('apigatewayv2', 'create-integration', *args, '--integration-type', 'HTTP_PROXY',
                          '--integration-method', 'POST', '--integration-uri', auth_url.rstrip('/') + '/api/usuarios/login',
                          '--payload-format-version', '1.0')['IntegrationId']
        login = aws('apigatewayv2', 'create-route', *args, '--route-key', 'POST /api/usuarios/login',
                    '--authorization-type', 'NONE', '--target', 'integrations/' + integration)
    else:
        aws('apigatewayv2', 'update-route', *args, '--route-id', login['RouteId'], '--authorization-type', 'NONE')
    name = 'recetaya-jwt-authorizer'
    old = unique([a for a in aws('apigatewayv2', 'get-authorizers', *args).get('Items', []) if a['Name'] == name], name)
    uri = f'arn:aws:apigateway:{REGION}:lambda:path/2015-03-31/functions/{authorizer_arn}/invocations'
    settings = ['--authorizer-type', 'REQUEST', '--authorizer-uri', uri, '--identity-source', '$request.header.Authorization',
                '--authorizer-payload-format-version', '2.0', '--enable-simple-responses', '--authorizer-result-ttl-in-seconds', '0']
    if old:
        aid = old['AuthorizerId']
        aws('apigatewayv2', 'update-authorizer', *args, '--authorizer-id', aid, *settings)
    else:
        aid = aws('apigatewayv2', 'create-authorizer', *args, '--name', name, *settings)['AuthorizerId']
    # Unique statement per API + authorizer. Verify existing permission instead of hiding other errors.
    sid = f'recetaya-{api_id}-{aid}'
    source = f'arn:aws:execute-api:{REGION}:{account}:{api_id}/authorizers/{aid}'
    policy = aws('lambda', 'get-policy', '--function-name', authorizer_arn, missing=('ResourceNotFoundException',))
    statements = json.loads(policy['Policy'])['Statement'] if policy else []
    current = next((s for s in statements if s['Sid'] == sid), None)
    if current:
        if current.get('Condition', {}).get('ArnLike', {}).get('AWS:SourceArn') != source:
            raise SystemExit('Permiso existente no coincide; revisa la política Lambda.')
    else:
        aws('lambda', 'add-permission', '--function-name', authorizer_arn, '--statement-id', sid,
            '--action', 'lambda:InvokeFunction', '--principal', 'apigateway.amazonaws.com', '--source-arn', source)
    for route in routes:
        if route['RouteKey'] != 'POST /api/usuarios/login':
            aws('apigatewayv2', 'update-route', *args, '--route-id', route['RouteId'],
                '--authorization-type', 'CUSTOM', '--authorizer-id', aid)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    mode = parser.add_mutually_exclusive_group(required=True)
    mode.add_argument('--serverless-only', action='store_true')
    mode.add_argument('--api-id', help='ID de API HTTP existente de RecetaYA')
    mode.add_argument('--create-api', action='store_true', help='Crear API si no existe; reutilizar por nombre')
    args = parser.parse_args()
    reserve_env = {k: required(k) for k in ('AUTH_SERVICE_URL', 'RECETAS_SERVICE_URL', 'INVENTARIO_SERVICE_URL', 'SERVICE_EMAIL', 'SERVICE_PASSWORD')}
    jwt = required('JWT_SECRET')
    if len(jwt.encode()) < 32:
        raise SystemExit('JWT_SECRET requiere al menos 32 bytes')
    reserve_role = required('RESERVA_LAMBDA_ROLE_ARN')
    author_role = required('AUTHORIZER_LAMBDA_ROLE_ARN')
    if args.create_api:
        for k in ('AUTH_BACKEND_URL', 'RECETAS_BACKEND_URL', 'INVENTARIO_BACKEND_URL', 'DISPENSACION_BACKEND_URL'):
            required(k)
    auth_url = required('AUTH_BACKEND_URL') if not args.serverless_only else ''
    account = aws('sts', 'get-caller-identity')['Account']
    api_id = args.api_id
    if api_id:
        api = aws('apigatewayv2', 'get-api', '--api-id', api_id)
        if api['ProtocolType'] != 'HTTP' or api['Name'] != os.getenv('API_NAME', 'recetaya-api'):
            raise SystemExit('El API ID no corresponde al nombre y tipo configurados')
    queue_name = os.getenv('SQS_QUEUE_NAME', 'recetaya-reservas')
    q = aws('sqs', 'get-queue-url', '--queue-name', queue_name, missing=('QueueDoesNotExist', 'AWS.SimpleQueueService.NonExistentQueue'))
    if q is None:
        q = aws('sqs', 'create-queue', '--queue-name', queue_name, '--attributes', 'VisibilityTimeout=360')
    url = q['QueueUrl']
    attrs = aws('sqs', 'get-queue-attributes', '--queue-url', url, '--attribute-names', 'QueueArn', 'VisibilityTimeout')['Attributes']
    if int(attrs['VisibilityTimeout']) < 360:
        aws('sqs', 'set-queue-attributes', '--queue-url', url, '--attributes', 'VisibilityTimeout=360')
    with tempfile.TemporaryDirectory(prefix='recetaya-') as temp:
        reserve = deploy_function(os.getenv('RESERVA_LAMBDA_NAME', 'recetaya-reserva-stock'), 'reserva-stock', reserve_role, reserve_env, 60, Path(temp))
        author = deploy_function(os.getenv('AUTHORIZER_LAMBDA_NAME', 'recetaya-jwt-authorizer'), 'jwt-authorizer', author_role, {'JWT_SECRET': jwt}, 10, Path(temp))
    mapping = unique(aws('lambda', 'list-event-source-mappings', '--function-name', reserve, '--event-source-arn', attrs['QueueArn']).get('EventSourceMappings', []), 'SQS/Lambda')
    opts = ['--batch-size', '1', '--function-response-types', 'ReportBatchItemFailures', '--enabled']
    if mapping:
        aws('lambda', 'update-event-source-mapping', '--uuid', mapping['UUID'], *opts)
    else:
        aws('lambda', 'create-event-source-mapping', '--function-name', reserve, '--event-source-arn', attrs['QueueArn'], *opts)
    if args.create_api:
        name = os.getenv('API_NAME', 'recetaya-api')
        api = unique([a for a in aws('apigatewayv2', 'get-apis').get('Items', []) if a['Name'] == name], name)
        if api is None:
            subprocess.run(['bash', str(ROOT / 'scripts/setup-api-gateway.sh')], cwd=ROOT, check=True)
            api = unique([a for a in aws('apigatewayv2', 'get-apis').get('Items', []) if a['Name'] == name], name)
        api_id = api['ApiId']
        if api['ProtocolType'] != 'HTTP':
            raise SystemExit('API existente no es HTTP')
    if api_id:
        protect_api(api_id, author, auth_url, account)
        print('API_ENDPOINT=' + aws('apigatewayv2', 'get-api', '--api-id', api_id)['ApiEndpoint'])
    print('SQS_QUEUE_URL=' + url)
    print('SQS_QUEUE_ARN=' + attrs['QueueArn'])
    print('RESERVA_LAMBDA_ARN=' + reserve)
    print('AUTHORIZER_LAMBDA_ARN=' + author)
    print('Comprueba el estado Enabled del event source mapping antes de probar.')


if __name__ == '__main__':
    main()
