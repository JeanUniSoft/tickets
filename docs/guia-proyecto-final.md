# Guía de la defensa — Proyecto Final (Gestor de Tickets)

Rúbrica: **Flujos de negocio 12 pts** (3 flujos distintos, no CRUD, con Angular + Spring JPA) · **Conocimiento individual 6 pts** · **Presentación 2 pts** (sin problemas, clara, páginas uniformes).

| # | Flujo | Quién | Pantallas |
|---|---|---|---|
| 1 | **Solicitud de requerimiento con aprobación** | ana → admin | Solicitudes / Aprobaciones, Nueva solicitud, Detalle de la solicitud |
| 2 | **Atención de un ticket** | ana → admin → carlos → ana | Nuevo ticket, Tickets (Mi bandeja), Detalle del ticket |
| 3 | **Encuesta de satisfacción y seguimiento** | ana → admin (carlos ve sus resultados) | Detalle del ticket (encuesta), Satisfacción |

Los tres flujos se encadenan: el flujo 1 **genera** un ticket que entra al flujo 2, y cuando el flujo 2 termina (ticket cerrado) empieza el flujo 3.

## Antes de la clase (5 minutos)

1. **Libera el puerto 8080**: en tu Mac lo ocupa el contenedor Docker `web-productos-jean`. Ejecuta `docker stop web-productos-jean`; si no, el backend no arranca.
2. Backend: `./gradlew bootRun` (espera `Started TicketsApplication`). Las migraciones V3 y V4 ya están aplicadas en Neon.
3. Frontend: `cd angular-tickets && npx ng serve` → http://localhost:4200
4. Ten tres ventanas (una normal y dos de incógnito) con `ana`, `admin` y `carlos`.
5. Datos de ejemplo por si algo falla en vivo:
   - Ticket **#7**: flujo 2 completo (con una reapertura) y flujo 3 completo (nota 2, seguimiento registrado).
   - Solicitud **#1**: flujo 1 aprobado (S/ 3 200 con comentario) que generó el ticket **#8**, que espera asignación.

## Guion de la demo (≈ 8 min)

### Flujo 1 · Solicitud de requerimiento (genera el ticket)

| Paso | Usuario | Qué haces | Qué dices |
|---|---|---|---|
| 1 | ana | *Solicitudes* → *+ Nueva solicitud*: Equipo, "Monitor adicional", justificación, S/ 1 800 → *Enviar a aprobación* | "La solicitud nace **Pendiente**. El solicitante sale del token. Como cuesta más de S/ 1 500, el aprobador tendrá que justificar." |
| 2 | admin | *Aprobaciones* → *Revisar* → prioridad **Media**, categoría Hardware → *Aprobar* sin comentario | "El sistema no deja: más de S/ 1 500 exige comentario. Esa regla también está en el backend (400)." |
| 3 | admin | Escribe el comentario → *Aprobar y generar ticket* | "En **una transacción** la solicitud pasa a **Aprobada** y se **genera un ticket** a nombre de ana con la prioridad elegida. El ticket entra al flujo 2." |
| 4 | (opcional) | Crea otra solicitud y *Rechazar* con motivo | "Rechazar exige motivo. Una solicitud se decide una sola vez: si otro admin intenta aprobarla después, recibe 409." |

### Flujo 2 · Atención del ticket generado

| Paso | Usuario | Qué haces | Qué dices |
|---|---|---|---|
| 5 | admin | Clic en el ticket generado → *Asignar técnico* → carlos | "Solo la mesa de ayuda asigna, y solo a técnicos. El ticket pasa a **En atención**. La fecha límite se calculó por la prioridad (Media = 24 h)." |
| 6 | carlos | *Mi bandeja* → el ticket → *Solución aplicada* | "Solo el técnico asignado puede resolver. Pasa a **Resuelto**." |
| 7 | ana | *Rechazar y reabrir* sin motivo → error; con motivo → reabre | "El motivo es obligatorio; vuelve al mismo técnico y se cuenta la reapertura." |
| 8 | carlos → ana | Resolver de nuevo → *Aceptar y cerrar* | "Queda **Cerrado**, estado final. El SLA dice si se cumplió el plazo." |

### Flujo 3 · Encuesta de satisfacción y seguimiento

| Paso | Usuario | Qué haces | Qué dices |
|---|---|---|---|
| 9 | ana | En el mismo ticket cerrado aparece *Encuesta de satisfacción*: elige **2 estrellas** y envía sin comentario → error; con comentario → se guarda | "Solo el solicitante califica, solo tickets cerrados, una vez y dentro de 7 días. Con 1 o 2 el comentario es obligatorio y se abre un **seguimiento**." |
| 10 | admin | *Satisfacción* → "Solo las que esperan seguimiento" → *Registrar* → escribe la acción → *Registrar seguimiento* | "La mesa de ayuda registra qué hizo, una sola vez. Arriba está el **promedio por técnico**, calculado con una consulta JPQL (`count`, `avg`, `sum`)." |
| 11 | cualquiera | Bajar al **Historial** del ticket | "El historial muestra los 3 flujos: generado desde la solicitud, asignado, resuelto, cerrado, calificado y seguimiento." |

## ¿Por qué no son CRUD?

Un CRUD solo guarda lo que el usuario escribe. Estos flujos **deciden**:
- **Ciclo de vida propio** en cada uno: ticket `OPEN → IN_PROGRESS → RESOLVED → CLOSED`; solicitud `PENDING → APPROVED | REJECTED | CANCELLED`; encuesta: seguimiento `pendiente → hecho`. No se puede saltar ni repetir pasos.
- **Dependen de quién** hace cada paso: ADMIN asigna, aprueba y registra el seguimiento; solo el técnico asignado resuelve; solo el solicitante da la conformidad, cancela su solicitud o califica; nadie aprueba su propia solicitud.
- **Calculan datos** que el usuario no envía: fecha límite, estados, fechas, técnico evaluado, si requiere seguimiento, promedios.
- **Modifican varias tablas en una transacción**: aprobar = `service_requests` + `tickets` + `ticket_history`; calificar = `satisfaction_surveys` + `ticket_history`.

## Archivos por flujo (dónde está cada cosa)

| Flujo | Capa | Archivo | Qué explicar |
|---|---|---|---|
| 1 | Entidad | `model/ServiceRequest.java`, `RequestStatus.java`, `RequestType.java` | `approve`, `reject`, `cancel` pasan por `decide()`, que solo acepta `PENDING`; `requiresApprovalComment()` (> S/ 1 500); `linkTicket()`. |
| 1 | Servicio | `service/ServiceRequestService.java` | `approve()`: versión, no aprobar lo propio (403), comentario si es caro (400), categoría activa, crea el `Ticket` + historial y lo enlaza. |
| 1 | Repositorio | `ServiceRequestRepository.search()` | JPQL con filtros opcionales (`:requester is null or ...`) y `@EntityGraph`. |
| 1 | Controlador | `ServiceRequestController` | `GET/POST /requests`, `PUT /approval` y `/rejection` (ADMIN), `PUT /cancellation`; `isAdmin()` lee los roles del token. |
| 1 | Angular | `solicitudes`, `solicitud-nueva`, `solicitud-detalle`, `solicitudes-rest.ts` | Barra de avance, formulario de decisión (prioridad, categoría, comentario), *Retirar solicitud*. |
| 2 | Entidad | `model/Ticket.java`, `TicketStatus.java`, `Priority.java` | `assignTo`, `resolve`, `close`, `reopen`, `slaStatus`; `moveTo()` valida la transición y lanza `BusinessRuleException` → **409**. |
| 2 | Servicio | `TicketService.create()`, `TicketWorkflowService` | 1) busca, 2) compara la `version`, 3) comprueba quién es, 4) la entidad aplica la regla, 5) `saveAndFlush` + historial, todo `@Transactional`. |
| 2 | Controlador | `TicketController` | `POST /tickets`, `PUT /assignment` (ADMIN), `PUT /resolution` (AGENT/ADMIN), `PUT /confirmation`, `GET /history`, `GET ?mine=true`. |
| 2 | Angular | `ticket-nuevo`, `tickets`, `ticket-detalle` | `computed()` decide qué formulario mostrar (`puedeAsignar`, `puedeResolver`, `puedeConfirmar`); si recibe 409 recarga. |
| 3 | Entidad | `model/SatisfactionSurvey.java` | El constructor valida ticket `CLOSED` y plazo de 7 días; toma al técnico de `ticket.getAssignee()`; `followUpRequired = rating <= 2`; `registerFollowUp()` una sola vez. |
| 3 | Servicio | `service/SurveyService.java` | `answer()`: solo el creador (403), una sola vez (409), comentario con nota baja (400), historial `RATED`; `followUp()`: historial `FOLLOWED_UP`. |
| 3 | Repositorio | `SatisfactionSurveyRepository.summaryByAgent()` | JPQL con `count`, `avg`, `sum(case ...)`, `group by` y `select new` (constructor del DTO). |
| 3 | Controlador | `SurveyController` | `POST/GET /tickets/{id}/survey` (204 si no hay), `GET /surveys`, `GET /surveys/summary`, `PUT /surveys/{id}/follow-up`. |
| 3 | Angular | `ticket-detalle` (encuesta), `satisfaccion`, `encuestas-rest.ts` | Selector de estrellas con formulario reactivo; resumen por técnico; formulario de seguimiento. |
| Todos | Migraciones | `V3__business_processes.sql`, `V4__requests_and_surveys.sql` | Tablas nuevas con `CHECK`, `UNIQUE` (una encuesta por ticket, un ticket por solicitud) e índices en las claves foráneas. |
| Todos | Errores | `exception/GlobalExceptionHandler` | 409 regla de negocio, 403 si el paso es de otra persona, 400 validación. |
| Todos | Pruebas | `BusinessProcessesTest`, `RequestApprovalFlowTest`, `SatisfactionSurveyFlowTest`, `model/*Test` | `./gradlew test` → **83 pruebas**, todas en verde. |

## Preguntas probables y respuestas

**¿Por qué son flujos distintos y no uno solo?** — Cada uno tiene su propia entidad, su propio ciclo de vida y sus propios actores: el ticket (atención), la solicitud (aprobación) y la encuesta (satisfacción). Se conectan, pero se pueden usar por separado: una solicitud rechazada nunca llega al flujo 2, y un ticket puede cerrarse sin que nadie lo califique.

**¿Qué pasa si dos administradores aprueban la misma solicitud a la vez?** — Bloqueo optimista: el frontend envía la `version` que leyó. El segundo recibe 409 porque la versión ya cambió (y aunque coincidiera, `decide()` rechaza una solicitud que ya no está `PENDING`). Angular recarga y muestra el estado real.

**¿Cómo se garantiza que no se califique dos veces?** — En tres niveles: el servicio pregunta `existsByTicketId` (409), la entidad tiene `@OneToOne` con `unique = true` y la base tiene `UNIQUE (ticket_id)` en `satisfaction_surveys`.

**¿Por qué el aprobador no puede aprobar su propia solicitud?** — Separación de funciones: quien pide no debe autorizar su propio gasto. El servicio lo valida con `request.isRequestedBy(adminUsername)` → 403 (prueba CP-44).

**¿Qué hace aprobar por dentro?** — Una sola transacción: `request.approve()` (PENDING → APPROVED), `ticketRepository.save(new Ticket(...))` con la prioridad elegida y el solicitante como creador, una fila de historial `CREATED` y `request.linkTicket(ticket)`. Si algo falla, no queda ni la aprobación ni el ticket.

**¿Cómo se calcula el promedio por técnico?** — Con JPQL en `SatisfactionSurveyRepository.summaryByAgent()`: `count(s)`, `avg(s.rating)` y `sum(case when s.rating <= 2 then 1 else 0 end)`, agrupado por técnico. `select new` crea directamente el DTO `AgentSatisfactionResponse`, y su constructor compacto redondea a un decimal.

**¿Por qué las reglas están en la entidad y no en el servicio?** — Modelo de dominio rico: la entidad protege sus invariantes (un ticket no salta estados, una solicitud no se decide dos veces, una encuesta no se crea sobre un ticket abierto). El servicio orquesta: busca, valida permisos y guarda.

**Si el frontend oculta los botones, ¿para qué validar en el backend?** — Ocultar botones es solo usabilidad. Cualquiera puede llamar a la API con curl o Postman. La seguridad real está en `@PreAuthorize` y en las comprobaciones del servicio (`isAssignedTo`, `isCreatedBy`, `isRequestedBy`).

**¿Qué hace `@Transactional`?** — Todo lo de un paso se guarda junto: si falla el historial, se revierte el cambio. En las lecturas se usa `readOnly = true`.

**¿Los listados están paginados?** — Sí, los tres que crecen: `GET /tickets`, `GET /requests` y `GET /surveys` reciben `?page=&size=` y devuelven el mismo `PageResponse` (`content`, `page`, `size`, `totalElements`, `totalPages`). Por defecto 20 por página y nunca más de 100 (`spring.data.web.pageable.max-page-size=100`), así nadie puede pedir toda la tabla de una vez. En el repositorio la consulta devuelve `Page<T>` con un `countQuery` aparte, sin joins, para el total. En Angular, las tres pantallas usan el mismo componente `app-paginador` y el tipo genérico `Pagina<T>` (pruebas CP-59 y CP-60).

**¿Por qué en solicitudes y encuestas no se puede ordenar con `?sort=`?** — Porque el orden es una regla del negocio, no una preferencia: las aprobaciones se atienden por orden de llegada (las más antiguas primero) y las encuestas muestran lo más reciente. Si el cliente manda `sort`, `Paging.withFixedOrder` responde 400 en vez de ignorarlo en silencio. En `/tickets` sí se puede ordenar, pero solo por campos permitidos (`validateSort`).

**No se pagina** el historial, los comentarios, las categorías ni el resumen por técnico: son listas acotadas (de un ticket, un catálogo o un resultado agrupado).

**¿Qué es `@EntityGraph`?** — Le dice a JPA que traiga en la misma consulta las relaciones `LAZY` (solicitante, aprobador, ticket, técnico). Así se evita el problema N+1 al listar.

**¿Por qué migraciones V3 y V4 y no modificar la V1?** — Flyway ya aplicó las anteriores en la base; modificarlas rompe el checksum. Cada cambio de esquema es una migración nueva y versionada.

**¿Por qué `GET /tickets/{id}/survey` responde 204?** — Que un ticket no tenga encuesta no es un error, es un estado normal: 204 (sin contenido) le dice a Angular "aún no calificado" y muestra el formulario.
