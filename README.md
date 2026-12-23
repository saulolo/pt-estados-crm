# estados-crm

Microservicio reactivo que registra los cambios de estado de los envíos de Cordela y los envía a un CRM
sin perderlos ni desordenarlos, aunque el CRM esté lento o caído.

El análisis del caso está en [docs/documento-tecnico.md](docs/documento-tecnico.md).

## Requisitos

- Java 21. Si no está instalado, Gradle intenta descargarlo.
- Nada más: la base (H2) y el CRM simulado corren dentro de la aplicación.

## Ejecutar

```bash
./gradlew bootRun        # Linux, macOS, Git Bash o PowerShell
```

Queda en `http://localhost:8081`. Para usar otro puerto, define la variable de entorno `SERVER_PORT`.

## Probar

```bash
./gradlew test
```

| Tipo | Clases | Qué verifican |
|---|---|---|
| Unitarias | `ShipmentStatusTest`, `ShipmentServiceImplTest`, `OutboxDispatcherImplTest`, `OutboxPropertiesTest` | Reglas de negocio, lotes, reintentos y pausas |
| De una capa | `ShipmentControllerTest`, `CrmClientTest`, `*RepositoryTest` | HTTP, tiempo de espera, encabezados y consultas |
| Integración | `StatusDeliveryIntegrationTest` | Flujo completo: endpoint, base, envío y CRM simulado |

## Demostración: el CRM se cae y se recupera

Los comandos son para Git Bash, Linux o macOS, con la aplicación encendida.

```bash
# 1. Apagar el CRM simulado
curl -X PUT localhost:8081/simulator/crm/mode/DOWN

# 2. Registrar dos cambios. Responden 202 aunque el CRM esté caído
curl -i -H "Content-Type: application/json" -d '{"status":"PICKED_UP","occurredAt":"2026-12-22T15:30:00Z"}' localhost:8081/api/v1/shipments/COR-001/status
curl -i -H "Content-Type: application/json" -d '{"status":"DELIVERED","occurredAt":"2026-12-22T16:30:00Z"}' localhost:8081/api/v1/shipments/COR-001/status

# 3. El servicio sigue sano y el CRM no ha recibido nada
curl localhost:8081/actuator/health/liveness
curl localhost:8081/simulator/crm/received

# 4. Encender el CRM. En unos 20 segundos llegan los dos, en orden: primero vence la espera del reintento
curl -X PUT localhost:8081/simulator/crm/mode/NORMAL
sleep 20
curl localhost:8081/simulator/crm/received

# 5. Intentar devolver el envío a "en camino": responde 409
curl -i -H "Content-Type: application/json" -d '{"status":"IN_TRANSIT","occurredAt":"2026-12-22T17:30:00Z"}' localhost:8081/api/v1/shipments/COR-001/status
```

El CRM simulado tiene tres modos: `NORMAL` (400 ms), `SLOW` (6 s) y `DOWN` (503). Además rechaza las guías que
empiezan por `INVALID`, para mostrar cómo se aísla un dato inválido.

## API

`POST /api/v1/shipments/{trackingNumber}/status`

| Respuesta | Cuándo |
|---|---|
| `202` | Cambio registrado, o repetido (no crea otro evento) |
| `400` | Faltan datos o no son válidos |
| `409` | El estado retrocede, u otra solicitud modificó el envío al mismo tiempo |

Estados, en orden: `PICKED_UP`, `AT_WAREHOUSE`, `IN_TRANSIT`, `AT_DESTINATION_CITY`, `OUT_FOR_DELIVERY`, `DELIVERED`.

## Cómo funciona

```text
POST → ShipmentController → ShipmentService ─┬─ shipment       ┐ una sola
                                             └─ outbox_event   ┘ transacción
                                                     │
OutboxScheduler (cada 5 s) → OutboxDispatcher ───────┘
                                  └→ CrmClient → CRM (lotes de hasta 200)
```

| Paquete | Contenido |
|---|---|
| `controller`, `service`, `repository`, `domain` | Capas del registro de estados y del envío |
| `client` | Cliente HTTP del CRM |
| `scheduler` | Ejecución periódica del envío |
| `config` | Propiedades y configuración |
| `exception` | Errores y su respuesta HTTP |
| `simulator` | CRM simulado, solo para demostración y pruebas |

## Configuración principal

| Propiedad | Valor | Motivo |
|---|---|---|
| `crm.timeout` | `10s` | Cubre los 6 s de hora pico, con margen |
| `outbox.batch-size` | `200` | Máximo por llamada del CRM |
| `outbox.max-concurrency` | `5` | De las 25 llamadas simultáneas que admite el CRM |
| `outbox.poll-interval` | `5s` | Casi tiempo real, sin agotar el límite diario |
| `outbox.retry-base-delay` / `retry-max-delay` | `5s` / `5m` | Espera creciente entre reintentos |

## Limitaciones conocidas

- **H2 en memoria:** los datos se pierden al apagar. En producción sería PostgreSQL.
- **Un solo proceso de envío activo:** con varias réplicas, solo una debe tener `outbox.enabled=true`.
- **Posibles duplicados en el CRM:** si el CRM procesa un lote pero su respuesta no llega, el lote se reenvía.
  Se repite el mismo estado y cada registro lleva un `eventId` para identificarlo.
- **Eventos `FAILED`:** el CRM rechazó sus datos. Quedan con el motivo en `last_error` y requieren revisión manual.
