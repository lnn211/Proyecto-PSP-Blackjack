# Blackjack Online · Proyecto PSP

Proyecto de 2.º de DAM para **Programación de Servicios y Procesos** (Unidad 4, proyecto 3):
un juego multijugador online en Java con **TCP**, **HTTP** y **JSON**. El juego elegido es el
**Blackjack** (en lugar de ajedrez, guiñote o póker).

![Mesa de Blackjack en el cliente Swing](docs/capturas/mesa-turno.png)

## Qué incluye

| Parte | Contenido |
|---|---|
| Servidor de partidas **TCP** (puerto 60000) | Identificación de jugadores, partidas, apuestas, jugadas, turnos y notificaciones en tiempo real con mensajes JSON (uno por línea). |
| Servidor **HTTP** (puerto 8080) | API para registrar y consultar jugadores, partidas, estadísticas e historial (`GET`, `POST`, `PUT` y `DELETE`). |
| Cliente de **consola** | Comandos para usar los dos servicios; puede mostrar los mensajes JSON en crudo (comando `json`). |
| Cliente **Swing** (ampliación) | Mesa dibujada, botones de juego, partidas, jugadores, estadísticas e historial. |
| Persistencia **SQLite** (ampliación) | Jugadores, estadísticas e historial se conservan al reiniciar el servidor. |
| **Historial de partidas** (ampliación) | Resultado de cada partida con el detalle de todas sus rondas y manos. |
| Correo **SMTP** (opcional) | Al terminar una partida se envía el resultado a los jugadores con email (Jakarta Mail, en un hilo aparte). |

Tecnologías: Java 17, `Socket`/`ServerSocket`, `HttpServer` (jdk.httpserver), `HttpClient`
(java.net.http), Jackson para JSON, colecciones concurrentes, SQLite (JDBC) y Jakarta Mail.

## Reglas del juego

- Cada partida es una mesa con varias rondas (5 por defecto) y hasta 5 jugadores contra la banca.
  Cada jugador empieza con **1000 fichas virtuales** (no hay dinero real).
- En cada ronda: apuestas (10 a 500 fichas) → reparto → turno de cada jugador → juega el crupier → pagos.
- Jugadas: **pedir**, **plantarse**, **doblar** (con las dos primeras cartas) y **dividir** (dos cartas del mismo valor, una vez por ronda; los Ases divididos reciben una sola carta).
- El As vale 11 o 1. **Blackjack** (As + carta de 10 al principio) paga **3 a 2**; ganar paga 1 a 1; el empate devuelve la apuesta.
- El **crupier** lo juega el servidor: pide con 16 o menos y se planta con 17. Si tiene Blackjack se descubre nada más repartir.
- Hay tiempo límite: quien no apuesta a tiempo no juega la ronda y quien no juega a tiempo se planta.
- **Gana la partida** quien termina con más fichas, siempre que tenga más de las iniciales (si nadie, gana la banca).

## Compilar y ejecutar

Hace falta **Java 17 o superior** y **Maven** (IntelliJ, NetBeans, Eclipse y VS Code abren el proyecto
directamente por el `pom.xml`).

```bash
mvn package
```

Genera `target/blackjack.jar` con todas las dependencias. Después, cada aplicación en su terminal:

```bash
java -jar target/blackjack.jar servidor
```

```bash
java -jar target/blackjack.jar consola
```

```bash
java -jar target/blackjack.jar swing
```

Desde el IDE se pueden ejecutar directamente las clases principales: `ServidorBlackjack`,
`ClienteJuego` (consola) y `ClienteSwing`. Sin JAR, también: `mvn exec:java -Dexec.args="servidor"`.

> **Windows:** si la consola no muestra los símbolos ♠ ♥ ♦ ♣, lanza el cliente con
> `java -jar target/blackjack.jar consola --ascii` (las cartas se escriben como `A-P`, `10-C`...).

### Partida rápida con la consola

```text
registrar ana ana@ejemplo.com      (HTTP POST /jugadores)
conectar ana                       (TCP IDENTIFICAR)
crear 3 4 Mesa de los viernes      (TCP CREAR_PARTIDA: 3 rondas, 4 plazas)
iniciar                            (cuando los demás hayan hecho "unirse 1")
apostar 100
pedir | plantarse | doblar | dividir
```

El comando `ayuda` muestra todos los comandos y qué servicio usa cada uno.

## Configuración (`servidor.properties`)

El servidor lee `servidor.properties` de la carpeta desde la que se lanza (o el fichero que se pase como
argumento). Cualquier valor se puede cambiar al arrancar con `-Dclave=valor`, por ejemplo
`java -Dpuerto.tcp=60001 -jar target/blackjack.jar servidor`.

| Clave | Por defecto | Para qué sirve |
|---|---|---|
| `puerto.tcp` / `puerto.http` | 60000 / 8080 | Puertos de los dos servicios |
| `servidor.max.conexiones` | 50 | Clientes TCP simultáneos (el siguiente recibe un `ERROR 503`) |
| `partidas.max.activas` | 5 | Mesas simultáneas. **Con 1 solo hay una partida activa** |
| `partida.rondas`, `partida.max.jugadores` | 5, 5 | Valores por defecto de cada mesa |
| `partida.fichas.iniciales`, `partida.apuesta.minima/maxima` | 1000, 10, 500 | Fichas y límites de apuesta |
| `partida.segundos.apuesta`, `partida.segundos.turno` | 30, 30 | Tiempo para apostar y para jugar |
| `bd.activada`, `bd.fichero` | true, blackjack.db | Persistencia SQLite (`false` = solo memoria) |
| `smtp.*` | desactivado | Servidor, puerto, seguridad (`NINGUNA`, `STARTTLS`, `SSL`), usuario y remitente |

**Correo:** el fichero no contiene credenciales reales. Para activarlo se pone `smtp.activado=true`, la
cuenta de correo de prueba creada para el proyecto en `smtp.usuario` y `smtp.remitente`, y la contraseña
(en Gmail, una *contraseña de aplicación*) en la variable de entorno `BLACKJACK_SMTP_CONTRASENA`.
Si el servidor SMTP falla, solo se anota un aviso en el registro: la partida no se ve afectada.

## Arquitectura

```text
 CLIENTE (consola o Swing)                      SERVIDOR (ServidorBlackjack)

 ConexionJuego ── TCP :60000, JSON por línea ──► ServidorTCP ──► ManejadorJugador (un hilo por cliente)
      ▲                                                                   │
      └──────────── notificaciones en tiempo real ◄── NotificadorTCP      │
                                                          ▲               ▼
                                                          └──── GestorJugadores · GestorPartidas ──► Partida + MotorJuego
                                                                          ▲
 ClienteHTTP ──── HTTP :8080, JSON ────────────► ServidorHTTP ──► Controladores

                                                 Persistencia (SQLite) · ServicioCorreo (SMTP)
```

Los dos servicios comparten el **mismo** `GestorJugadores` y el **mismo** `GestorPartidas`, así que
siempre ven los mismos datos: por ejemplo, si se cancela una partida con `DELETE /partidas/{id}`, los
jugadores sentados reciben al momento `PARTIDA_CANCELADA` por TCP.

| Paquete | Contenido |
|---|---|
| `comun` | Lo que comparten cliente y servidor: `Mensaje` y `TipoMensaje` (protocolo), `GestorJSON` (Jackson), DTOs (records), cartas y enums |
| `servidor.juego` | Lógica del juego: `Partida`, `MotorJuego` (reglas), `Mano`, `Asiento`, `Baraja`, `OyentePartida` |
| `servidor.gestion` | `GestorJugadores`, `GestorPartidas`, `Jugador` |
| `servidor.tcp` | `ServidorTCP`, `ManejadorJugador`, `GestorSesiones`, `NotificadorTCP` |
| `servidor.http` | `ServidorHTTP` y los controladores de cada recurso |
| `servidor.persistencia` | `Persistencia` (interfaz), `PersistenciaSQLite`, `PersistenciaMemoria` |
| `servidor.correo` | `ServicioCorreo`, `NotificadorCorreo`, `ConfiguracionSMTP` |
| `cliente.red` | `ConexionJuego` (TCP) y `ClienteHTTP` (HttpClient), usados por los dos clientes |
| `cliente.consola`, `cliente.swing` | Interfaces de usuario |

La lógica del juego no sabe nada de sockets ni de JSON: `Partida` emite eventos (`OyentePartida`) y
es `NotificadorTCP` quien los convierte en mensajes y los envía.

### Concurrencia

- **Un hilo por cliente TCP** que lee sus peticiones, y una **cola de salida por cliente** (un executor de
  un hilo) que escribe los mensajes en orden. Quien notifica solo encola, así una partida nunca se queda
  bloqueada esperando a un cliente lento.
- **Cada `Partida` tiene su propio monitor** (`synchronized`): las jugadas de una mesa se aplican de una en
  una sobre el estado más reciente. Si dos jugadores envían algo a la vez, el segundo se valida con el estado
  que dejó el primero (y recibe `403` si ya no es su turno). Mesas distintas se juegan en paralelo.
- **Colecciones concurrentes** en los gestores (`ConcurrentHashMap`, `ConcurrentSkipListMap`) y operaciones
  atómicas como `putIfAbsent` (dos registros simultáneos con el mismo nombre no pueden colarse los dos).
- **Temporizadores** (`ScheduledExecutorService`) para los tiempos de apuesta y de turno. Cada espera lleva un
  número; si cuando salta el aviso la partida ya ha avanzado, se descarta.
- El servidor es la **única autoridad**: reparte, valida cada jugada, juega el crupier y decide quién gana.
  La carta tapada del crupier no sale del servidor (ni por TCP ni por HTTP) hasta que le toca jugar.

## Protocolo TCP (JSON)

TCP es un flujo de bytes y no conserva los límites de los mensajes, así que **cada mensaje es un objeto
JSON en una sola línea** terminada en `\n`. El servidor lee con `BufferedReader.readLine()` (siempre una
línea completa) y escribe con `PrintWriter.println()`. Campos: `tipo`, y según el caso `jugador`,
`partida`, `siguienteTurno`, `codigo`, `mensaje` y `datos`.

### Cliente → servidor

| Tipo | Ejemplo |
|---|---|
| `IDENTIFICAR` | `{"tipo":"IDENTIFICAR","jugador":"ana"}` |
| `CREAR_PARTIDA` | `{"tipo":"CREAR_PARTIDA","jugador":"ana","datos":{"nombre":"Mesa 1","rondas":5,"maxJugadores":4}}` |
| `UNIR_PARTIDA` | `{"tipo":"UNIR_PARTIDA","jugador":"pedro","partida":1}` |
| `INICIAR_PARTIDA` | `{"tipo":"INICIAR_PARTIDA","jugador":"ana","partida":1}` (solo el anfitrión) |
| `APOSTAR` | `{"tipo":"APOSTAR","jugador":"ana","partida":1,"datos":{"fichas":100}}` |
| `JUGADA` | `{"tipo":"JUGADA","jugador":"ana","partida":1,"datos":{"accion":"PEDIR"}}` (`PEDIR`, `PLANTARSE`, `DOBLAR`, `DIVIDIR`) |
| `ABANDONAR_PARTIDA` | `{"tipo":"ABANDONAR_PARTIDA","jugador":"ana","partida":1}` |
| `DESCONECTAR` | `{"tipo":"DESCONECTAR","jugador":"ana"}` |

### Servidor → cliente

| Tipo | Cuándo |
|---|---|
| `IDENTIFICADO` | Respuesta a `IDENTIFICAR` (datos: el jugador y sus estadísticas) |
| `PARTIDA_CREADA`, `JUGADOR_UNIDO`, `PARTIDA_INICIADA` | Sala de espera |
| `NUEVA_RONDA`, `APUESTA_ACEPTADA`, `CARTAS_REPARTIDAS` | Apuestas y reparto |
| `TURNO`, `JUGADA_ACEPTADA` | A quién le toca, qué jugadas puede hacer y cómo quedó la mano |
| `TURNO_CRUPIER`, `RESULTADO_RONDA`, `FIN_PARTIDA` | Juego del crupier, pagos y clasificación final |
| `JUGADOR_ABANDONA`, `PARTIDA_CANCELADA`, `AVISO` | Abandonos, desconexiones, tiempo agotado... |
| `ESTADO_PARTIDA` | Foto completa de la mesa tras cada cambio |
| `ERROR` | Petición rechazada, con código: `400` datos no válidos, `401` sin identificar, `403` no es tu turno o no eres anfitrión, `404` no existe, `409` conflicto con el estado, `503` servidor lleno |

Ejemplos reales de una partida:

```json
{"tipo":"TURNO","jugador":"ana","partida":1,"siguienteTurno":"ana","mensaje":"Turno de ana: [6♣, Q♠] = 16","datos":{"jugador":"ana","numeroMano":1,"totalManos":1,"cartas":[{"rango":"SEIS","palo":"TREBOLES"},{"rango":"REINA","palo":"PICAS"}],"valor":16,"acciones":["PEDIR","PLANTARSE","DOBLAR"],"segundos":30,"cartaCrupier":{"rango":"CINCO","palo":"DIAMANTES"}}}
{"tipo":"JUGADA_ACEPTADA","jugador":"ana","partida":1,"siguienteTurno":"pedro","mensaje":"ana se planta -> 16","datos":{"jugador":"ana","accion":"PLANTARSE","numeroMano":1,"cartasNuevas":[],"cartas":[{"rango":"SEIS","palo":"TREBOLES"},{"rango":"REINA","palo":"PICAS"}],"valor":16,"pasada":false,"apuesta":100}}
{"tipo":"ERROR","partida":1,"codigo":403,"mensaje":"No es tu turno. Ahora juega ana"}
```

Los objetos Java se convierten a JSON y al revés con **Jackson**, siempre a través de `GestorJSON`
(es la única clase que conoce la biblioteca).

## API HTTP

Todas las respuestas son JSON. Los errores tienen la forma `{"codigo":404,"error":"Not Found","mensaje":"..."}`.

| Método | Endpoint | Funcionalidad | Códigos |
|---|---|---|---|
| GET | `/jugadores` | Consultar jugadores (`?conectados=true`) | 200 |
| GET | `/jugadores/{id}` | Consultar un jugador (id o nombre) | 200, 404 |
| POST | `/jugadores` | Registrar un jugador `{"nombre":"ana","email":"ana@ejemplo.com"}` | 201, 400, 409 |
| PUT | `/jugadores/{id}` | Cambiar el email `{"email":"..."}` | 200, 400, 404 |
| DELETE | `/jugadores/{id}` | Dar de baja a un jugador desconectado | 200, 404, 409 |
| GET | `/jugadores/{id}/historial` | Partidas terminadas del jugador | 200, 404 |
| GET | `/partidas` | Consultar partidas (`?estado=FINALIZADA`...) | 200, 400 |
| GET | `/partidas/disponibles` | Partidas con plazas libres | 200 |
| GET | `/partidas/activas` | Consultar partidas activas | 200 |
| GET | `/partidas/{id}` | Consultar una partida (mesa o resultado) | 200, 400, 404 |
| DELETE | `/partidas/{id}` | Cancelar una partida que no ha empezado | 200, 404, 409 |
| GET | `/estadisticas` | Consultar estadísticas y clasificación | 200 |
| GET | `/historial` | Historial de resultados (`?limite=N`) | 200, 400 |
| GET | `/historial/{id}` | Resultado completo con todas las rondas | 200, 404 |

Un método no admitido responde `405` y un error inesperado, `500`. `GET /` lista los endpoints.

```bash
curl -i -X POST http://localhost:8080/jugadores -H "Content-Type: application/json" -d "{\"nombre\":\"ana\",\"email\":\"ana@ejemplo.com\"}"
```

```bash
curl http://localhost:8080/partidas/activas
```

## Persistencia (SQLite)

El fichero `blackjack.db` se crea solo. Mientras el servidor funciona, los datos viven en las colecciones
de los gestores; la base de datos solo se lee al arrancar y se escribe al registrar, modificar o borrar un
jugador y al terminar una partida (en una transacción). Las consultas usan `PreparedStatement`.

Tablas: `jugadores` (con sus estadísticas), `partidas`, `participantes` (clasificación de cada partida),
`rondas` (mano del crupier) y `manos` (cada mano de cada jugador con su apuesta y resultado).

## Las 14 pruebas obligatorias

| # | Prueba | Cómo hacerla |
|---|---|---|
| 1 | Iniciar los servicios TCP y HTTP | `java -jar target/blackjack.jar servidor` (el registro muestra los dos puertos) |
| 2 | Registrar varios jugadores mediante HTTP | Consola: `registrar ana`, `registrar pedro`... o `curl -X POST .../jugadores` |
| 3 | Consultar los jugadores registrados | `jugadores` · `GET /jugadores` |
| 4 | Consultar las partidas disponibles | `partidas disponibles` · `GET /partidas/disponibles` |
| 5 | Crear una partida | `crear 3 4 Mesa 1` (TCP `CREAR_PARTIDA`) |
| 6 | Conectar los jugadores | `conectar <nombre>` y `unirse <id>` en cada cliente |
| 7 | Enviar acciones de juego | `iniciar`, `apostar 100`, `pedir`, `plantarse`, `doblar`, `dividir` |
| 8 | Comprobar que el servidor valida las acciones | `apostar 5` → `ERROR 400`; `pedir` durante las apuestas → `ERROR 409` |
| 9 | Comprobar que todos reciben las actualizaciones | Activar `json` en varios clientes: todos reciben los mismos mensajes |
| 10 | Acción fuera de turno | `pedir` cuando le toca a otro → `ERROR 403 No es tu turno` |
| 11 | Desconexión de un jugador | Cerrar un cliente a mitad de ronda: los demás reciben `JUGADOR_ABANDONA` y el turno pasa al siguiente |
| 12 | Varias partidas simultáneas | Dos grupos de clientes con una mesa cada uno · `GET /partidas/activas` |
| 13 | Peticiones HTTP incorrectas | JSON mal formado (400), jugador inexistente (404), nombre repetido (409), `PATCH` (405) |
| 14 | Resultados de una partida finalizada | `resultado <id>` · `GET /historial/{id}` · `GET /partidas/{id}` |

El comando `json` del cliente de consola muestra cada mensaje enviado (`>>`) y recibido (`<<`) y cada
petición HTTP con su código de respuesta, útil para las evidencias de las pruebas. El registro del
servidor también anota cada mensaje recibido, cada petición HTTP y cada jugada rechazada.

![Resultado de una ronda](docs/capturas/resultado-ronda.png)

## Decisiones sobre el enunciado

- **Una o varias partidas activas.** El apartado 10 dice que solo habrá una partida activa, pero la
  prueba obligatoria 12 pide mantener varias a la vez. Se admiten varias con un máximo configurable
  (`partidas.max.activas`); con el valor 1 se cumple la versión del apartado 10.
- **Configuración SMTP.** Aparece en los entregables del proyecto 3 (parece venir del proyecto 1). Se
  incluye como opción desactivada por defecto: el envío del resultado al terminar cada partida.
- **Registro e identificación.** El registro se hace por HTTP y la identificación por TCP con el nombre,
  como propone la separación de servicios de las orientaciones. No se permiten dos conexiones del mismo
  jugador ni actuar en nombre de otro.
