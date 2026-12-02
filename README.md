# Gestor de Tickets — API REST con Spring Boot y JWT

API REST de una mesa de ayuda: los usuarios reportan problemas (tickets), cada ticket pertenece a una categoría, un administrador cambia su estado y cualquiera con sesión puede comentar. Proyecto del curso **Desarrollo Web Integrado** (UTP).

## Flujos de negocio (proyecto final)

Tres flujos **distintos** implementados de punta a punta con **Angular + Spring Boot + Spring Data JPA**. Ninguno es un CRUD: cada uno tiene su propio ciclo de vida, reglas que dependen del rol y del estado, bloqueo optimista o restricciones únicas, y una transacción por paso.

| # | Flujo | Quién participa | Pantallas (Angular) | Backend |
|---|---|---|---|---|
| 1 | **Solicitud de requerimiento con aprobación** (pedir un equipo, licencia o acceso) | Solicitante y mesa de ayuda | `solicitud-nueva`, `solicitudes` (Aprobaciones), `solicitud-detalle` | `ServiceRequestService` |
| 2 | **Atención de un ticket** (registro con SLA → asignación → resolución → conformidad) | Solicitante, mesa de ayuda (ADMIN), técnico (AGENT) | `ticket-nuevo`, `tickets` (Mi bandeja), `ticket-detalle` | `TicketService`, `TicketWorkflowService` |
| 3 | **Encuesta de satisfacción y seguimiento** | Solicitante, mesa de ayuda; el técnico ve sus resultados | `ticket-detalle` (encuesta), `satisfaccion` | `SurveyService` |

### Flujo 1 · Solicitud de requerimiento con aprobación

```
 solicitante --registra--> [PENDING] --aprueba (ADMIN)--> [APPROVED] --genera--> ticket OPEN (entra al flujo 2)
                               |
                               +--rechaza con motivo (ADMIN)--> [REJECTED]
                               +--retira (solicitante)--------> [CANCELLED]
```

- La solicitud nace `PENDING`; el solicitante sale del token. Justificación de al menos 20 caracteres y costo ≥ 0.
- **Aprobar** (solo ADMIN): nadie aprueba **su propia** solicitud (403); si el costo supera **S/ 1 500** el comentario del aprobador es obligatorio (400); el aprobador elige la **prioridad** y una **categoría activa**; en la misma transacción se **genera un ticket** a nombre del solicitante y queda enlazado (`ticket_id` único).
- **Rechazar** (solo ADMIN) exige motivo; **cancelar** solo el solicitante.
- Una solicitud se decide **una sola vez**: aprobar, rechazar o cancelar una que ya no está `PENDING` responde 409.

### Flujo 2 · Atención de un ticket

```
 [OPEN] --asignar técnico (ADMIN)--> [IN_PROGRESS] --registrar solución (técnico asignado)--> [RESOLVED]
                                          ^                                                     |
                                          +---------- rechazar con motivo (solicitante) --------+
                                                                                                |
                                                      aceptar (solicitante) --> [CLOSED] <------+
```

- **Registro:** la categoría debe existir y estar **activa**; el creador sale del token; nace `OPEN` con su **fecha límite** según la prioridad (HIGH 4 h, MEDIUM 24 h, LOW 72 h).
- **Asignación:** solo ADMIN; solo a usuarios con rol técnico; `OPEN` → `IN_PROGRESS`; permite reasignar; bandeja del técnico (`?mine=true`).
- **Resolución y conformidad:** solo el técnico asignado (o ADMIN) resuelve; solo el creador acepta (→ `CLOSED`) o rechaza **con motivo** (→ `IN_PROGRESS`, `reopenCount + 1`); el SLA queda cumplido o incumplido.
- Cada paso guarda una fila en `ticket_history`. Las reglas viven en `Ticket` y en `TicketStatus.next()`.

### Flujo 3 · Encuesta de satisfacción y seguimiento

```
 ticket CLOSED --solicitante califica 1..5--> encuesta
                                                | nota 3..5 -> fin
                                                | nota 1..2 -> seguimiento pendiente --ADMIN registra la acción--> hecho
```

- Solo se califican tickets `CLOSED`, solo **el solicitante**, **una vez** (409 la segunda; `ticket_id` único en la base) y dentro de los **7 días** posteriores al cierre.
- La encuesta evalúa al **técnico que atendió** el ticket. Con nota 1 o 2 el comentario es obligatorio y se abre un **seguimiento**.
- La mesa de ayuda registra el seguimiento **una sola vez**. La página *Satisfacción* muestra el **promedio por técnico**, calculado con una consulta JPQL con `count`, `avg` y `sum`.
- La calificación y el seguimiento también quedan en el historial del ticket.

Todas las reglas de negocio violadas responden **409** (`title: "Regla de negocio"`); si el paso le corresponde a otra persona, **403**; si faltan datos, **400**.

La API está versionada (`/api/v1`), protegida con tokens JWT, con los usuarios y roles guardados en base de datos, migraciones con Flyway, auditoría de fechas, paginación, bloqueo optimista y pruebas unitarias y de integración.

## Tecnologías

| Qué | Versión |
|---|---|
| Java | 25 |
| Spring Boot (Web MVC, Data JPA, Security, Validation) | 4.1.1 |
| Gradle (wrapper incluido) | 9.7.1 |
| JJWT | 0.12.6 |
| PostgreSQL (Neon) + Flyway | — |
| JUnit 5, Mockito, MockMvc, H2 (solo pruebas) | — |

## Operaciones REST

Todas las rutas van bajo el prefijo `/api/v1`.

| # | Método y ruta | Controlador | Quién puede | Qué hace |
|---|---|---|---|---|
| 1 | `POST /auth/login` | `AuthController` | Cualquiera | Comprueba credenciales y entrega un token |
| 2 | `POST /users` | `UserController` | Solo ADMIN | Crea un usuario con su rol |
| 3 | `GET /categories` | `CategoryController` | Con token | Lista las categorías |
| 4 | `POST /categories` | `CategoryController` | Solo ADMIN | Crea una categoría |
| 5 | `GET /tickets` | `TicketController` | Con token | Lista paginada (`?status=&mine=&page=&size=&sort=`) |
| 6 | `GET /tickets/{id}` | `TicketController` | Con token | Devuelve un ticket |
| 7 | `POST /tickets` | `TicketController` | Con token | Crea un ticket a nombre del dueño del token |
| 8 | `PUT /tickets/{id}/status` | `TicketController` | Solo ADMIN | Cambia el estado (con control de versión) |
| 9 | `GET /tickets/{ticketId}/comments` | `CommentController` | Con token | Lista los comentarios de un ticket |
| 10 | `POST /tickets/{ticketId}/comments` | `CommentController` | Con token | Agrega un comentario |
| 11 | `PUT /tickets/{id}/assignment` | `TicketController` | Solo ADMIN | Flujo 2 (asignación): asigna o reasigna el técnico |
| 12 | `PUT /tickets/{id}/resolution` | `TicketController` | AGENT asignado o ADMIN | Flujo 2 (resolución): registra la solución |
| 13 | `PUT /tickets/{id}/confirmation` | `TicketController` | El solicitante | Flujo 2 (resolución): acepta (cierra) o rechaza (reabre) |
| 14 | `GET /tickets/{id}/history` | `TicketController` | Con token | Historial del ticket (los 3 flujos) |
| 15 | `GET /users/agents` | `UserController` | Solo ADMIN | Técnicos para el combo de asignación |
| 16 | `GET /requests?status=&page=&size=` | `ServiceRequestController` | Con token | Flujo 1: lista paginada en orden de llegada. ADMIN ve todas; los demás, solo las suyas |
| 17 | `GET /requests/{id}` | `ServiceRequestController` | ADMIN o el solicitante | Flujo 1: detalle de una solicitud |
| 18 | `POST /requests` | `ServiceRequestController` | Con token | Flujo 1: registra una solicitud `PENDING` |
| 19 | `PUT /requests/{id}/approval` | `ServiceRequestController` | Solo ADMIN | Flujo 1: aprueba y genera el ticket |
| 20 | `PUT /requests/{id}/rejection` | `ServiceRequestController` | Solo ADMIN | Flujo 1: rechaza con motivo |
| 21 | `PUT /requests/{id}/cancellation` | `ServiceRequestController` | El solicitante | Flujo 1: retira la solicitud |
| 22 | `POST /tickets/{ticketId}/survey` | `SurveyController` | El solicitante | Flujo 3: califica un ticket cerrado |
| 23 | `GET /tickets/{ticketId}/survey` | `SurveyController` | Con token | Flujo 3: la encuesta del ticket (204 si no hay) |
| 24 | `GET /surveys?pending=&page=&size=` | `SurveyController` | ADMIN o AGENT | Flujo 3: encuestas paginadas, las más recientes primero (un técnico ve las suyas) |
| 25 | `GET /surveys/summary` | `SurveyController` | ADMIN o AGENT | Flujo 3: promedio por técnico |
| 26 | `PUT /surveys/{id}/follow-up` | `SurveyController` | Solo ADMIN | Flujo 3: registra el seguimiento de una nota baja |

### Objetos que se transmiten

| Objeto | Atributos |
|---|---|
| Usuario | `id`, `username`, `fullName`, `email`, `roles` |
| Categoría | `id`, `name`, `description`, `active` |
| Ticket | `id`, `title`, `description`, `status`, `priority`, `category`, `creator`, `version`, `createdAt`, `updatedAt`, `assignee`, `dueAt`, `slaStatus`, `resolution`, `resolvedAt`, `closedAt`, `reopenCount` |
| Historial | `id`, `action`, `fromStatus`, `toStatus`, `actor`, `note`, `createdAt` |
| Comentario | `id`, `content`, `author`, `ticketId`, `createdAt` |

### Códigos de respuesta

| Código | Significa |
|---|---|
| 200 / 201 | Correcto / creado |
| 400 | Datos inválidos (validación, enum desconocido, orden no permitido) |
| 401 | Sin token, token inválido o login incorrecto |
| 403 | Con token, pero sin el rol necesario |
| 404 | El recurso no existe |
| 409 | Ya existe, cambió desde que se leyó (bloqueo optimista) o viola una regla de negocio |

Los errores usan el formato estándar `ProblemDetail` (RFC 9457): `status`, `title`, `detail`, `instance`.

## Seguridad

- **JWT**: `POST /auth/login` cambia usuario y contraseña por un token firmado (HS256) que dura 60 minutos. Cada petición lo envía en la cabecera `Authorization: Bearer <token>` y `JwtAuthenticationFilter` lo verifica.
- **Usuarios desde base de datos**: tablas `users`, `roles` y `user_roles`; `CustomUserDetailsService` los carga en cada petición.
- **Contraseñas con BCrypt**: nunca se guarda ni se devuelve la contraseña, solo su hash.
- **Roles**: `@PreAuthorize("hasRole('ADMIN')")` protege las operaciones de administrador.
- **Sin sesiones** (`STATELESS`) y con los secretos fuera del código (archivo `.env`, que no se sube a git).

## Arquitectura

```
Cliente (curl, Postman, frontend)
   │  HTTP + JSON
   ▼
Filtros de Spring Security        security/JwtAuthenticationFilter, SecurityConfig
   ▼
Controlador                       controller/*Controller   (solo HTTP)
   ▼
Servicio                          service/*Service         (reglas y transacciones)
   ▼
Repositorio                       repository/*Repository   (Java → SQL)
   ▼
Entidad  ⇄  tabla en PostgreSQL   model/*  ⇄  db/migration/V*.sql (Flyway)

Errores: cualquier capa lanza una excepción → exception/GlobalExceptionHandler la convierte en JSON
```

```
src/main/java/pe/edu/utp/tickets/
├── config/       ApiPaths, JpaAuditingConfig
├── controller/   Auth, User, Category, Ticket, Comment
├── dto/          *Request (entra) y *Response (sale), PageResponse
├── exception/    excepciones del dominio y GlobalExceptionHandler
├── model/        entidades y enums
├── repository/   interfaces de Spring Data JPA
├── security/     JwtService, JwtAuthenticationFilter, SecurityConfig, ...
└── service/      reglas del negocio
src/main/resources/db/migration/
├── V1__create_schema.sql        tablas e índices
├── V2__insert_seed_data.sql     roles, 2 usuarios y 3 categorías
└── V3__business_processes.sql   SLA, técnico asignado, solución, historial, rol AGENT y usuario carlos
```

## Cómo ejecutarlo

Requisitos: JDK 25 y una base PostgreSQL vacía (por ejemplo, en [Neon](https://neon.tech)).

1. Crea la base de datos:

   ```sql
   CREATE DATABASE tickets;
   ```

2. Copia la plantilla de secretos y complétala:

   ```bash
   cp .env.example .env
   openssl rand -base64 48   # pega el resultado en JWT_SECRET
   ```

   ```properties
   DB_URL=jdbc:postgresql://TU_HOST/tickets?sslmode=require
   DB_USERNAME=TU_USUARIO
   DB_PASSWORD=TU_PASSWORD
   JWT_SECRET=LO_QUE_IMPRIMIO_OPENSSL
   ```

3. Arranca la aplicación:

   ```bash
   ./gradlew bootRun
   ```

   En el primer arranque Flyway crea las tablas y carga los datos de demostración. La API queda en `http://localhost:8080/api/v1`.

> Arráncala con `./gradlew bootRun`. Si la ejecutas desde el botón *Run* de un IDE que no compile con el flag `-parameters`, las rutas con `@PathVariable` o `@RequestParam` responden 500.

### Usuarios de demostración

| Usuario | Contraseña | Rol |
|---|---|---|
| `admin` | `admin123` | ADMIN |
| `ana` | `ana123` | USER (solicitante) |
| `carlos` | `carlos123` | AGENT (técnico, migración `V3`) |

Son datos de ejemplo de la migración `V2`: cámbialos antes de publicar la API.

### Frontend (Angular)

```bash
cd angular-tickets
npm install        # solo la primera vez
npx ng serve       # http://localhost:4200
```

El frontend llama a `http://localhost:8080/api/v1` (constante `URL_API` en `servicios/auth-rest.ts`), así que el puerto 8080 debe estar libre para el backend.

**Demostración de los flujos:**

1. **Requerimiento:** `ana` entra a *Solicitudes* y pide una laptop de S/ 3 200 → `admin` la revisa en *Aprobaciones*, la aprueba con comentario y se genera un ticket que continúa en el flujo 2.
2. **Atención:** el ticket generado (o uno nuevo que `ana` registre) sigue el flujo: `admin` lo asigna a `carlos` → `carlos` lo ve en *Mi bandeja* y registra la solución → `ana` la acepta o la rechaza con motivo.
3. **Satisfacción:** con el ticket cerrado, `ana` lo califica con estrellas (con 1 o 2 debe comentar) → `admin` registra el seguimiento en *Satisfacción*, donde también ve el promedio por técnico.

## Probar a mano

```bash
API=http://localhost:8080/api/v1
JSON='Content-Type: application/json'

# Iniciar sesión y guardar el token
TOKEN=$(curl -s -X POST $API/auth/login -H "$JSON" \
  -d '{"username":"admin","password":"admin123"}' | sed -E 's/.*"token":"([^"]+)".*/\1/')

# Crear un ticket
curl -s -X POST $API/tickets -H "Authorization: Bearer $TOKEN" -H "$JSON" \
  -d '{"title":"La PC no enciende","description":"Presiono el botón y no pasa nada","priority":"HIGH","categoryId":1}'

# Listar con paginación, filtro y orden
curl -s "$API/tickets?status=OPEN&page=0&size=5&sort=createdAt,desc" -H "Authorization: Bearer $TOKEN"

# Cambiar el estado enviando la versión que se leyó (bloqueo optimista)
curl -s -X PUT $API/tickets/1/status -H "Authorization: Bearer $TOKEN" -H "$JSON" \
  -d '{"status":"IN_PROGRESS","version":0}'

# Comentar
curl -s -X POST $API/tickets/1/comments -H "Authorization: Bearer $TOKEN" -H "$JSON" \
  -d '{"content":"Revisaremos la fuente de poder"}'
```

Repetir el `PUT` con la misma `version` responde **409**: otra persona (tú mismo, un momento antes) ya modificó el ticket.

## Pruebas

```bash
./gradlew cleanTest test
```

Son **83 pruebas**: 22 unitarias (servicios con Mockito y reglas de las entidades `Ticket`, `ServiceRequest` y `SatisfactionSurvey`, sin levantar Spring), 60 de integración (aplicación completa con MockMvc y H2 en memoria) y `contextLoads`. Por flujo:

- Flujo 1: `RequestApprovalFlowTest` (CP-40 a CP-50 y CP-59, paginación) y `model/RequestAndSurveyRulesTest` (UT-17 a UT-19).
- Flujo 2: `BusinessProcessesTest` (CP-22 a CP-39) y `model/TicketTest` (UT-10 a UT-16).
- Flujo 3: `SatisfactionSurveyFlowTest` (CP-51 a CP-58 y CP-60, paginación) y `model/RequestAndSurveyRulesTest` (UT-20 a UT-22). No necesitan la aplicación corriendo ni conexión a la base real.

```bash
./gradlew test --tests '*ServiceTest'      # solo las unitarias
open build/reports/tests/test/index.html   # informe web
```

### Casos de prueba de integración (2 por servicio REST)

| ID | Servicio | Entrada | Salida esperada | Verificación |
|---|---|---|---|---|
| CP-01 | `POST /auth/login` | `admin` / `admin123` | 200 y un token | El dueño del token es `admin` |
| CP-02 | `POST /auth/login` | `admin` / contraseña incorrecta | 401 | `detail` lo explica; no hay token |
| CP-03 | `POST /users` | Token de admin + datos de `luis` | 201 y el usuario | Sin contraseña en la respuesta; hash BCrypt en la base |
| CP-04 | `POST /users` | Token de ana + los mismos datos | 403 | `luis` no existe en la base |
| CP-05 | `GET /categories` | Token de ana | 200 y la lista | 1 categoría con sus 4 atributos |
| CP-06 | `GET /categories` | Sin token | 401 | El código es 401 |
| CP-07 | `POST /categories` | Token de admin + "Redes" | 201 y la categoría | `active` es `true`; la base tiene 2 |
| CP-08 | `POST /categories` | Token de admin + nombre vacío | 400 | `errors.name` existe; la base sigue con 1 |
| CP-09 | `GET /tickets` | Token de ana | 200 y la página | 1 elemento, página 0, tamaño 20, total 1 |
| CP-10 | `GET /tickets?status=CLOSED` | Token de ana + filtro | 200 y página vacía | 0 elementos, total 0 |
| CP-11 | `GET /tickets/{id}` | Token de ana + id existente | 200 y el ticket | Sus 10 atributos |
| CP-12 | `GET /tickets/{id}` | Token de ana + id inexistente | 404 | `detail` nombra el id |
| CP-13 | `POST /tickets` | Token de ana + ticket válido | 201 y el ticket | `OPEN`, versión 0, creador `ana`; la base tiene 2 |
| CP-14 | `POST /tickets` | Token de ana + título vacío | 400 | `errors.title` existe; la base sigue con 1 |
| CP-15 | `PUT /tickets/{id}/status` | Token de admin + `IN_PROGRESS` + versión 0 | 200 y el ticket | Versión 1; en la base el estado es `IN_PROGRESS` |
| CP-16 | `PUT /tickets/{id}/status` | Token de ana + `CLOSED` | 403 | En la base sigue `OPEN` |
| CP-17 | `GET /tickets/{ticketId}/comments` | Token de admin + ticket con 1 comentario | 200 y la lista | 1 comentario con sus 5 atributos |
| CP-18 | `GET /tickets/{ticketId}/comments` | Token de admin + id inexistente | 404 | El código es 404 |
| CP-19 | `POST /tickets/{ticketId}/comments` | Token de admin + texto | 201 y el comentario | Autor `admin`; 1 comentario en la base |
| CP-20 | `POST /tickets/{ticketId}/comments` | Token de admin + texto vacío | 400 | No hay comentarios en la base |
| CP-21 | `PUT /tickets/{id}/status` | Token de admin + `CLOSED` + versión 99 | 409 | En la base sigue `OPEN` |

### Casos de prueba unitarios

| ID | Clase y método | Condición | Resultado esperado |
|---|---|---|---|
| UT-01 | `CategoryService.create` | El nombre no existe | Guarda y devuelve la categoría activa |
| UT-02 | `CategoryService.create` | El nombre ya existe | `DuplicateResourceException`; no guarda |
| UT-03 | `UserService.create` | Usuario nuevo | Lo que se guarda es el hash, no la contraseña |
| UT-04 | `UserService.create` | El username ya existe | `DuplicateResourceException`; no guarda |
| UT-05 | `TicketService.create` | Datos válidos | Ticket `OPEN` a nombre del usuario recibido |
| UT-06 | `TicketService.create` | La categoría no existe | `InvalidRequestException`; no guarda |
| UT-07 | `TicketService.changeStatus` | La versión coincide | Cambia el estado y guarda |
| UT-08 | `TicketService.changeStatus` | La versión es antigua | `ConflictException`; el estado no cambia |
| UT-09 | `TicketService.findAll` | Orden por un atributo no permitido | `InvalidRequestException`; no consulta la base |

## Modelo de datos

```
roles ──< user_roles >── users ──────────────┐
                            │                │
                            │ crea           │ escribe
                            ▼                ▼
       categories ──<    tickets    ──<   comments
                          │  │  │
                          │  │  └──< ticket_history          (flujo 2: cada paso)
                          │  └──── service_requests (0..1)   (flujo 1: la solicitud que generó el ticket)
                          └─────── satisfaction_surveys (0..1) (flujo 3: una encuesta por ticket)
```

`A ──< B` significa "un A tiene muchos B".
