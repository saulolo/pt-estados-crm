# Cordela: estabilización del CRM y de la carga de archivos

> **Borrador.** Revisar cada decisión y redactar con palabras propias antes de entregar.

## 1. Diagnóstico

| Falla | Causa probable | Cómo la comprobaría |
|---|---|---|
| `envios-api` deja de responder | Llama al CRM dentro de la solicitud y usa JDBC, que bloquea los pocos hilos de WebFlux | Volcado de hilos durante la lentitud; BlockHound en pruebas |
| Los pods se reinician | El liveness consulta al CRM: si se pone lento, Kubernetes reinicia pods sanos | Comparar la hora de los reinicios (`kubectl describe pod`) con la latencia del CRM |
| Se pierde el 3 % | Si se agotan los reintentos, el cambio no queda guardado como pendiente en ninguna parte | Comparar por día los estados de PostgreSQL con los del CRM, y contar errores por código |
| Duplicados | Istio y el código reintentan por separado. Con 3 intentos cada uno, serían hasta 9 llamadas por cambio | Buscar en los registros de Istio varias llamadas para el mismo envío y estado |
| Desorden | Los cambios de un envío viajan en solicitudes paralelas y el CRM no valida el orden | Comparar la hora del cambio con la de llegada al CRM |
| Archivos a medias | La Lambda carga todo en memoria y no guarda su avance | Memoria máxima y tiempos de espera en CloudWatch |
| Envíos repetidos | No hay una clave única que reconozca un envío ya cargado | Contar guías repetidas por aliado |

**Los límites del CRM agravan el problema.** Hoy son 12.000 × 6 = 72.000 llamadas al día, sin contar reintentos,
frente a un límite de 100.000. Con 25 llamadas simultáneas de 6 s, el CRM atiende unas 4 por segundo: un pico lo satura.

**Los envíos de más de 18 kilos no se explican con lo anterior.** La lentitud afectaría a todos los pesos por igual, así
que sospecho de una causa distinta. Mis hipótesis: el CRM rechaza un dato propio de esos envíos (formato del peso o una
categoría de carga pesada), o esos envíos pasan por otro flujo. Lo comprobaría agrupando los errores por peso y código
de respuesta, y enviando en pruebas el mismo envío con 17,9, 18 y 18,1 kilos. No lo daría por resuelto hasta tener esa evidencia.

## 2. Integración con el CRM

Propongo el patrón *outbox*: guardar el cambio y su aviso pendiente en la misma transacción, y enviarlo después.

```text
 Solicitud ──> envios-api ──> PostgreSQL (una transacción) ──> responde 202
                              ├─ envío: estado actual
                              └─ outbox: evento PENDIENTE
                                      │  cada 5 s
                                      v
                              Proceso de envío ──lotes de hasta 200──> CRM
                                      │
             ┌────────────────────────┼──────────────────────────┐
         confirma                 no responde               rechaza el dato
     ENVIADO + guarda          sigue PENDIENTE,           divide el lote y aísla
     x-sello-guayacan        espera de 5 s a 5 min        el evento: FALLIDO
```

- **No pierde:** un evento sigue pendiente hasta que el CRM lo confirma. Una caída del CRM nunca lo descarta.
- **No desordena:** de cada envío solo sale el evento pendiente más antiguo; el siguiente espera su confirmación. Un
  estado que retrocede se rechaza con `409`.
- **Reduce los duplicados:** un estado repetido no crea otro evento, y los reintentos se deciden en un solo lugar.
  Desactivaría los de Istio en la ruta del CRM.

**Riesgo que acepto.** Si el CRM procesa un lote pero su respuesta se pierde, hay que reenviarlo. Como el CRM no
detecta duplicados ni va a cambiar, no puedo garantizar cero. Prefiero repetir un estado que perderlo. Cada registro
lleva un `eventId`, que permitiría detectarlos si el CRM lo guarda. También podría ocurrir que una llamada ya
abandonada se procese tarde, después de un estado más nuevo; la conciliación nocturna lo detectaría.

**¿Soporta la temporada alta?** Sí, dentro de los límites actuales:

| | Cálculo | Resultado |
|---|---|---|
| Cambios al día | 12.000 × 6 × 3 | 216.000 (2,5 por segundo en promedio) |
| Uno por llamada | 216.000 frente a 100.000 | No cabe |
| Con lotes, consultando cada 5 s | 86.400 s ÷ 5 | Unas 17.280 llamadas al día, 17 % del límite |
| Capacidad con el CRM en 6 s | 5 llamadas × 200 ÷ 6 s | 167 cambios por segundo |
| Atraso de 43 horas | 216.000 × 43 ÷ 24 | 387.000 cambios en 1.935 lotes |
| Ponerse al día | 1.935 ÷ 5 × 6 s | **Unos 40 minutos**, incluidos los cambios que llegan mientras tanto |

Usa 5 de las 25 llamadas simultáneas, así que queda margen. Probé el código con 387.000 eventos y un CRM simulado
inmediato: tardó 22 segundos, envió 1.935 lotes y ninguno llegó en desorden. El límite es el CRM, no el servicio.

**En producción** la tabla *outbox* viviría en la base de `envios-api`, y el envío sería un despliegue aparte con una
sola réplica, para no romper el orden. Si se reinicia, continúa donde iba.

## 3. Carga de archivos

Usaría **AWS Batch**, que el equipo ya opera:

1. S3 avisa por EventBridge que llegó un archivo y se inicia un trabajo de Batch.
2. El trabajo lee el archivo **línea por línea**, sin cargarlo completo, y guarda bloques de 1.000 filas.
3. Cada bloque guarda su avance en la misma transacción. Si el trabajo falla, retoma desde el último bloque.
4. Una clave única (aliado + número de guía) evita envíos repetidos aunque el archivo se cargue de nuevo.
5. Las filas inválidas van a un archivo de rechazos para el aliado, sin detener las demás.

| Opción | Decisión |
|---|---|
| Lambda | No: máximo 15 minutos por ejecución. Leer por partes ayuda, pero un archivo que crece vuelve a toparse con el límite |
| **Batch** | **Sí:** sin ese límite de tiempo, reintentos incluidos, y reutiliza código Java y experiencia del equipo |
| Glue | No: Spark sirve para transformar grandes volúmenes analíticos. Para cargar pocos GB agrega costo y complejidad |

## 4. Seguridad

1. **Credenciales del CRM:** moverlas del ConfigMap a AWS Secrets Manager, con acceso solo para el rol de IAM del
   servicio que las usa. Al migrar, **rotarlas**: las actuales se deben considerar expuestas.
2. **Comunicación entre servicios:** pasar mTLS de `PERMISSIVE` a `STRICT` y crear políticas de autorización que
   permitan solo las llamadas necesarias. Lo haría servicio por servicio, confirmando antes en la telemetría de Istio
   que no quede tráfico sin cifrar.

## 5. Prioridades y respuestas

| Semana | Trabajo |
|---|---|
| 1 | Contención: sacar el CRM del liveness, dejar una sola capa de reintentos, espera de 10 s, mover las llamadas JDBC a hilos aparte y rotar credenciales |
| 2 a 4 | *Outbox* y proceso de envío, activado por porcentaje de envíos |
| 4 a 5 | Carga de archivos con Batch y clave única |
| 6 | mTLS estricto y políticas de autorización |
| 7 | Prueba de carga con triple volumen, CRM lento y atraso de 43 horas |
| 8 | Margen para corregir y congelar cambios antes de la temporada |

| Petición | Respuesta |
|---|---|
| Comercial: triplicar el volumen | **Sí**, si la prueba de carga de la semana 7 lo confirma |
| Servicio al cliente: "tiempo real" | **Sí, con un matiz:** segundos en operación normal, no al instante. Si el CRM falla habrá demora, pero no pérdida |
| Operaciones: 60 s y diez reintentos | **No.** Con el CRM caído, cada llamada ocuparía una de las 25 conexiones por un minuto, y diez reintentos multiplicarían la carga y los duplicados. Propongo 10 s y reintentos espaciados, sin límite de intentos: su objetivo, que nada se pierda, se cumple mejor |
| Equipo del CRM: sin cambios en seis meses | **Aceptado.** El diseño no depende de que cambien |

**Consultaría con mi líder:** si acepta el riesgo de duplicados descrito; si el envío va aparte o dentro de `envios-api`;
quién revisa los eventos rechazados; y qué recortar si el tiempo no alcanza. Yo recortaría primero lo que no afecta la
temporada, nunca la prueba de carga.

## 6. Supuestos y diferencial

- Los seis estados son: recogido, en bodega, en camino, en ciudad de destino, en reparto y entregado.
- Un envío solo avanza. Las devoluciones no están en el alcance.
- Si la guía no existe, el primer cambio de estado crea el envío.
- El CRM rechaza el lote completo si un registro es inválido, y responde `400` o `422`.
- El sello corresponde a la respuesta, así que todos los envíos de un lote comparten el mismo.
- Cada fallo de conexión cuenta como llamada para el límite diario.

**Diferencial: medir la edad del evento pendiente más antiguo.** Hoy la pérdida se descubre cuando un cliente reclama.
Propongo una alerta si algún pendiente supera los 2 minutos o si aparece un evento rechazado. Es un solo número que
muestra si la integración está sana, y avisaría de un atraso mucho antes de llegar a 43 horas.

**Limitaciones del código entregado:** usa H2 en memoria en lugar de PostgreSQL, y no incluye la alerta, las
credenciales ni la carga de archivos.
