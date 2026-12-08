package com.turismo.oferta.controller;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;

import com.turismo.common.seguridad.Roles;
import com.turismo.oferta.repository.SalidaRepository;

/**
 * Pruebas de integración del Catálogo ABM, Casos de Borde y Seguridad.
 * Verifica F-01, F-02, F-03, F-04, RN-05 (temporada) y RN-12 (propiedad por sub de Keycloak).
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:catalogotestdb;DB_CLOSE_DELAY=-1;MODE=PostgreSQL;INIT=CREATE SCHEMA IF NOT EXISTS oferta",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.properties.hibernate.default_schema=oferta",
        "spring.jpa.properties.hibernate.hbm2ddl.create_namespaces=true",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "app.seed-data=false"
})
@AutoConfigureMockMvc
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class CatalogoIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private SalidaRepository salidaRepository;

    private static final String SUB_ADMIN = "11111111-1111-1111-1111-111111111111";
    private static final String SUB_PRESTADOR_1 = "22222222-2222-2222-2222-222222222222";
    private static final String SUB_PRESTADOR_2 = "33333333-3333-3333-3333-333333333333";
    private static final String SUB_PRESTADOR_INHABILITADO = "66666666-6666-6666-6666-666666666666";
    private static final String SUB_TURISTA = "44444444-4444-4444-4444-444444444444";

    /**
     * Comprueba que un usuario con rol TURISTA no puede dar de alta prestadores (403 Forbidden),
     * mientras que un ADMIN sí puede (201 Created).
     */
    @Test
    @Order(1)
    @DisplayName("F-01: POST /prestadores rechaza 403 a TURISTA y permite 201 a ADMIN")
    void crearPrestadores_SeguridadYRolAdmin() throws Exception {
        String bodyPrestador1 = """
                {
                  "keycloakUserId": "%s",
                  "razonSocial": "Cumbre Trekking SRL",
                  "cuit": "30-11111111-9",
                  "email": "prestador1@turismo.test",
                  "habilitado": true
                }
                """.formatted(SUB_PRESTADOR_1);

        // TURISTA -> 403 Forbidden
        mockMvc.perform(post("/prestadores")
                        .with(jwt().jwt(j -> j.subject(SUB_TURISTA))
                                .authorities(new SimpleGrantedAuthority("ROLE_" + Roles.TURISTA)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bodyPrestador1))
                .andExpect(status().isForbidden());

        // ADMIN crea Prestador 1 -> 201 Created
        mockMvc.perform(post("/prestadores")
                        .with(jwt().jwt(j -> j.subject(SUB_ADMIN))
                                .authorities(new SimpleGrantedAuthority("ROLE_" + Roles.ADMIN)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bodyPrestador1))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.keycloakUserId").value(SUB_PRESTADOR_1));

        // ADMIN crea Prestador 2 -> 201 Created
        String bodyPrestador2 = """
                {
                  "keycloakUserId": "%s",
                  "razonSocial": "Kayak del Sur SA",
                  "cuit": "30-22222222-9",
                  "email": "prestador2@turismo.test",
                  "habilitado": true
                }
                """.formatted(SUB_PRESTADOR_2);

        mockMvc.perform(post("/prestadores")
                        .with(jwt().jwt(j -> j.subject(SUB_ADMIN))
                                .authorities(new SimpleGrantedAuthority("ROLE_" + Roles.ADMIN)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bodyPrestador2))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(2));
    }

    /**
     * Caso de borde: GET /prestadores (listado general) invocado como PRESTADOR debe dar 403 Forbidden,
     * ya que el listado completo es exclusivo de ADMIN.
     */
    @Test
    @Order(2)
    @DisplayName("F-01: GET /prestadores rechaza 403 a rol PRESTADOR y permite 200 a ADMIN")
    void listarPrestadores_RechazaRolPrestador() throws Exception {
        mockMvc.perform(get("/prestadores")
                        .with(jwt().jwt(j -> j.subject(SUB_PRESTADOR_1))
                                .authorities(new SimpleGrantedAuthority("ROLE_" + Roles.PRESTADOR))))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/prestadores")
                        .with(jwt().jwt(j -> j.subject(SUB_ADMIN))
                                .authorities(new SimpleGrantedAuthority("ROLE_" + Roles.ADMIN))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }

    /**
     * Comprueba RN-12 sobre GET /prestadores/{id}: un prestador puede ver sus propios datos
     * pero recibe 403 Forbidden si intenta consultar los datos de otro prestador.
     */
    @Test
    @Order(3)
    @DisplayName("F-01 y RN-12: GET /prestadores/{id} permite consulta propia del PRESTADOR y rechaza 403 si es ajeno")
    void consultarPrestador_ValidaPropiedadRN12() throws Exception {
        // Prestador 1 consulta su propio id (1) -> 200 OK
        mockMvc.perform(get("/prestadores/1")
                        .with(jwt().jwt(j -> j.subject(SUB_PRESTADOR_1))
                                .authorities(new SimpleGrantedAuthority("ROLE_" + Roles.PRESTADOR))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.razonSocial").value("Cumbre Trekking SRL"));

        // Prestador 2 intenta consultar el id 1 (de Prestador 1) -> 403 Forbidden
        mockMvc.perform(get("/prestadores/1")
                        .with(jwt().jwt(j -> j.subject(SUB_PRESTADOR_2))
                                .authorities(new SimpleGrantedAuthority("ROLE_" + Roles.PRESTADOR))))
                .andExpect(status().isForbidden());
    }

    /**
     * Comprueba F-02 y RN-12: Prestador 1 publica una actividad propia (201 Created)
     * y Prestador 2 recibe 403 Forbidden al intentar modificarla.
     */
    @Test
    @Order(4)
    @DisplayName("F-02 y RN-12: Prestador crea actividad propia (201) y otro prestador recibe 403 al intentar editarla")
    void crearYModificarActividad_ValidaRN12() throws Exception {
        String bodyActividad = """
                {
                  "nombre": "Trekking Quebrada del Condorito",
                  "tipo": "TREKKING",
                  "descripcion": "Caminata guiada por el Parque Nacional",
                  "dificultad": "INTERMEDIO",
                  "edadMinima": 18,
                  "edadMaxima": 65,
                  "topeParticipantes": 10,
                  "temporadaInicio": "2026-01-01",
                  "temporadaFin": "2026-12-31",
                  "maxVientoKmh": 35.00,
                  "maxProbPrecipitacion": 40,
                  "minTemperaturaC": 5.00,
                  "maxTemperaturaC": 35.00,
                  "activa": true
                }
                """;

        // Prestador 1 crea actividad -> 201 Created
        mockMvc.perform(post("/actividades")
                        .with(jwt().jwt(j -> j.subject(SUB_PRESTADOR_1))
                                .authorities(new SimpleGrantedAuthority("ROLE_" + Roles.PRESTADOR)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bodyActividad))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.prestadorKeycloakUserId").value(SUB_PRESTADOR_1));

        // Prestador 2 intenta modificar la actividad 1 (ajena) -> 403 Forbidden
        mockMvc.perform(put("/actividades/1")
                        .with(jwt().jwt(j -> j.subject(SUB_PRESTADOR_2))
                                .authorities(new SimpleGrantedAuthority("ROLE_" + Roles.PRESTADOR)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bodyActividad))
                .andExpect(status().isForbidden());
    }

    /**
     * Caso de borde: Un prestador inhabilitado no puede publicar actividades ni programar salidas (409 Conflict).
     */
    @Test
    @Order(5)
    @DisplayName("F-02: Prestador inhabilitado recibe 409 Conflict al intentar dar de alta una actividad")
    void crearActividad_PrestadorInhabilitadoRechaza409() throws Exception {
        String bodyPrestadorInhabilitado = """
                {
                  "keycloakUserId": "%s",
                  "razonSocial": "Operador Suspendido SRL",
                  "cuit": "30-66666666-9",
                  "email": "suspendido@turismo.test",
                  "habilitado": false
                }
                """.formatted(SUB_PRESTADOR_INHABILITADO);

        mockMvc.perform(post("/prestadores")
                        .with(jwt().jwt(j -> j.subject(SUB_ADMIN))
                                .authorities(new SimpleGrantedAuthority("ROLE_" + Roles.ADMIN)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bodyPrestadorInhabilitado))
                .andExpect(status().isCreated());

        String bodyActividad = """
                {
                  "nombre": "Cabalgata Nocturna",
                  "tipo": "CABALGATA",
                  "descripcion": "Recorrido guiado",
                  "dificultad": "PRINCIPIANTE",
                  "edadMinima": 10,
                  "temporadaInicio": "2026-01-01",
                  "temporadaFin": "2026-12-31",
                  "maxVientoKmh": 30.00,
                  "maxProbPrecipitacion": 30,
                  "minTemperaturaC": 8.00,
                  "maxTemperaturaC": 32.00
                }
                """;

        mockMvc.perform(post("/actividades")
                        .with(jwt().jwt(j -> j.subject(SUB_PRESTADOR_INHABILITADO))
                                .authorities(new SimpleGrantedAuthority("ROLE_" + Roles.PRESTADOR)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bodyActividad))
                .andExpect(status().isConflict());
    }

    /**
     * Comprueba F-03, RN-05 y RN-12 al programar salidas:
     * - Rechaza con 422 si la fecha cae fuera de la temporada de la actividad (RN-05).
     * - Rechaza con 403 si otro prestador intenta programar sobre actividad ajena (RN-12).
     * - Crea con 201 en estado PROGRAMADA y cupoDisponible == cupoTotal cuando es válida.
     */
    @Test
    @Order(6)
    @DisplayName("F-03, RN-05 y RN-12: Programar salida valida temporada (422), propiedad (403) y crea en PROGRAMADA (201)")
    void programarSalida_ValidaRN05yRN12() throws Exception {
        // 1. Fuera de temporada (año 2027, cuando la temporada termina el 2026-12-31) -> 422
        String salidaFueraTemporada = """
                {
                  "actividadId": 1,
                  "fechaHoraInicio": "2027-03-15T09:00:00",
                  "duracionMinutos": 180,
                  "latitud": -31.616700,
                  "longitud": -64.783300,
                  "cupoTotal": 8
                }
                """;

        mockMvc.perform(post("/salidas")
                        .with(jwt().jwt(j -> j.subject(SUB_PRESTADOR_1))
                                .authorities(new SimpleGrantedAuthority("ROLE_" + Roles.PRESTADOR)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(salidaFueraTemporada))
                .andExpect(status().isUnprocessableEntity());

        // 2. En temporada (2026-11-25), pero intentada por Prestador 2 (ajeno) -> 403
        String salidaEnTemporada = """
                {
                  "actividadId": 1,
                  "fechaHoraInicio": "2026-11-25T09:00:00",
                  "duracionMinutos": 180,
                  "latitud": -31.616700,
                  "longitud": -64.783300,
                  "cupoTotal": 8
                }
                """;

        mockMvc.perform(post("/salidas")
                        .with(jwt().jwt(j -> j.subject(SUB_PRESTADOR_2))
                                .authorities(new SimpleGrantedAuthority("ROLE_" + Roles.PRESTADOR)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(salidaEnTemporada))
                .andExpect(status().isForbidden());

        // 3. En temporada y por su dueño (Prestador 1) -> 201 Created con cupoDisponible = 8 y PROGRAMADA
        mockMvc.perform(post("/salidas")
                        .with(jwt().jwt(j -> j.subject(SUB_PRESTADOR_1))
                                .authorities(new SimpleGrantedAuthority("ROLE_" + Roles.PRESTADOR)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(salidaEnTemporada))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.estado").value("PROGRAMADA"))
                .andExpect(jsonPath("$.cupoTotal").value(8))
                .andExpect(jsonPath("$.cupoDisponible").value(8));
    }

    /**
     * Caso de borde: PUT /salidas/{id} invocado por un prestador ajeno devuelve 403 Forbidden (RN-12).
     */
    @Test
    @Order(7)
    @DisplayName("F-03 y RN-12: PUT /salidas/{id} por un prestador ajeno devuelve 403 Forbidden")
    void actualizarSalida_PrestadorAjenoRechaza403() throws Exception {
        String bodyUpdate = """
                {
                  "actividadId": 1,
                  "fechaHoraInicio": "2026-11-26T09:00:00",
                  "duracionMinutos": 180,
                  "latitud": -31.616700,
                  "longitud": -64.783300,
                  "cupoTotal": 10
                }
                """;

        mockMvc.perform(put("/salidas/1")
                        .with(jwt().jwt(j -> j.subject(SUB_PRESTADOR_2))
                                .authorities(new SimpleGrantedAuthority("ROLE_" + Roles.PRESTADOR)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bodyUpdate))
                .andExpect(status().isForbidden());
    }

    /**
     * Caso de borde: PUT /salidas/{id} con un nuevo cupoTotal menor a los cupos ya reservados
     * devuelve 409 Conflict; y con una fecha en el pasado devuelve 422 Unprocessable Entity.
     */
    @Test
    @Order(8)
    @DisplayName("F-03: PUT /salidas/{id} rechaza 409 si cupoTotal < cupos reservados y 422 si la fecha es pasada")
    void actualizarSalida_CupoMenorAReservadosRechaza409YFechaPasada422() throws Exception {
        // Simulamos que se reservaron 5 de los 8 cupos disponibles en la salida 1
        salidaRepository.retenerCupoAtomico(1L, 5);

        // Intentar bajar el cupoTotal a 3 cuando ya hay 5 reservados -> 409 Conflict
        String bodyCupoInsuficiente = """
                {
                  "actividadId": 1,
                  "fechaHoraInicio": "2026-11-25T09:00:00",
                  "duracionMinutos": 180,
                  "latitud": -31.616700,
                  "longitud": -64.783300,
                  "cupoTotal": 3
                }
                """;

        mockMvc.perform(put("/salidas/1")
                        .with(jwt().jwt(j -> j.subject(SUB_PRESTADOR_1))
                                .authorities(new SimpleGrantedAuthority("ROLE_" + Roles.PRESTADOR)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bodyCupoInsuficiente))
                .andExpect(status().isConflict());

        // Intentar mover la salida a una fecha pasada (2020) -> 422 Unprocessable Entity
        String bodyFechaPasada = """
                {
                  "actividadId": 1,
                  "fechaHoraInicio": "2020-05-10T09:00:00",
                  "duracionMinutos": 180,
                  "latitud": -31.616700,
                  "longitud": -64.783300,
                  "cupoTotal": 10
                }
                """;

        mockMvc.perform(put("/salidas/1")
                        .with(jwt().jwt(j -> j.subject(SUB_PRESTADOR_1))
                                .authorities(new SimpleGrantedAuthority("ROLE_" + Roles.PRESTADOR)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bodyFechaPasada))
                .andExpect(status().isUnprocessableEntity());
    }

    /**
     * Comprueba F-04: Los endpoints GET /actividades y GET /salidas son públicos (no requieren token)
     * y funcionan tanto sin parámetros como aplicando filtros opcionales.
     */
    @Test
    @Order(9)
    @DisplayName("F-04: Consultas públicas GET /actividades y GET /salidas funcionan sin filtros y con filtros")
    void consultasPublicasConYSinFiltros() throws Exception {
        // Sin filtros
        mockMvc.perform(get("/salidas"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        // Con filtros
        mockMvc.perform(get("/actividades").param("tipo", "TREKKING"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].nombre").value("Trekking Quebrada del Condorito"));

        mockMvc.perform(get("/salidas")
                        .param("tipo", "TREKKING")
                        .param("fecha", "2026-11-25")
                        .param("disponibilidad", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].cupoDisponible").value(3));
    }
}