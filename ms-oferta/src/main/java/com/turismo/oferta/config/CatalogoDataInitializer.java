package com.turismo.oferta.config;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;


import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.turismo.common.enums.EstadoSalida;
import com.turismo.common.enums.NivelDificultad;
import com.turismo.oferta.entity.Actividad;
import com.turismo.oferta.entity.Prestador;
import com.turismo.oferta.entity.SalidaProgramada;
import com.turismo.oferta.repository.ActividadRepository;
import com.turismo.oferta.repository.PrestadorRepository;
import com.turismo.oferta.repository.SalidaRepository;

/**
 * Inicializador de datos de catálogo para el entorno de ejecución (Docker Compose / local).
 * Precarga de forma idempotente los 2 prestadores vinculados a los usuarios de Keycloak
 * (prestador1 y prestador2 definidos en realm-export.json), actividades y salidas programadas
 * para que la colección de Postman pueda ejecutarse sin carga manual previa.
 */
@Configuration
public class CatalogoDataInitializer {

    private static final Logger log = LoggerFactory.getLogger(CatalogoDataInitializer.class);

    /**
     * Se ejecuta automáticamente al iniciar ms-oferta (salvo que se desactive con app.seed-data=false en tests).
     * Solo inserta datos si la tabla de prestadores se encuentra vacía.
     */
    @Bean
    @ConditionalOnProperty(name = "app.seed-data", havingValue = "true", matchIfMissing = true)
    public CommandLineRunner precargarCatalogoInicial(
            PrestadorRepository prestadorRepository,
            ActividadRepository actividadRepository,
            SalidaRepository salidaRepository,
            Clock clock) {

        return args -> {
            if (prestadorRepository.count() > 0) {
                log.info("El catálogo de oferta ya contiene datos; se omite la precarga inicial.");
                return;
            }

            log.info("Precargando datos iniciales del catálogo en el esquema 'oferta'...");

            // 1. Prestador 1 (vinculado a prestador1 de Keycloak)
            Prestador p1 = new Prestador();
            p1.setKeycloakUserId("22222222-2222-2222-2222-222222222222");
            p1.setRazonSocial("Altas Cumbres Aventura S.R.L.");
            p1.setCuit("30-71111111-9");
            p1.setEmail("prestador1@turismo.test");
            p1.setHabilitado(true);
            p1 = prestadorRepository.save(p1);

            // 2. Prestador 2 (vinculado a prestador2 de Keycloak para probar RN-12)
            Prestador p2 = new Prestador();
            p2.setKeycloakUserId("33333333-3333-3333-3333-333333333333");
            p2.setRazonSocial("Kayak & Lagos Córdoba S.A.");
            p2.setCuit("30-72222222-9");
            p2.setEmail("prestador2@turismo.test");
            p2.setHabilitado(true);
            p2 = prestadorRepository.save(p2);

            LocalDate hoy = LocalDate.now(clock);

            // 3. Actividad de Trekking (de Prestador 1)
            Actividad actTrekking = new Actividad();
            actTrekking.setPrestador(p1);
            actTrekking.setNombre("Trekking Cerro Champaquí");
            actTrekking.setTipo("TREKKING");
            actTrekking.setDescripcion("Ascenso guiado de media montaña en las Sierras Grandes.");
            actTrekking.setDificultad(NivelDificultad.INTERMEDIO);
            actTrekking.setEdadMinima(18);
            actTrekking.setEdadMaxima(65);
            actTrekking.setTopeParticipantes(10);
            actTrekking.setTemporadaInicio(hoy.minusMonths(2));
            actTrekking.setTemporadaFin(hoy.plusMonths(6));
            actTrekking.setMaxVientoKmh(new BigDecimal("40.00"));
            actTrekking.setMaxProbPrecipitacion(40);
            actTrekking.setMinTemperaturaC(new BigDecimal("5.00"));
            actTrekking.setMaxTemperaturaC(new BigDecimal("35.00"));
            actTrekking.setActiva(true);
            actTrekking = actividadRepository.save(actTrekking);

            // 4. Actividad de Kayak (de Prestador 2)
            Actividad actKayak = new Actividad();
            actKayak.setPrestador(p2);
            actKayak.setNombre("Travesía en Kayak Dique Los Molinos");
            actKayak.setTipo("KAYAK");
            actKayak.setDescripcion("Recorrido guiado en kayak por aguas tranquilas del dique.");
            actKayak.setDificultad(NivelDificultad.PRINCIPIANTE);
            actKayak.setEdadMinima(12);
            actKayak.setEdadMaxima(70);
            actKayak.setTopeParticipantes(8);
            actKayak.setTemporadaInicio(hoy.minusMonths(1));
            actKayak.setTemporadaFin(hoy.plusMonths(5));
            actKayak.setMaxVientoKmh(new BigDecimal("25.00"));
            actKayak.setMaxProbPrecipitacion(30);
            actKayak.setMinTemperaturaC(new BigDecimal("10.00"));
            actKayak.setMaxTemperaturaC(new BigDecimal("38.00"));
            actKayak.setActiva(true);
            actKayak = actividadRepository.save(actKayak);

            // 5. Salida 1: dentro del horizonte de 14 días (a 3 días, para probar Flujo A con Open-Meteo RN-06)
            SalidaProgramada salidaCercana = new SalidaProgramada();
            salidaCercana.setActividad(actTrekking);
            salidaCercana.setFechaHoraInicio(hoy.plusDays(3).atTime(9, 0));
            salidaCercana.setDuracionMinutos(180);
            salidaCercana.setLatitud(new BigDecimal("-31.983300"));
            salidaCercana.setLongitud(new BigDecimal("-64.933300"));
            salidaCercana.setCupoTotal(10);
            salidaCercana.setCupoDisponible(10);
            salidaCercana.setEstado(EstadoSalida.PROGRAMADA);
            salidaRepository.save(salidaCercana);

            // 6. Salida 2: más allá del horizonte de 14 días (a 20 días, para probar RN-07 clima pendiente)
            SalidaProgramada salidaLejana = new SalidaProgramada();
            salidaLejana.setActividad(actKayak);
            salidaLejana.setFechaHoraInicio(hoy.plusDays(20).atTime(10, 0));
            salidaLejana.setDuracionMinutos(120);
            salidaLejana.setLatitud(new BigDecimal("-31.816700"));
            salidaLejana.setLongitud(new BigDecimal("-64.533300"));
            salidaLejana.setCupoTotal(8);
            salidaLejana.setCupoDisponible(8);
            salidaLejana.setEstado(EstadoSalida.PROGRAMADA);
            salidaRepository.save(salidaLejana);

            log.info("Catálogo inicial precargado con éxito (2 prestadores, 2 actividades y 2 salidas).");
        };
    }
}