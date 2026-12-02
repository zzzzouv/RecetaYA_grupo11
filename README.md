# RecetaYA - Microservicios

La solución está construida con una arquitectura basada en microservicios utilizando **Java y Spring Boot**.

## Integrantes

- Eduardo Cortes-Monroy Castro
- Juan Chigne Gutierrez

## Flujo de trabajo

El repositorio utiliza:

- `main`
- `develop` (los cambios se integran mediante Pull Request)
- `feature/*` (ramas de desarrollo)

---

## Resumen del caso

RecetaYa es una cadena de farmacias que busca digitalizar el proceso de emisión, reserva y dispensación de recetas médicas.

El sistema permite:

- Registrar usuarios con roles médicos y farmacéuticos.
- Emitir recetas médicas.
- Consultar recetas y sus medicamentos.
- Reservar stock de medicamentos.
- Dispensar recetas.
- Mantener separados los distintos procesos mediante microservicios.

Los roles principales son:

- `MEDICO`
- `FARMACEUTICO`

Las recetas se registran inicialmente con el estado:

`PENDIENTE_RESERVA`

---

## Arquitectura

El sistema está dividido en cuatro microservicios principales.

### MS-AUTH-01
Encargado de la gestión de usuarios, roles y autenticación simulada.

Funciones principales:

- CRUD de usuarios.
- Roles `MEDICO` y `FARMACEUTICO`.
- Login simulado.
- Validación de roles mediante `X-ROLE`.
- Manejo de errores.
- Persistencia con H2.
- Puerto: `8081`
- URL base: `http://localhost:8081/api/usuarios`

### MS-REC-01
Encargado de la creación y gestión de recetas médicas.

Funciones principales:

- CRUD de recetas.
- Registro de medicamentos y cantidades.
- Estado inicial automático `PENDIENTE_RESERVA`.
- Consulta de recetas por estado.
- Validación para que solo `MEDICO` pueda emitir recetas.
- Manejo de errores.
- Persistencia con H2.
- Puerto: `8082`
- URL base: `http://localhost:8082/api/recetas`

### MS-INV-01
Encargado de la gestión de medicamentos, stock y reserva de inventario.

Funciones principales:

- CRUD de medicamentos.
- Consulta de disponibilidad y stock por sucursal.
- Reserva de stock para recetas médicas.
- Descuento definitivo de stock tras dispensación.
- Manejo de errores.
- Persistencia con H2.
- Puerto: `8083`
- URL base: `http://localhost:8083/api/inventario`

### MS-DISP-01
Encargado del proceso de dispensación de recetas por parte del farmacéutico.

Funciones principales:

- Registro y gestión de dispensaciones de recetas médicas.
- Validación de rol mediante `X-ROLE` (solo `FARMACEUTICO`).
- Validación de estado de receta previa a dispensación (`STOCK_RESERVADO`).
- Cierre de ciclo: actualización a estado `DISPENSADA`.
- Manejo de errores.
- Persistencia con H2.
- Puerto: `8084`
- URL base: `http://localhost:8084/api/dispensaciones`

---

## Guía de Ejecución

### 1. Clonar el repositorio
git clone <URL>

### 2. Compilar y Validar
Desde la raíz del proyecto (~/RecetaYA_grupo11) ejecutar:
mvn clean test 
mvn clean package

### 3. Levantar los Microservicios
Ejecutar cada microservicio en una terminal independiente.

Ejemplo:
cd "ms-auth-01/auth" o "ms-rec-01/rec" etc..
./mvnw spring-boot:run

Repetir el proceso para cada microservicio.

#### Puertos
-ms-auth-01: 8081
-ms-rec-01: 8082
-ms-inv-01: 8083
-ms-disp-01: 8084

#### Configuración JDBC de cada servicio
-ms-auth-01: jdbc:h2:file:./data/authdb
-ms-rec-01: jdbc:h2:file:./data/recetasdb
-ms-inv-01: jdbc:h2:file:./data/inventariodb
-ms-disp-01: jdbc:h2:file:./data/dispensaciondb

La consola H2 de cada microservicio se encuentra en:
http://localhost:<puerto>/h2-console

### 4. Pruebas con Postman
Las colecciones de endpoints se encuentran organizadas por microservicio en el directorio postman/.

#### Cómo importarlas:
1. Abrir Postman.
2. Seleccionar Import.
3. Buscar y seleccionar el archivo .postman_collection.json correspondiente en el directorio postman/.
4. Importar cada una de las 4 colecciones.

---

## Tecnologías utilizadas

- Java 21
- Spring Boot 4.1.1
- Maven
- Spring Web
- Spring Data JPA
- Hibernate
- H2 Database
- Lombok
- Postman
- Git
- GitHub

---

## Docker Swarm

El archivo [docker-compose.yml](docker-compose.yml) define los cuatro microservicios y una red
overlay para la comunicación entre ellos. Para esta demostración local de Swarm, configura H2
en memoria en cada réplica; los datos son temporales y no se comparten entre réplicas.
Las llamadas entre microservicios usan los nombres DNS de Swarm (`inventario` y `recetas`);
al ejecutar directamente con Maven, se mantienen por defecto las URLs `localhost`.

La configuración en memoria permite escalar réplicas sin que varios procesos abran el mismo
archivo H2. Los datos se pierden al reiniciar una tarea. No es una configuración de persistencia
para producción; en un despliegue real se debe usar una base de datos compartida.

### Requisitos

- Docker Engine o Docker Desktop con Linux containers.
- Las imágenes locales deben estar disponibles en los nodos del clúster.

### 1. Construir las imágenes

Desde la raíz del repositorio:

```bash
bash scripts/build-images.sh
```

Las imágenes creadas son:

- `recetaya/auth:local`
- `recetaya/recetas:local`
- `recetaya/inventario:local`
- `recetaya/dispensacion:local`

### 2. Inicializar el nodo manager

Ejecutar en el equipo que será el primer manager:

```bash
bash scripts/swarm-init-manager.sh
```

El script muestra la dirección del manager y el token necesario para unir workers.
El estado del clúster se puede consultar con:

```bash
docker node ls
```

### 3. Añadir nodos worker

Ejecutar en cada equipo que será worker. Sustituir los valores mostrados por
`swarm-init-manager.sh`:

```bash
bash scripts/swarm-add-worker.sh <IP_MANAGER>:2377 <WORKER_TOKEN>
```

Para confirmar que los nodos están unidos:

```bash
docker node ls
```

Puede añadirse otro manager con:

```bash
docker swarm join-token manager
```

El comando resultante debe ejecutarse en el equipo que se desea convertir en manager.

### 4. Desplegar el stack

Desde un nodo manager:

```bash
bash scripts/swarm-deploy.sh
```

También puede desplegarse directamente con:

```bash
docker stack deploy -c docker-compose.yml recetaya
```

Comprobaciones:

```bash
docker stack services recetaya
docker stack ps recetaya
```

Los servicios quedan publicados en:

- Auth: `http://localhost:8081/api/usuarios`
- Recetas: `http://localhost:8082/api/recetas`
- Inventario: `http://localhost:8083/api/inventario`
- Dispensación: `http://localhost:8084/api/dispensaciones`

### 5. Escalar servicios

Ejemplo para aumentar a tres réplicas de recetas:

```bash
bash scripts/swarm-scale.sh recetas 3
```

Ejemplo para reducir a una réplica:

```bash
bash scripts/swarm-scale.sh recetas 1
```

Servicios admitidos por el script:

- `auth`
- `recetas`
- `inventario`
- `dispensacion`

Comprobación del escalado:

```bash
docker service ps recetaya_recetas
docker service ls
```

En esta demostración cada réplica tiene su propia base H2 en memoria. Comprueba disponibilidad
y escalado, pero no uses este modo para demostrar persistencia o consistencia de datos entre
réplicas.
