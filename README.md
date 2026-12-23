<div align="center">

# 📦 ESTADOS CRM

**Ningún estado perdido, ninguno en desorden.**
Microservicio reactivo que envía los cambios de estado de los envíos a un CRM, aunque el CRM esté lento o caído.

![Prueba técnica](https://img.shields.io/badge/prueba-técnica-ff006e?style=flat-square)
![Java](https://img.shields.io/badge/Java-21-f89820?style=flat-square&logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring_Boot-4.2.1-6db33f?style=flat-square&logo=springboot&logoColor=white)
![WebFlux](https://img.shields.io/badge/WebFlux-reactivo-00b8d4?style=flat-square)
![Gradle](https://img.shields.io/badge/Gradle-9.9.4-02303a?style=flat-square&logo=gradle&logoColor=white)
![Pruebas](https://img.shields.io/badge/pruebas-39-2ea44f?style=flat-square)

[![Documento técnico](https://img.shields.io/badge/Documento_técnico-PDF-b30b00?style=for-the-badge)](docs/documento-tecnico.pdf)
[![Ver la demo](https://img.shields.io/badge/Ver-la_demo-2ea44f?style=for-the-badge)](#-demo-el-crm-se-cae-y-se-recupera)

[El reto](#-el-reto) · [Funciones](#-funciones) · [Inicio rápido](#-inicio-rápido) · [Demo](#-demo-el-crm-se-cae-y-se-recupera) · [API](#-api) · [Pruebas](#-pruebas) · [Autor](#-autor)

</div>

---

## 🎯 El reto

Cordela, la empresa de envíos del caso, avisa a su CRM cada vez que un envío cambia de estado. Cuando el CRM se pone lento
o se cae, los cambios **se pierden, se duplican o llegan en desorden**.

**Estados CRM** es la parte de código de la prueba técnica. Primero guarda el cambio y después lo envía, como una libreta
de recados: cada recado se tacha solo cuando el CRM confirma. Este patrón se llama *outbox*.

| Lo que pide la prueba | Dónde está |
| :--- | :--- |
| Análisis, diseño, cálculos y prioridades | [Documento técnico (PDF)](docs/documento-tecnico.pdf) |
| Microservicio reactivo en Spring Boot | [`src/main`](src/main/java/co/cordela/estadoscrm) |
| CRM simulado | [`simulator/`](src/main/java/co/cordela/estadoscrm/simulator) |
| Errores, reintentos y duplicados | [`OutboxDispatcherImpl`](src/main/java/co/cordela/estadoscrm/service/impl/OutboxDispatcherImpl.java) y [`ShipmentServiceImpl`](src/main/java/co/cordela/estadoscrm/service/impl/ShipmentServiceImpl.java) |
| Pruebas unitarias y de integración | [Pruebas](#-pruebas) |
| Instrucciones para ejecutarlo | [Inicio rápido](#-inicio-rápido) |

---

## ✨ Funciones

<table>
  <tr>
    <td width="50%" valign="top">
      <h3>💾 No pierde cambios</h3>
      El estado y su aviso se guardan en una sola transacción. El aviso sigue pendiente hasta que el CRM lo recibe.
    </td>
    <td width="50%" valign="top">
      <h3>🔢 No los desordena</h3>
      De cada envío sale un solo aviso a la vez, siempre el más antiguo. Un estado que retrocede se rechaza.
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <h3>🔁 Reintenta con calma</h3>
      Si el CRM falla, espera cada vez más antes de insistir: de 5 segundos a 5 minutos.
    </td>
    <td width="50%" valign="top">
      <h3>👯 Reduce los duplicados</h3>
      Un estado repetido no crea otro aviso, y cada aviso lleva un <code>eventId</code> único.
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <h3>🚧 Aísla los datos malos</h3>
      Si el CRM rechaza un lote, lo divide hasta encontrar el aviso con el problema y envía los demás.
    </td>
    <td width="50%" valign="top">
      <h3>⚡ Nunca espera al CRM</h3>
      Responde apenas guarda el cambio. Con el CRM caído, el servicio sigue sano.
    </td>
  </tr>
</table>

---

## 🚀 Inicio rápido

Solo necesitas **Java 21**. La base de datos y el CRM simulado corren dentro de la aplicación.

1. **Clona** el proyecto:
   ```bash
   git clone https://github.com/saulolo/pt-estados-crm.git
   cd pt-estados-crm
   ```
2. **Enciéndelo**:
   ```bash
   ./gradlew bootRun
   ```
3. **Comprueba** que responde `{"status":"UP"}`:
   ```bash
   curl localhost:8081/actuator/health/liveness
   ```

> [!NOTE]
> Usa el puerto `8081`. Para cambiarlo, define la variable de entorno `SERVER_PORT`.

---

## 🎬 Demo: el CRM se cae y se recupera

Con la aplicación encendida, abre otra terminal (Git Bash, Linux o macOS).

**1. Apaga el CRM simulado**

```bash
curl -X PUT localhost:8081/simulator/crm/mode/DOWN
```

**2. Registra dos cambios.** Los dos responden `202`, aunque el CRM esté caído:

```bash
curl -i -H "Content-Type: application/json" -d '{"status":"PICKED_UP","occurredAt":"2026-12-22T15:30:00Z"}' localhost:8081/api/v1/shipments/COR-001/status
curl -i -H "Content-Type: application/json" -d '{"status":"DELIVERED","occurredAt":"2026-12-22T16:30:00Z"}' localhost:8081/api/v1/shipments/COR-001/status
```

**3. Mira qué recibió el CRM.** Nada todavía: `[]`

```bash
curl localhost:8081/simulator/crm/received
```

**4. Enciéndelo y espera unos 20 segundos**

```bash
curl -X PUT localhost:8081/simulator/crm/mode/NORMAL
sleep 20
curl localhost:8081/simulator/crm/received
```

Llegaron los dos, completos y en orden:

```json
[
  { "eventId": "a6fdb88d-…", "trackingNumber": "COR-001", "status": "PICKED_UP", "occurredAt": "2026-12-22T15:30:00Z" },
  { "eventId": "bc53fef1-…", "trackingNumber": "COR-001", "status": "DELIVERED", "occurredAt": "2026-12-22T16:30:00Z" }
]
```

**5. Intenta devolver el envío a "en camino"**

```bash
curl -i -H "Content-Type: application/json" -d '{"status":"IN_TRANSIT","occurredAt":"2026-12-22T17:30:00Z"}' localhost:8081/api/v1/shipments/COR-001/status
```

```json
{ "detail": "Shipment COR-001 cannot go from DELIVERED to IN_TRANSIT", "status": 409, "title": "Conflict" }
```

> [!TIP]
> Registra una guía que empiece por `INVALID` para ver cómo el servicio aparta un dato que el CRM rechaza.

---

## 📡 API

### Registrar un cambio de estado

`POST /api/v1/shipments/{trackingNumber}/status`

```json
{ "status": "PICKED_UP", "occurredAt": "2026-12-22T15:30:00Z" }
```

| Respuesta | Cuándo |
| :---: | :--- |
| `202` | El cambio quedó registrado, o ya lo estaba |
| `400` | Faltan datos o no son válidos |
| `409` | El estado retrocede, u otra solicitud modificó el envío al mismo tiempo |

**Estados, en orden:** `PICKED_UP` → `AT_WAREHOUSE` → `IN_TRANSIT` → `AT_DESTINATION_CITY` → `OUT_FOR_DELIVERY` → `DELIVERED`

<details>
<summary><b>CRM simulado</b></summary>

| Método y ruta | Qué hace |
| :--- | :--- |
| `PUT /simulator/crm/mode/NORMAL` | Responde en 400 ms |
| `PUT /simulator/crm/mode/SLOW` | Responde en 6 segundos |
| `PUT /simulator/crm/mode/DOWN` | Responde con error `503` |
| `GET /simulator/crm/received` | Muestra lo que ha recibido |
| `DELETE /simulator/crm/received` | Borra lo recibido |

</details>

---

## 🧪 Pruebas

```bash
./gradlew test
```

| Tipo | Clases | Qué comprueban |
| :--- | :--- | :--- |
| Unitarias | `ShipmentStatusTest`, `ShipmentServiceImplTest`, `OutboxDispatcherImplTest`, `OutboxPropertiesTest` | Reglas de negocio, lotes, reintentos y pausas |
| De una capa | `ShipmentControllerTest`, `CrmClientTest`, `ShipmentRepositoryTest`, `OutboxEventRepositoryTest` | HTTP, tiempo de espera y consultas |
| Integración | `StatusDeliveryIntegrationTest` | El recorrido completo, incluida la caída y recuperación del CRM |

---

## 🧩 Cómo está hecho

```mermaid
flowchart LR
    C["Cliente"] -->|"POST estado"| S["Servicio de envíos"]
    S -->|"una sola transacción"| DB[("Base de datos<br>envío + aviso pendiente")]
    DB -->|"cada 5 s"| D["Proceso de envío"]
    D -->|"lotes de hasta 200"| CRM["CRM"]
    CRM -->|"confirma"| OK["Enviado"]
    CRM -->|"no responde"| R["Sigue pendiente<br>y reintenta"]
    CRM -->|"rechaza el dato"| F["Apartado<br>para revisión"]
```

<details>
<summary><b>Estructura del proyecto</b></summary>

```text
src/main/java/co/cordela/estadoscrm/
├── controller/    # Entrada HTTP
├── service/       # Registro de estados y envío al CRM
├── repository/    # Consultas a la base de datos
├── domain/        # Modelos, estados y DTOs
├── client/        # Cliente HTTP del CRM
├── scheduler/     # Ejecuta el envío cada 5 segundos
├── config/        # Propiedades y configuración
├── exception/     # Errores y su respuesta HTTP
└── simulator/     # CRM simulado, solo para la demo y las pruebas
```

</details>

<details>
<summary><b>Configuración</b></summary>

Está en [`application.yaml`](src/main/resources/application.yaml).

| Propiedad | Valor | Por qué |
| :--- | :---: | :--- |
| `crm.timeout` | `10s` | El CRM tarda 6 s en hora pico; deja margen |
| `outbox.poll-interval` | `5s` | Casi tiempo real, sin agotar el límite diario del CRM |
| `outbox.batch-size` | `200` | Máximo que el CRM acepta por llamada |
| `outbox.max-concurrency` | `5` | Usa 5 de las 25 llamadas simultáneas que admite el CRM |
| `outbox.retry-base-delay` | `5s` | Primera espera antes de reintentar |
| `outbox.retry-max-delay` | `5m` | Espera máxima entre reintentos |

</details>

<details>
<summary><b>Ramas y commits</b></summary>

Cada historia se hizo en su propia rama y se fusionó en `main`:

- [x] HU01: modelo de envíos y avisos
- [x] HU02: registro de estados
- [x] HU03: cliente del CRM y CRM simulado
- [x] HU04: envío de los avisos pendientes
- [x] HU05: pruebas de integración
- [x] HU06: documentación

Los commits usan un emoji, un tipo y la historia:

```text
✨feat(HU04): send pending events to the CRM
```

</details>

---

## 🚦 Límites conocidos

- **Los datos se borran al apagar.** Usa una base en memoria (H2); en producción sería PostgreSQL.
- **Puede haber algún duplicado en el CRM.** Si el CRM recibe un lote pero su respuesta se pierde, hay que reenviarlo.
  Es preferible repetir un estado que perderlo.
- **Solo un proceso de envío a la vez.** Con varias copias del servicio, solo una debe tener `outbox.enabled=true`.
- **Los avisos rechazados se revisan a mano.** Quedan como `FAILED`, con el motivo guardado.

---

## 👤 Autor

<p align="center">
  <img src="docs/logo-saul.png" width="96" alt="Logo personal de Saul Echeverri"><br>
  <strong>Saul Echeverri Duque (Saulolo)</strong><br>
  <sub>Desarrollador de software · Java · Spring Boot · Angular</sub>
</p>

<p align="center">
  <a href="https://github.com/saulolo"><img src="https://img.shields.io/badge/GitHub-saulolo-181717?style=flat-square&logo=github&logoColor=white" alt="GitHub saulolo"></a>
  <a href="mailto:saulolo@gmail.com"><img src="https://img.shields.io/badge/Correo-saulolo%40gmail.com-EA4335?style=flat-square&logo=gmail&logoColor=white" alt="Correo saulolo@gmail.com"></a>
  <a href="https://www.linkedin.com/in/saul-echeverri-duque"><img src="https://img.shields.io/badge/LinkedIn-saul--echeverri--duque-0A66C2?style=flat-square" alt="LinkedIn saul-echeverri-duque"></a>
</p>

¡Hola! Soy Saul, desarrollador de software de Medellín, Colombia. Tengo más de 4 años de experiencia y mi fuerte es el
backend con **Java y Spring Boot**, aunque también trabajo el frontend con **Angular**.

El problema de esta prueba me resulta cercano. Di soporte a los microservicios de **Bre-B**, el sistema de pagos
inmediatos, en el proyecto de Bancolombia. También desarrollé una plataforma de rifas donde una misma boleta no podía
reservarse dos veces, y trabajé en trazabilidad logística. En los tres casos importaba lo mismo que aquí: que el dato
llegue, que llegue bien y que no se repita.

**Trayectoria**

| Empresa | Rol | Periodo | Lo más destacado |
| :--- | :--- | :--- | :--- |
| [IAS Software](https://www.ias.com.co/) | Desarrollador de Software Full Stack | 2024 – 2026 | Soporte a Bre-B y trazabilidad logística con Java, Spring Boot y Angular |
| [Cidenet](https://cidenet.net/) | Desarrollador de Software | 2023 – 2024 | Backend de una plataforma de rifas con reservas en tiempo real |
| Convertic | Analista de Desarrollo | 2021 – 2022 | Servicios REST y una aplicación de seguimiento de metas |

**Formación en software: Universidad de Antioquia y SENA**

- Ingeniero de Software (Universidad de Antioquia y SENA)
- Java Developer Professional (CodeGym University)
- Diplomado en Habilidades de Programación con Énfasis en Web (Universidad de Antioquia)

<details>
<summary><b>Con qué trabajo</b></summary>

| Área | Tecnologías |
| :--- | :--- |
| Backend | Java, Spring Boot, WebFlux, Spring Security, JPA / Hibernate |
| Frontend | Angular, TypeScript, Tailwind CSS |
| Bases de datos | PostgreSQL, MySQL, MongoDB |
| Pruebas y calidad | JUnit, Mockito, SonarQube |
| Despliegue y monitoreo | Docker, Kubernetes, GitHub Actions, Grafana, ELK, Dynatrace |
| IA para desarrollo | Claude Code, GitHub Copilot, Spec-Driven Design |

</details>

¿Quieres hablar de esta solución o de código en general? Escríbeme, con gusto conversamos.

---

<p align="center">
  Prueba técnica · Diciembre de 2026<br>
  Hecha por <strong>Saul Echeverri</strong>
</p>
