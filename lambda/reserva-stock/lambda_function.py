import json
import os
import logging

from urllib.request import Request, urlopen
from urllib.error import HTTPError

logger = logging.getLogger()
logger.setLevel(logging.INFO)


def solicitud_http(metodo, url, datos=None, token=None):

    headers = {
        "Content-Type": "application/json"
    }

    if token:
        headers["Authorization"] = f"Bearer {token}"

    body = None

    if datos is not None:
        body = json.dumps(datos).encode("utf-8")

    request = Request(
        url,
        data=body,
        headers=headers,
        method=metodo
    )

    with urlopen(request, timeout=10) as response:

        contenido = response.read().decode("utf-8")

        return json.loads(contenido) if contenido else None


def obtener_token():

    auth_url = os.environ["AUTH_SERVICE_URL"].rstrip("/")

    respuesta = solicitud_http(
        "POST",
        f"{auth_url}/api/usuarios/login",
        {
            "email": os.environ["SERVICE_EMAIL"],
            "contrasena": os.environ["SERVICE_PASSWORD"]
        }
    )

    if respuesta.get("rol") != "SERVICIO_RESERVAS":
        raise RuntimeError("Rol tecnico no autorizado")

    return respuesta["token"]


def procesar_reserva(mensaje, token):

    recetas_url = os.environ["RECETAS_SERVICE_URL"].rstrip("/")
    inventario_url = os.environ["INVENTARIO_SERVICE_URL"].rstrip("/")

    id_receta = mensaje["idReceta"]
    logger.info("Iniciando reserva de receta %s", id_receta)

    receta = solicitud_http(
        "GET",
        f"{recetas_url}/api/recetas/{id_receta}",
        token=token
    )

    estado_actual = receta["estado"]

    if estado_actual in (
        "STOCK_RESERVADO",
        "SIN_STOCK",
        "DISPENSADA"
    ):
        logger.info(
            "Receta %s ya procesada: %s",
            id_receta,
            estado_actual
        )
        return

    if estado_actual != "PENDIENTE_RESERVA":
        raise RuntimeError("Estado de receta inesperado")

    try:

        solicitud_http(
            "POST",
            f"{inventario_url}/api/inventario/reservas",
            datos=mensaje,
            token=token
        )

        nuevo_estado = "STOCK_RESERVADO"

    except HTTPError as error:

        if error.code == 409:
            nuevo_estado = "SIN_STOCK"
        else:
            raise

    solicitud_http(
        "PUT",
        f"{recetas_url}/api/recetas/{id_receta}/estado/{nuevo_estado}",
        token=token
    )

    logger.info(
        "Receta %s procesada correctamente: %s",
        id_receta,
        nuevo_estado
    )


def lambda_handler(event, context):

    mensajes_fallidos = []
    token = None

    for registro in event["Records"]:

        message_id = registro["messageId"]

        try:

            if token is None:
                token = obtener_token()

            mensaje = json.loads(registro["body"])

            procesar_reserva(mensaje, token)

        except Exception as error:

            logger.error(
                "Error procesando mensaje %s: %s",
                message_id,
                type(error).__name__
            )

            mensajes_fallidos.append({
                "itemIdentifier": message_id
            })

    return {
        "batchItemFailures": mensajes_fallidos
    }
