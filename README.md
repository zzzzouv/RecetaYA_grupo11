
# RecetaYA - Microservicios

La solución está construida con una arquitectura basada en microservicios utilizando **Java, Spring Boot, Docker y AWS**.

## Integrantes

- Eduardo Cortes-Monroy Castro
- Juan Chigne Gutierrez

## Flujo de trabajo

El repositorio utiliza:

- `main`
- `develop` (integración mediante Pull Request).
- `feature/*` (ramas de desarrollo).

---

## Resumen del caso

RecetaYA es una cadena de farmacias que busca digitalizar el proceso de emisión, reserva y dispensación de recetas médicas.

El sistema permite:

- Registrar y autenticar usuarios.
- Emitir y consultar recetas médicas.
- Reservar stock de medicamentos.
- Dispensar recetas.
- Procesar reservas de manera síncrona o asíncrona.
- Proteger los endpoints mediante JWT y autorización por roles.

### Roles

- `ADMIN`: administración de usuarios.
- `MEDICO`: emisión y gestión de recetas.
- `FARMACEUTICO`: gestión de inventario y dispensación.
- `SERVICIO_RESERVAS`: comunicación interna de Lambda con los microservicios.

### Estados de una receta

- `PENDIENTE_RESERVA`: receta creada.
- `STOCK_RESERVADO`: medicamentos reservados correctamente.
- `SIN_STOCK`: inventario insuficiente.
- `DISPENSADA`: proceso finalizado.

---

## Arquitectura

El sistema está dividido en cuatro microservicios principales.

### MS-AUTH-01

Encargado de la gestión de usuarios y autenticación.

- CRUD de usuarios.
- Autenticación mediante JWT.
- Contraseñas protegidas con BCrypt.
- Autorización mediante roles.
- Creación inicial del administrador mediante variables de entorno.
- Manejo de errores y persistencia con H2.
- Puerto: `8081`
- URL base: `http://localhost:8081/api/usuarios`

### MS-REC-01

Encargado de la creación y gestión de recetas médicas.

- CRUD de recetas.
- Registro de medicamentos y cantidades.
- Estado inicial automático `PENDIENTE_RESERVA`.
- Consulta de recetas por estado.
- Validación de permisos mediante JWT.
- Publicación de solicitudes de reserva en Amazon SQS.
- Reintento automático de publicaciones pendientes.
- Validación de transiciones entre estados.
- Manejo de errores y persistencia con H2.
- Puerto: `8082`
- URL base: `http://localhost:8082/api/recetas`

### MS-INV-01

Encargado de la gestión de medicamentos e inventario.

- Gestión de medicamentos y stock por sucursal.
- Consulta de disponibilidad.
- Reserva de stock para recetas médicas.
- Prevención de reservas duplicadas mediante idempotencia.
- Control transaccional y bloqueo de registros durante las reservas.
- Descuento definitivo de stock tras dispensación.
- Manejo de errores y persistencia con H2.
- Puerto: `8083`
- URL base: `http://localhost:8083/api/inventario`

### MS-DISP-01

Encargado del proceso de dispensación de recetas.

- Registro y gestión de dispensaciones.
- Acceso exclusivo para el rol `FARMACEUTICO`.
- Validación de identidad mediante JWT.
- Validación del estado `STOCK_RESERVADO`.
- Comunicación autenticada con Recetas e Inventario.
- Actualización al estado `DISPENSADA`.
- Manejo de errores y persistencia con H2.
- Puerto: `8084`
- URL base: `http://localhost:8084/api/dispensaciones`

---

## Seguridad JWT

Se reemplazó la autenticación simulada mediante `X-ROLE` por autenticación real utilizando Spring Security y JWT con firma HS256.

Los microservicios validan la firma, vigencia, emisor y permisos del usuario.

### Iniciar sesión

POST `/api/usuarios/login`

```json
{
    "email": "admin@recetaya.cl",
    "contrasena": "TU_CONTRASENA"
}
```

El servicio devuelve un token JWT que debe enviarse en las solicitudes protegidas mediante la cabecera:

```text
Authorization: Bearer <TOKEN>
```

Los cuatro microservicios deben utilizar la misma variable `JWT_SECRET`.

Las contraseñas y claves JWT no deben almacenarse en el repositorio.

---

## Procesamiento asíncrono con Amazon SQS y AWS Lambda

El sistema admite dos modos de reserva:

- `sync`: comunicación directa entre Recetas e Inventario.
- `sqs`: procesamiento asíncrono mediante Amazon SQS y AWS Lambda.

### Flujo asíncrono

1. El médico emite una receta.
2. Recetas registra el estado `PENDIENTE_RESERVA`.
3. Se publica una solicitud de reserva en Amazon SQS.
4. AWS Lambda consume el mensaje y solicita la reserva a Inventario.
5. Inventario verifica y reserva los medicamentos disponibles.
6. Lambda actualiza la receta a `STOCK_RESERVADO` o `SIN_STOCK`.
7. El farmacéutico puede dispensar la receta reservada.

Se incorporó recuperación automática de publicaciones pendientes, prevención de reservas duplicadas y manejo de errores parciales en Lambda.

La función se encuentra en:

`lambda/reserva-stock/lambda_function.py`

---

## API Gateway

Se incorporaron scripts para configurar Amazon API Gateway como punto de entrada a los microservicios.

La protección se realiza mediante un Lambda Authorizer que valida los tokens JWT antes de permitir el acceso a las rutas protegidas.

El endpoint de login permanece público.

Archivos asociados:

- `scripts/setup-api-gateway.sh`
- `scripts/setup-api-authorizer.sh`
- `scripts/api-gateway.env.example`
- `lambda/jwt-authorizer/lambda_function.py`

Los microservicios mantienen sus propias validaciones de seguridad y autorización por roles.

---

## Guía de ejecución

### 1. Clonar el repositorio

```bash
git clone <URL_REPOSITORIO>
```

### 2. Compilar y validar

Desde la raíz del proyecto:

```bash
mvn clean verify
```

### 3. Configurar variables de entorno

En cada terminal que ejecutará un microservicio:

```bash
read -s -p "Clave JWT: " JWT_SECRET
echo
export JWT_SECRET
```

Utilizar la misma clave segura de al menos 32 caracteres ASCII en los cuatro servicios.

Para Autenticación, configurar adicionalmente:

```bash
export ADMIN_EMAIL=admin@recetaya.cl

read -s -p "Password administrador: " ADMIN_PASSWORD
echo
export ADMIN_PASSWORD
```

### 4. Levantar los microservicios

Ejecutar cada servicio en una terminal independiente, desde su directorio correspondiente:

| Microservicio | Directorio | Puerto |
|---|---|---|
| Auth | `ms-auth-01/auth` | 8081 |
| Recetas | `ms-rec-01/rec` | 8082 |
| Inventario | `ms-inv-01/inv` | 8083 |
| Dispensación | `ms-disp-01/disp` | 8084 |

```bash
mvn spring-boot:run
```

Por defecto se utiliza el modo de reserva síncrono y persistencia local con H2.

### 5. Pruebas con Postman

Las colecciones de endpoints se encuentran en el directorio `postman/`.

Importar las colecciones y actualizar las solicitudes protegidas para utilizar Bearer Token en lugar de `X-ROLE`.

---

## Variables de entorno

| Variable | Descripción |
|---|---|
| `JWT_SECRET` | Clave compartida para firmar y validar JWT. |
| `ADMIN_EMAIL` | Correo del administrador inicial. |
| `ADMIN_PASSWORD` | Contraseña del administrador inicial. |
| `RESERVA_MODE` | Modo de reserva: `sync` o `sqs`. |
| `AWS_REGION` | Región de AWS. |
| `SQS_QUEUE_URL` | URL de la cola SQS. |
| `SQS_ENDPOINT` | Endpoint opcional para emulación local. |
| `AUTH_SERVICE_URL` | URL del servicio de autenticación para Lambda. |
| `RECETAS_SERVICE_URL` | URL del servicio de recetas. |
| `INVENTARIO_SERVICE_URL` | URL del servicio de inventario. |
| `SERVICE_EMAIL` | Correo del usuario técnico de Lambda. |
| `SERVICE_PASSWORD` | Contraseña del usuario técnico. |

Se incluyen archivos `.env.example` como referencia de configuración.

---

## Docker Swarm

El archivo [docker-compose.yml](docker-compose.yml) define los cuatro microservicios y una red overlay para la comunicación interna.

Los servicios utilizan los nombres DNS de Swarm para comunicarse entre sí.

### Requisitos

- Docker Engine o Docker Desktop con Linux containers.
- Imágenes disponibles en los nodos del clúster.
- Variables de entorno de seguridad configuradas.

### 1. Construir las imágenes

```bash
bash scripts/build-images.sh
```

Imágenes generadas:

- `recetaya/auth:local`
- `recetaya/recetas:local`
- `recetaya/inventario:local`
- `recetaya/dispensacion:local`

### 2. Inicializar el manager

```bash
bash scripts/swarm-init-manager.sh
docker node ls
```

### 3. Añadir nodos worker

Ejecutar en cada equipo que será worker:

```bash
bash scripts/swarm-add-worker.sh <IP_MANAGER>:2377 <WORKER_TOKEN>
```

Los tokens de incorporación deben mantenerse privados.

### 4. Desplegar el stack

Configurar previamente `JWT_SECRET`, `ADMIN_EMAIL` y `ADMIN_PASSWORD`.

Para una prueba local:

```bash
export RESERVA_MODE=sync

bash scripts/swarm-deploy.sh recetaya
```

Comprobar el estado:

```bash
docker stack services recetaya
docker stack ps recetaya
```

### 5. Escalar servicios

Aumentar a tres réplicas de Recetas:

```bash
bash scripts/swarm-scale.sh recetas 3
```

Reducir a una réplica:

```bash
bash scripts/swarm-scale.sh recetas 1
```

Comprobar el escalamiento:

```bash
docker service ls
docker service ps recetaya_recetas
```

### Consideraciones de persistencia

Docker Swarm utiliza H2 en memoria para esta demostración académica.

Cada réplica tiene su propia base de datos, por lo que los datos no se comparten y se pierden al reiniciar los contenedores.

Para operaciones funcionales se recomienda mantener una réplica por servicio. Un entorno productivo requiere una base de datos compartida.

---

## CI/CD con GitHub Actions y AWS

El workflow [ci-cd.yml](.github/workflows/ci-cd.yml) automatiza:

1. Compilación y pruebas Maven.
2. Validación de funciones Python y scripts Bash.
3. Construcción y publicación de imágenes Docker privadas en GitHub Container Registry (GHCR).
4. Despliegue de los cuatro servicios en el Docker Swarm de AWS.

El job de pruebas se ejecuta en pull requests y pushes a las ramas indicadas.
El despliegue corre solo en pushes a `main`, `develop` o `docker`, después de pasar las pruebas.

El despliegue se ejecuta en un runner autoalojado instalado en el manager EC2. El runner publica
las imágenes privadas en GHCR utilizando el `GITHUB_TOKEN` de corta duración del workflow y
despliega con `--with-registry-auth`, permitiendo que el worker descargue sus imágenes. Auth,
Recetas e Inventario se ubican en el manager; Dispensación se ubica en el worker. Este flujo no
requiere ECR, credenciales AWS en GitHub ni acceso OIDC.

### Registrar el runner en el manager EC2

1. En GitHub abre **Settings → Actions → Runners → New self-hosted runner** y selecciona Linux
   x64.
2. En la sesión de Systems Manager del manager, permite al usuario del runner usar Docker:

   ```bash
   sudo usermod -aG docker ssm-user
   ```

   Cierra y abre una sesión nueva para que se aplique el grupo.
3. Sigue en la EC2 los comandos de descarga y configuración que GitHub muestra. Al configurar
   el runner, añade la etiqueta `recetaya-manager` con `--labels recetaya-manager`.
4. Instala e inicia el servicio del runner siguiendo las instrucciones de GitHub. Confirma que
   aparezca **Idle** en la lista de runners.
5. Crea `/etc/recetaya/deploy.env` en el manager con `JWT_SECRET` de al menos 32 bytes,
   `ADMIN_EMAIL`, `ADMIN_PASSWORD`, `RESERVA_MODE`, `AWS_REGION` y `SQS_QUEUE_URL`. Para operar
   temporalmente sin SQS, configura `RESERVA_MODE=sync`; al crear la cola, usa `RESERVA_MODE=sqs`
   y la URL real. Prepara el archivo desde la sesión de Systems Manager:

   ```bash
   sudo install -d -o ssm-user -g ssm-user -m 700 /etc/recetaya
   sudo -u ssm-user tee /etc/recetaya/deploy.env >/dev/null
   ```

   Ingresa las variables en formato `CLAVE='valor'` y termina la entrada con `Ctrl+D`. Después
   restringe los permisos:

   ```bash
   sudo chown ssm-user:ssm-user /etc/recetaya/deploy.env
   sudo chmod 600 /etc/recetaya/deploy.env
   ```

El pipeline espera que el endpoint protegido responda `401` sin JWT; esto confirma que el servicio
está accesible sin exponer credenciales en el workflow.

El runner tiene acceso al daemon Docker y al clúster Swarm. Por eso el job de despliegue no se
ejecuta en pull requests. Limita quién puede hacer push a `main`, `develop` y `docker`, y no
ejecutes código de pull requests no confiables en ese runner. No compartas el token temporal de
registro que GitHub entrega al configurar el runner.

---

## Configuración del entorno AWS

Configuración y validación cloud:

1. Configurar las instancias EC2 y el clúster Docker Swarm.
2. Registrar el runner autoalojado en el manager EC2 para el pipeline.
3. Crear la cola SQS y configurar sus permisos.
4. Desplegar Lambda de reservas y asociarla a SQS con `ReportBatchItemFailures`.
5. Crear el usuario técnico con rol `SERVICIO_RESERVAS`.
6. Desplegar Lambda Authorizer con la misma clave JWT de los microservicios.
7. Configurar API Gateway mediante una integración privada.
8. Desplegar y validar los servicios en manager y worker desde GHCR.

Los roles IAM deben limitarse a los recursos y operaciones necesarios.

Se recomienda configurar una cola de mensajes fallidos (DLQ), utilizar HTTPS y restringir el acceso directo a los microservicios para evitar el bypass de API Gateway.

---

## Pruebas realizadas

Se realizaron las siguientes validaciones locales:

- Compilación y pruebas Maven de los cuatro microservicios.
- Autenticación JWT y autorización por roles.
- Emisión, reserva y dispensación de recetas.
- Publicación de mensajes SQS mediante ElasticMQ.
- Recuperación automática de publicaciones fallidas.
- Ejecución local de Lambda de reservas.
- Prevención de reservas duplicadas.
- Manejo de stock insuficiente.
- Validación de tokens válidos, manipulados, expirados y roles no autorizados en Lambda Authorizer.
- Validación de sintaxis de scripts Bash y funciones Python.
- Construcción de las cuatro imágenes Docker.
- Despliegue local de los cuatro servicios en Docker Swarm.
- Escalamiento de Recetas de una a tres réplicas y retorno a una réplica.
- En AWS: CI/CD y despliegue de los cuatro servicios en Swarm.
- En AWS: flujo de reserva SQS → Lambda → Inventario con resultado `STOCK_RESERVADO`.

La integración de API Gateway y la nueva distribución de imágenes entre los nodos manager y worker
deben validarse en AWS después de actualizar el workflow.

---

## Tecnologías utilizadas

- Java 21
- Spring Boot 4.1.1
- Spring Security
- JWT y BCrypt
- Maven
- Spring Web
- Spring Data JPA
- Hibernate
- H2 Database
- Lombok
- Python
- Docker y Docker Swarm
- Amazon EC2
- Amazon ECR
- Amazon SQS
- AWS Lambda
- Amazon API Gateway
- AWS Systems Manager
- ElasticMQ
- GitHub Actions
- Postman
- Git y GitHub
