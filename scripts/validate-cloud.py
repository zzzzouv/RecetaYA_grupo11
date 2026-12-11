#!/usr/bin/env python3
"""Read-only checks of the AWS resources used by RecetaYA."""
import os
import json
import subprocess


def require(condition, message):
    if not condition:
        raise SystemExit('ERROR: ' + message)


def aws(*args):
    result = subprocess.run(['aws', *args, '--region', os.environ.get('AWS_REGION', 'us-east-1'),
                             '--output', 'json', '--no-cli-pager'], capture_output=True, text=True)
    require(result.returncode == 0, f'AWS CLI falló: {args[0]} {args[1]}; revisar IAM y región')
    return json.loads(result.stdout)


def main():
    require(os.getenv('RESERVA_MODE') == 'sqs', 'RESERVA_MODE debe ser sqs')
    url = os.getenv('SQS_QUEUE_URL', '')
    require(url.startswith('https://') and 'REEMPLAZAR' not in url, 'Configurar SQS_QUEUE_URL real')
    attrs = aws('sqs', 'get-queue-attributes', '--queue-url', url, '--attribute-names', 'QueueArn', 'VisibilityTimeout')['Attributes']
    print('OK SQS:', attrs['QueueArn'])
    functions = []
    for variable, default in [('RESERVA_LAMBDA_NAME', 'recetaya-reserva-stock'), ('AUTHORIZER_LAMBDA_NAME', 'recetaya-jwt-authorizer')]:
        fn = aws('lambda', 'get-function-configuration', '--function-name', os.getenv(variable, default),
                 '--query', '{FunctionArn:FunctionArn,State:State,LastUpdateStatus:LastUpdateStatus,Timeout:Timeout}')
        require(fn['State'] == 'Active' and fn['LastUpdateStatus'] == 'Successful', f'{variable} no está lista')
        functions.append(fn)
        print('OK Lambda:', fn['FunctionArn'])
    reserve, author = functions
    require(int(attrs['VisibilityTimeout']) >= 6 * reserve['Timeout'], 'Visibilidad SQS insuficiente para timeout Lambda')
    mappings = aws('lambda', 'list-event-source-mappings', '--function-name', reserve['FunctionArn'], '--event-source-arn', attrs['QueueArn'])['EventSourceMappings']
    require(any(m['State'] == 'Enabled' and 'ReportBatchItemFailures' in m.get('FunctionResponseTypes', []) for m in mappings), 'Falta mapping Enabled con ReportBatchItemFailures')
    print('OK asociación SQS/Lambda')
    api_id = os.getenv('API_ID')
    if not api_id:
        candidates = [a for a in aws('apigatewayv2', 'get-apis')['Items'] if a['Name'] == os.getenv('API_NAME', 'recetaya-api')]
        require(len(candidates) == 1, 'Configurar API_ID: nombre inexistente o ambiguo')
        api_id = candidates[0]['ApiId']
    api = aws('apigatewayv2', 'get-api', '--api-id', api_id)
    require(api['ProtocolType'] == 'HTTP', 'API debe ser HTTP')
    authorizers = aws('apigatewayv2', 'get-authorizers', '--api-id', api_id)['Items']
    ids = {a['AuthorizerId'] for a in authorizers if a['AuthorizerType'] == 'REQUEST' and ('/functions/' + author['FunctionArn'] + '/invocations') in a.get('AuthorizerUri', '')}
    require(bool(ids), 'Falta authorizer vinculado a Lambda JWT')
    routes = aws('apigatewayv2', 'get-routes', '--api-id', api_id)['Items']
    by_key = {r['RouteKey']: r for r in routes}
    login = 'POST /api/usuarios/login'
    require(login in by_key and by_key[login].get('AuthorizationType', 'NONE') == 'NONE', 'Login debe ser público')
    for resource in ('usuarios', 'recetas', 'inventario', 'dispensacion'):
        for path in (f'ANY /api/{resource}', f'ANY /api/{resource}/{{proxy+}}'):
            require(path in by_key, 'Falta ruta ' + path)
    for key, route in by_key.items():
        if key != login:
            require(route.get('AuthorizationType') == 'CUSTOM' and route.get('AuthorizerId') in ids, 'Ruta sin authorizer esperado: ' + key)
        require(bool(route.get('Target')), 'Ruta sin integración: ' + key)
    stages = aws('apigatewayv2', 'get-stages', '--api-id', api_id)['Items']
    require(any(s.get('AutoDeploy') for s in stages), 'No existe stage con AutoDeploy')
    print('OK API Gateway, rutas y authorizer:', api_id)
    print('OK RESERVA_MODE=sqs; validación de configuración completada')


if __name__ == '__main__':
    main()
