import os
import json
import time
import hmac
import hashlib
import base64


ROLES_PERMITIDOS = {
    "ADMIN",
    "MEDICO",
    "FARMACEUTICO",
    "SERVICIO_RESERVAS"
}


def decodificar_base64(valor):

    padding = "=" * (-len(valor) % 4)

    return base64.urlsafe_b64decode(valor + padding)


def validar_token(token):

    secret = os.environ["JWT_SECRET"].encode("utf-8")

    if len(secret) < 32:
        raise ValueError("Clave JWT invalida")

    partes = token.split(".")

    if len(partes) != 3:
        return False

    header, payload, firma = partes

    encabezado = json.loads(
        decodificar_base64(header)
    )

    if encabezado.get("alg") != "HS256":
        return False

    contenido = f"{header}.{payload}".encode("utf-8")

    firma_esperada = hmac.new(
        secret,
        contenido,
        hashlib.sha256
    ).digest()

    firma_recibida = decodificar_base64(firma)

    if not hmac.compare_digest(
        firma_esperada,
        firma_recibida
    ):
        return False

    claims = json.loads(
        decodificar_base64(payload)
    )

    if claims.get("iss") != "recetaya-auth":
        return False

    ahora = time.time()

    if claims["exp"] <= ahora:
        return False

    if claims.get("nbf", 0) > ahora:
        return False

    if not claims.get("sub"):
        return False

    if claims.get("rol") not in ROLES_PERMITIDOS:
        return False

    return True


def lambda_handler(event, context):

    try:

        headers = {
            clave.lower(): valor
            for clave, valor in
            (event.get("headers") or {}).items()
        }

        authorization = headers.get(
            "authorization", ""
        )

        partes = authorization.split()

        if len(partes) != 2:
            return {"isAuthorized": False}

        if partes[0].lower() != "bearer":
            return {"isAuthorized": False}

        token = partes[1]

        return {
            "isAuthorized": validar_token(token)
        }

    except Exception:

        return {"isAuthorized": False}
