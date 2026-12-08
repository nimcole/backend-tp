package com.turismo.oferta.service.viabilidad;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import com.turismo.common.dto.LiberacionCupoDTO;
import com.turismo.common.dto.ParticipanteDTO;
import com.turismo.common.dto.ReevaluacionRespuestaDTO;
import com.turismo.common.dto.VerificacionRespuestaDTO;
import com.turismo.common.dto.VerificacionSolicitudDTO;
import com.turismo.common.enums.EstadoSalida;
import com.turismo.common.enums.NivelDificultad;
import com.turismo.common.excepciones.AccesoDenegadoPropiedadException;
import com.turismo.common.excepciones.ReglaNegocioException;
import com.turismo.common.excepciones.ServicioExternoException;
import com.turismo.oferta.client.OpenMeteoClient;
import com.turismo.oferta.client.dto.PronosticoHoraDTO;
import com.turismo.oferta.entity.Actividad;
import com.turismo.oferta.entity.Prestador;
import com.turismo.oferta.entity.SalidaProgramada;
import com.turismo.oferta.repository.SalidaRepository;

@ExtendWith(MockitoExtension.class)
class ViabilidadServiceTest {

    private static final ZoneId ZONA_CORDOBA = ZoneId.of("America/Argentina/Cordoba");
    // Reloj fijo: 2026-11-10 10:00 hora de Córdoba (13:00 UTC)
    private static final Clock RELOJ_FIJO = Clock.fixed(Instant.parse("2026-11-10T13:00:00Z"), ZONA_CORDOBA);

    @Mock
    private SalidaRepository salidaRepository;

    @Mock
    private OpenMeteoClient openMeteoClient;

    private ViabilidadService viabilidadService;

    private Prestador prestador;
    private Actividad actividad;
    private SalidaProgramada salida;

    @BeforeEach
    void setUp() {
        viabilidadService = new ViabilidadService(salidaRepository, openMeteoClient, 14, RELOJ_FIJO);

        prestador = new Prestador();
        prestador.setId(1L);
        prestador.setKeycloakUserId("22222222-2222-2222-2222-222222222222");
        prestador.setRazonSocial("Andes Trekking");

        actividad = new Actividad();
        actividad.setId(10L);
        actividad.setPrestador(prestador);
        actividad.setNombre("Ascenso Cerro Champaquí");
        actividad.setTipo("TREKKING");
        actividad.setDificultad(NivelDificultad.INTERMEDIO);
        actividad.setEdadMinima(18);
        actividad.setEdadMaxima(65);
        actividad.setTopeParticipantes(10);
        actividad.setTemporadaInicio(LocalDate.of(2026, 10, 1));
        actividad.setTemporadaFin(LocalDate.of(2026, 12, 31));
        actividad.setMaxVientoKmh(new BigDecimal("30.00"));
        actividad.setMaxProbPrecipitacion(40);
        actividad.setMinTemperaturaC(new BigDecimal("5.00"));
        actividad.setMaxTemperaturaC(new BigDecimal("35.00"));
        actividad.setActiva(true);

        salida = new SalidaProgramada();
        salida.setId(100L);
        salida.setActividad(actividad);
        salida.setFechaHoraInicio(LocalDateTime.of(2026, 11, 15, 10, 0));
        salida.setDuracionMinutos(180);
        salida.setLatitud(new BigDecimal("-31.983300"));
        salida.setLongitud(new BigDecimal("-64.933300"));
        salida.setCupoTotal(10);
        salida.setCupoDisponible(10);
        salida.setEstado(EstadoSalida.PROGRAMADA);
    }

    @Test
    @DisplayName("Flujo A Exitoso: Cumple RN-01 a RN-06 y retiene cupo atómicamente (RN-13)")
    void verificarYRetener_Exitoso() {
        when(salidaRepository.findConActividadYPrestadorById(100L)).thenReturn(Optional.of(salida));
        when(openMeteoClient.obtenerPronosticoVentana(any(), any(), any(), anyInt())).thenReturn(List.of(
                new PronosticoHoraDTO(salida.getFechaHoraInicio(), new BigDecimal("20.0"), 10, new BigDecimal("15.0"))
        ));
        when(salidaRepository.retenerCupoAtomico(100L, 2)).thenReturn(1);

        VerificacionSolicitudDTO req = new VerificacionSolicitudDTO(List.of(
                new ParticipanteDTO(25, NivelDificultad.INTERMEDIO),
                new ParticipanteDTO(30, NivelDificultad.AVANZADO)
        ));

        VerificacionRespuestaDTO resp = viabilidadService.verificarYRetener(100L, req, true);

        assertTrue(resp.viable());
        assertFalse(resp.climaPendienteVerificar());
        assertFalse(resp.pendienteValidacionPorFallaClima());
        verify(salidaRepository).retenerCupoAtomico(100L, 2);
        verify(salidaRepository).registrarEvaluacion(eq(100L), any());
    }

    @Test
    @DisplayName("RN-01: Rechaza si la salida no está PROGRAMADA (409) o si su fecha ya pasó (422)")
    void verificarYRetener_RechazaPorRN01EstadoOFechaPasada() {
        when(salidaRepository.findConActividadYPrestadorById(100L)).thenReturn(Optional.of(salida));
        VerificacionSolicitudDTO req = new VerificacionSolicitudDTO(List.of(
                new ParticipanteDTO(25, NivelDificultad.INTERMEDIO)
        ));

        // Caso 1: Salida SUSPENDIDA
        salida.setEstado(EstadoSalida.SUSPENDIDA);
        ReglaNegocioException exEstado = assertThrows(ReglaNegocioException.class,
                () -> viabilidadService.verificarYRetener(100L, req, true));
        assertEquals(HttpStatus.CONFLICT, exEstado.getStatus());
        assertTrue(exEstado.getMessage().contains("RN-01"));

        // Caso 2: Salida PROGRAMADA pero con fecha en el pasado respecto al reloj fijo (2026-11-10 10:00)
        salida.setEstado(EstadoSalida.PROGRAMADA);
        salida.setFechaHoraInicio(LocalDateTime.of(2026, 11, 9, 10, 0));
        ReglaNegocioException exFecha = assertThrows(ReglaNegocioException.class,
                () -> viabilidadService.verificarYRetener(100L, req, true));
        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, exFecha.getStatus());
        assertTrue(exFecha.getMessage().contains("RN-01"));
    }

    @Test
    @DisplayName("RN-05: Rechaza con 422 si la fecha de la salida cae fuera de la temporada de la actividad")
    void verificarYRetener_RechazaFueraDeTemporadaRN05() {
        // Temporada termina el 2026-12-31; ponemos la salida en 2027-01-15
        salida.setFechaHoraInicio(LocalDateTime.of(2027, 1, 15, 10, 0));
        when(salidaRepository.findConActividadYPrestadorById(100L)).thenReturn(Optional.of(salida));

        VerificacionSolicitudDTO req = new VerificacionSolicitudDTO(List.of(
                new ParticipanteDTO(25, NivelDificultad.INTERMEDIO)
        ));

        ReglaNegocioException ex = assertThrows(ReglaNegocioException.class,
                () -> viabilidadService.verificarYRetener(100L, req, true));
        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, ex.getStatus());
        assertTrue(ex.getMessage().contains("RN-05"));
    }

    @Test
    @DisplayName("RN-02: Rechaza con 409 si no alcanza el cupo disponible")
    void verificarYRetener_RechazaSinCupoRN02() {
        salida.setCupoDisponible(1);
        when(salidaRepository.findConActividadYPrestadorById(100L)).thenReturn(Optional.of(salida));

        VerificacionSolicitudDTO req = new VerificacionSolicitudDTO(List.of(
                new ParticipanteDTO(25, NivelDificultad.INTERMEDIO),
                new ParticipanteDTO(28, NivelDificultad.INTERMEDIO)
        ));

        ReglaNegocioException ex = assertThrows(ReglaNegocioException.class,
                () -> viabilidadService.verificarYRetener(100L, req, true));
        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertTrue(ex.getMessage().contains("RN-02"));
        verify(salidaRepository, never()).retenerCupoAtomico(any(), anyInt());
    }

    @Test
    @DisplayName("RN-14 (Revalidación con retenerCupo=false): Verifica el clima sin volver a descontar cupo")
    void verificarYRetener_SinRetenerCupoParaRevalidacion() {
        salida.setCupoDisponible(0); // El cupo ya había sido retenido al crearse en PENDIENTE_VALIDACION
        when(salidaRepository.findConActividadYPrestadorById(100L)).thenReturn(Optional.of(salida));
        when(openMeteoClient.obtenerPronosticoVentana(any(), any(), any(), anyInt())).thenReturn(List.of(
                new PronosticoHoraDTO(salida.getFechaHoraInicio(), new BigDecimal("20.0"), 10, new BigDecimal("15.0"))
        ));

        VerificacionSolicitudDTO req = new VerificacionSolicitudDTO(List.of(
                new ParticipanteDTO(25, NivelDificultad.INTERMEDIO)
        ));

        VerificacionRespuestaDTO resp = viabilidadService.verificarYRetener(100L, req, false);

        assertTrue(resp.viable());
        verify(salidaRepository, never()).retenerCupoAtomico(any(), anyInt());
    }

    @Test
    @DisplayName("RN-03 y RN-04: Rechaza con 422 si un participante incumple edad mínima o nivel de dificultad")
    void verificarYRetener_RechazaPorEdadONivel() {
        when(salidaRepository.findConActividadYPrestadorById(100L)).thenReturn(Optional.of(salida));

        VerificacionSolicitudDTO reqEdad = new VerificacionSolicitudDTO(List.of(
                new ParticipanteDTO(15, NivelDificultad.INTERMEDIO)
        ));
        ReglaNegocioException exEdad = assertThrows(ReglaNegocioException.class,
                () -> viabilidadService.verificarYRetener(100L, reqEdad, true));
        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, exEdad.getStatus());
        assertTrue(exEdad.getMessage().contains("RN-03"));

        VerificacionSolicitudDTO reqNivel = new VerificacionSolicitudDTO(List.of(
                new ParticipanteDTO(25, NivelDificultad.PRINCIPIANTE)
        ));
        ReglaNegocioException exNivel = assertThrows(ReglaNegocioException.class,
                () -> viabilidadService.verificarYRetener(100L, reqNivel, true));
        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, exNivel.getStatus());
        assertTrue(exNivel.getMessage().contains("RN-04"));

        verify(openMeteoClient, never()).obtenerPronosticoVentana(any(), any(), any(), anyInt());
    }

    @Test
    @DisplayName("RN-06: Si el viento supera el umbral (ej. 45.5 > 30 km/h), lanza 422 detallando el valor que falló y no retiene cupo")
    void verificarYRetener_RechazaPorClimaAdversoRN06() {
        when(salidaRepository.findConActividadYPrestadorById(100L)).thenReturn(Optional.of(salida));
        when(openMeteoClient.obtenerPronosticoVentana(any(), any(), any(), anyInt())).thenReturn(List.of(
                new PronosticoHoraDTO(salida.getFechaHoraInicio(), new BigDecimal("18.0"), 10, new BigDecimal("45.5"))
        ));

        VerificacionSolicitudDTO req = new VerificacionSolicitudDTO(List.of(
                new ParticipanteDTO(25, NivelDificultad.INTERMEDIO)
        ));

        ReglaNegocioException ex = assertThrows(ReglaNegocioException.class,
                () -> viabilidadService.verificarYRetener(100L, req, true));

        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, ex.getStatus());
        assertTrue(ex.getMessage().contains("RN-06"));
        assertTrue(ex.getMessage().contains("45.5 km/h"));
        verify(salidaRepository, never()).retenerCupoAtomico(any(), anyInt());
    }

    @Test
    @DisplayName("RN-07: Si faltan más de 14 días, no llama a Open-Meteo, retiene cupo y devuelve climaPendienteVerificar = true")
    void verificarYRetener_HorizonteMayorA14DiasRN07() {
        // Reloj fijo es 2026-11-10; salida el 2026-11-30 (faltan 20 días > 14)
        salida.setFechaHoraInicio(LocalDateTime.of(2026, 11, 30, 10, 0));
        when(salidaRepository.findConActividadYPrestadorById(100L)).thenReturn(Optional.of(salida));
        when(salidaRepository.retenerCupoAtomico(100L, 1)).thenReturn(1);

        VerificacionSolicitudDTO req = new VerificacionSolicitudDTO(List.of(
                new ParticipanteDTO(25, NivelDificultad.INTERMEDIO)
        ));

        VerificacionRespuestaDTO resp = viabilidadService.verificarYRetener(100L, req, true);

        assertTrue(resp.viable());
        assertTrue(resp.climaPendienteVerificar());
        assertFalse(resp.pendienteValidacionPorFallaClima());
        verify(openMeteoClient, never()).obtenerPronosticoVentana(any(), any(), any(), anyInt());
        verify(salidaRepository).retenerCupoAtomico(100L, 1);
    }

    @Test
    @DisplayName("RN-08: Si Open-Meteo lanza timeout/error 5xx, captura excepción, retiene cupo provisorio y activa flag para PENDIENTE_VALIDACION")
    void verificarYRetener_FallaOpenMeteoActivaRN08() {
        when(salidaRepository.findConActividadYPrestadorById(100L)).thenReturn(Optional.of(salida));
        when(openMeteoClient.obtenerPronosticoVentana(any(), any(), any(), anyInt()))
                .thenThrow(new ServicioExternoException("Timeout conectando a Open-Meteo"));
        when(salidaRepository.retenerCupoAtomico(100L, 1)).thenReturn(1);

        VerificacionSolicitudDTO req = new VerificacionSolicitudDTO(List.of(
                new ParticipanteDTO(25, NivelDificultad.INTERMEDIO)
        ));

        VerificacionRespuestaDTO resp = viabilidadService.verificarYRetener(100L, req, true);

        assertTrue(resp.viable());
        assertFalse(resp.climaPendienteVerificar());
        assertTrue(resp.pendienteValidacionPorFallaClima());
        verify(salidaRepository).retenerCupoAtomico(100L, 1);
    }

    @Test
    @DisplayName("RN-12: Un prestador que no es dueño no puede reevaluar la salida (403)")
    void reevaluarSalida_RechazaPrestadorAjeno() {
        when(salidaRepository.findConActividadYPrestadorById(100L)).thenReturn(Optional.of(salida));

        assertThrows(AccesoDenegadoPropiedadException.class,
                () -> viabilidadService.reevaluarSalida(100L, "33333333-3333-3333-3333-333333333333", false));

        verify(openMeteoClient, never()).obtenerPronosticoVentana(any(), any(), any(), anyInt());
    }

    @Test
    @DisplayName("RN-11: Con lluvia 85% (umbral 40%) la salida pasa a SUSPENDIDA con motivo")
    void reevaluarSalida_SuspendeSiClimaAdverso() {
        when(salidaRepository.findConActividadYPrestadorById(100L)).thenReturn(Optional.of(salida));
        when(openMeteoClient.obtenerPronosticoVentana(any(), any(), any(), anyInt())).thenReturn(List.of(
                new PronosticoHoraDTO(salida.getFechaHoraInicio(), new BigDecimal("18.0"), 85, new BigDecimal("15.0"))
        ));

        ReevaluacionRespuestaDTO resp = viabilidadService.reevaluarSalida(
                100L, "22222222-2222-2222-2222-222222222222", false);

        assertTrue(resp.salidaSuspendida());
        assertEquals(EstadoSalida.SUSPENDIDA, resp.estadoSalida());
        assertTrue(resp.motivo().contains("85%"));
        verify(salidaRepository).cambiarEstado(eq(100L), eq(EstadoSalida.PROGRAMADA),
                eq(EstadoSalida.SUSPENDIDA), contains("85%"), any());
    }

    @Test
    @DisplayName("RN-15: Reevaluar una salida ya SUSPENDIDA devuelve el mismo veredicto sin consultar el clima")
    void reevaluarSalida_YaSuspendidaEsIdempotente() {
        salida.setEstado(EstadoSalida.SUSPENDIDA);
        salida.setMotivoSuspension("RN-06: lluvia 85%");
        when(salidaRepository.findConActividadYPrestadorById(100L)).thenReturn(Optional.of(salida));

        ReevaluacionRespuestaDTO resp = viabilidadService.reevaluarSalida(
                100L, "22222222-2222-2222-2222-222222222222", false);

        assertTrue(resp.salidaSuspendida());
        assertEquals("RN-06: lluvia 85%", resp.motivo());
        verify(openMeteoClient, never()).obtenerPronosticoVentana(any(), any(), any(), anyInt());
        verify(salidaRepository, never()).cambiarEstado(any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("F-06: Liberación de cupo restituye la cantidad indicada en la salida")
    void liberarCupo_RestituyeAtomicamente() {
        when(salidaRepository.findConActividadYPrestadorById(100L)).thenReturn(Optional.of(salida));
        when(salidaRepository.liberarCupoAtomico(100L, 3)).thenReturn(1);

        viabilidadService.liberarCupo(100L, new LiberacionCupoDTO(3, "Cancelación por usuario"));

        verify(salidaRepository).liberarCupoAtomico(100L, 3);
    }
}