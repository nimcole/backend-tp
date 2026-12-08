package com.turismo.oferta.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;

import com.turismo.common.enums.EstadoSalida;
import com.turismo.common.enums.NivelDificultad;
import com.turismo.oferta.entity.Actividad;
import com.turismo.oferta.entity.Prestador;
import com.turismo.oferta.entity.SalidaProgramada;

@DataJpaTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:testdb;DB_CLOSE_DELAY=-1;MODE=PostgreSQL;INIT=CREATE SCHEMA IF NOT EXISTS oferta",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.properties.hibernate.default_schema=oferta",
        "spring.jpa.properties.hibernate.hbm2ddl.create_namespaces=true",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class SalidaRepositoryTest {

    @Autowired
    private TestEntityManager entityManager;

    @Autowired
    private SalidaRepository salidaRepository;

    private Long salidaId;

    @BeforeEach
    void setUp() {
        Prestador p = new Prestador();
        p.setKeycloakUserId("sub-prestador-1");
        p.setRazonSocial("Cumbre Turismo");
        p.setCuit("30-12345678-9");
        p.setEmail("info@cumbre.test");
        p.setHabilitado(true);
        entityManager.persist(p);

        Actividad a = new Actividad();
        a.setPrestador(p);
        a.setNombre("Kayak Dique Los Molinos");
        a.setTipo("KAYAK");
        a.setDificultad(NivelDificultad.PRINCIPIANTE);
        a.setEdadMinima(12);
        a.setTemporadaInicio(LocalDate.of(2026, 1, 1));
        a.setTemporadaFin(LocalDate.of(2026, 12, 31));
        a.setMaxVientoKmh(new BigDecimal("25.00"));
        a.setMaxProbPrecipitacion(30);
        a.setMinTemperaturaC(new BigDecimal("10.00"));
        a.setMaxTemperaturaC(new BigDecimal("38.00"));
        a.setActiva(true);
        entityManager.persist(a);

        SalidaProgramada s = new SalidaProgramada();
        s.setActividad(a);
        s.setFechaHoraInicio(LocalDateTime.of(2026, 11, 20, 9, 0));
        s.setDuracionMinutos(120);
        s.setLatitud(new BigDecimal("-31.816700"));
        s.setLongitud(new BigDecimal("-64.533300"));
        s.setCupoTotal(5);
        s.setCupoDisponible(5);
        s.setEstado(EstadoSalida.PROGRAMADA);
        entityManager.persistAndFlush(s);

        this.salidaId = s.getId();
    }

    @Test
    @DisplayName("RN-13: El UPDATE atómico descuenta si hay cupo y rechaza (0 filas) si otra reserva agotó el cupo")
    void retenerCupoAtomico_GarantizaNoSuperarCupoTotal() {
        // 1ra reserva pide 4 de los 5 disponibles -> actualiza 1 fila, queda 1 disponible
        int primera = salidaRepository.retenerCupoAtomico(salidaId, 4);
        assertEquals(1, primera);

        // 2da reserva simultánea pide 2 cuando solo queda 1 -> actualiza 0 filas, cupo queda intacto en 1
        int segunda = salidaRepository.retenerCupoAtomico(salidaId, 2);
        assertEquals(0, segunda);

        SalidaProgramada actualizada = salidaRepository.findById(salidaId).orElseThrow();
        assertEquals(1, actualizada.getCupoDisponible());

        // Liberación atómica restituye sin superar el cupoTotal (5)
        salidaRepository.liberarCupoAtomico(salidaId, 4);
        SalidaProgramada trasLiberar = salidaRepository.findById(salidaId).orElseThrow();
        assertEquals(5, trasLiberar.getCupoDisponible());
    }
}