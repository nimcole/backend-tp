# Turismo&Co - Backend

Contiene la infraestructura, seguridad y microservicios del proyecto **Turismo&Co**.

## Estructura
- `api-gateway/`: Spring Boot Cloud Gateway, valida el JWT contra Keycloak y enruta las solicitudes hacia los microservicios bloqueando el acceso externo a los endpoints internos.
- `common-lib/`: Librería Maven reutilizable con DTOs de contrato interno, enums (`NivelDificultad`, `EstadoSalida`, `EstadoReserva`), jerarquía de excepciones (`ProblemDetail`) y constantes de seguridad (`Roles`, `Claims`).
- `ms-oferta/`: Microservicio de oferta turística (esquema `oferta`), gestión de catálogo ABM de prestadores, actividades y salidas programadas, consultas públicas con filtros, control atómico de cupos y motor de viabilidad climática integrado con Open-Meteo.
- `keycloak/realm-export.json`: Realm `turismo` preconfigurado con roles (`ADMIN`, `PRESTADOR`, `TURISTA`) y usuarios de prueba.
- `docker/init.sql`: Script de inicialización de la base de datos y creación de los esquemas independientes (`oferta` y `reservas`).
- `docker-compose.yaml`: Orquestación de PostgreSQL, Keycloak, API Gateway y microservicios sobre una red interna.

## Requisitos
- Docker y Docker Compose
- Java 17 y Maven (para compilar y ejecutar pruebas)

## Cómo levantarlo
1. Crear un archivo `.env` en la raíz con:
   ```env
   POSTGRES_USER=turismo
   POSTGRES_PASSWORD=turis-mo123
   POSTGRES_DB=turismo
   KEYCLOAK_ADMIN=admin
   KEYCLOAK_ADMIN_PASSWORD=admin
   ```
2. Instalar la librería común:
   ```bash
   cd common-lib && mvn clean install
   ```
3. Compilar los servicios:
   ```bash
   ./mvnw clean package -DskipTests
   ```
   *(dentro de `api-gateway/` y `ms-oferta/`)*
4. Levantar con Docker Compose:
   ```bash
   docker compose up -d --build
   ```
5. Servicios disponibles:
   - Keycloak: `http://localhost:8080`
   - API Gateway: `http://localhost:8081`
   - `ms-oferta` (Swagger UI): `http://localhost:8082/swagger-ui/index.html`

> **Datos iniciales precargados**: Al iniciar `ms-oferta`, si el esquema `oferta` se encuentra vacío, se precargan automáticamente 2 prestadores vinculados a los usuarios `prestador1` y `prestador2` de Keycloak, 2 actividades y 2 salidas programadas para facilitar la ejecución inmediata de las pruebas.

## Rutas del API Gateway
- `/prestadores/**`, `/actividades/**`, `/salidas/**` -> `ms-oferta` (puerto 8082)
- `/reservas/**` -> `ms-reservas` (puerto 8083)

## Endpoints de `ms-oferta`

### 1. Catálogo y Consultas Públicas (`F-01`, `F-02`, `F-03`, `F-04`)
- **Prestadores (`F-01`)**:
  - `POST /prestadores`: da de alta un prestador vinculado a su `sub` de Keycloak (Rol `ADMIN`).
  - `GET /prestadores`: lista todos los prestadores registrados (Rol `ADMIN`).
  - `GET /prestadores/{id}`: consulta los datos de un prestador (Rol `ADMIN` o `PRESTADOR` sobre sus propios datos según `RN-12`).
  - `PUT /prestadores/{id}`: actualiza los datos de un prestador (Rol `ADMIN`).
- **Actividades (`F-02`, `F-04`)**:
  - `POST /actividades`: publica una actividad con temporada, dificultad, rango de edades, tope de participantes y umbrales climáticos (Rol `PRESTADOR` o `ADMIN`, validando `RN-12`).
  - `GET /actividades`: consulta pública del catálogo con filtro opcional por `tipo` y `soloActivas` (`F-04`).
  - `GET /actividades/{id}`: consulta pública del detalle y condiciones de una actividad (`F-04`).
  - `PUT /actividades/{id}`: modifica las condiciones de una actividad (Rol `PRESTADOR` dueño o `ADMIN`, validando `RN-12`).
- **Salidas Programadas (`F-03`, `F-04`)**:
  - `POST /salidas`: programa una salida validando que la fecha sea futura, caiga dentro de la temporada habilitada de la actividad (`RN-05`) y pertenezca al prestador autenticado (`RN-12`). Nace en estado `PROGRAMADA` con `cupoDisponible = cupoTotal`.
  - `GET /salidas`: consulta pública de salidas futuras con filtros opcionales por `actividadId`, `tipo`, `fecha` (`YYYY-MM-DD`) y `disponibilidad` (`F-04`).
  - `GET /salidas/{id}`: consulta pública del detalle, estado y cupo disponible de una salida (`F-04`).
  - `PUT /salidas/{id}`: actualiza los datos de una salida en estado `PROGRAMADA` respetando los cupos ya reservados, temporada (`RN-05`) y propiedad (`RN-12`).

### 2. Viabilidad Climática y Control Atómico de Cupos (`F-06`, `F-07`)
*(Endpoints internos consumidos por `ms-reservas`, bloqueados hacia el exterior en el API Gateway)*:
- `POST /salidas/{id}/verificaciones`: verifica estado, temporada, cupo, edad/nivel de participantes y pronóstico horario en Open-Meteo (`RN-01` a `RN-08`), reteniendo cupo de forma atómica (`RN-13`). Acepta `?retenerCupo=false` para revalidaciones (`RN-14`).
- `POST /salidas/{id}/reevaluaciones`: reconsulta el clima vigente validando propiedad del prestador (`RN-12`) y suspende la salida de forma idempotente (`RN-11`, `RN-15`) si las condiciones superan los umbrales.
- `POST /salidas/{id}/liberaciones`: restituye cupos de forma atómica ante cancelaciones, rechazos en revalidación o compensaciones.

## Pruebas (`ms-oferta`)
Dentro de `ms-oferta/`, ejecutar:
```bash
mvn test
```
Incluye:
- Pruebas de integración del catálogo ABM, filtros públicos, validaciones de temporada y autorización por rol/propiedad (`CatalogoIntegrationTest`).
- Pruebas unitarias de reglas de negocio y viabilidad climática (`ViabilidadServiceTest`).
- Pruebas del cliente HTTP de Open-Meteo con `MockRestServiceServer` (`OpenMeteoClientTest`).
- Pruebas de integración sobre H2 para la retención y liberación atómica de cupo (`SalidaRepositoryTest`).

## Seguridad
- Sin token o con token inválido/vencido, el Gateway y los microservicios responden `401 Unauthorized` con formato `ProblemDetail`.
- Sin el rol requerido o ante violación de propiedad (`RN-12`), responden `403 Forbidden` con formato `ProblemDetail`.
- Roles y claims definidos en `common-lib` (`Roles.java`, `Claims.java`).