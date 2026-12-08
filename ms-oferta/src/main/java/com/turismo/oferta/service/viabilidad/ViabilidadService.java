package com.turismo.oferta.service.viabilidad;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.time.Clock;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.turismo.common.dto.LiberacionCupoDTO;
import com.turismo.common.dto.ParticipanteDTO;
import com.turismo.common.dto.ReevaluacionRespuestaDTO;
import com.turismo.common.dto.VerificacionRespuestaDTO;
import com.turismo.common.dto.VerificacionSolicitudDTO;
import com.turismo.common.enums.EstadoSalida;
import com.turismo.common.excepciones.AccesoDenegadoPropiedadException;
import com.turismo.common.excepciones.ReglaNegocioException;
import com.turismo.common.excepciones.ServicioExternoException;
import com.turismo.oferta.client.OpenMeteoClient;
import com.turismo.oferta.client.dto.PronosticoHoraDTO;
import com.turismo.oferta.entity.Actividad;
import com.turismo.oferta.entity.SalidaProgramada;
import com.turismo.oferta.repository.SalidaRepository;

/**
 * Viabilidad Climática, Reglas de Negocio y Reevaluación.
 * Implementa RN-01, RN-02, RN-03, RN-04, RN-05, RN-06, RN-07, RN-08, RN-11, RN-12, RN-13 y RN-15.
 */

@Service
public class ViabilidadService {

    private static final Logger log = LoggerFactory.getLogger(ViabilidadService.class);

    private final SalidaRepository salidaRepository;
    private final OpenMeteoClient openMeteoClient;
    private final int horizonteMaximoDias;
    private final Clock clock;

    public ViabilidadService(
            SalidaRepository salidaRepository,
            OpenMeteoClient openMeteoClient,
            @Value("${openmeteo.horizonte-maximo-dias:14}") int horizonteMaximoDias,
            Clock clock) {
        this.salidaRepository = salidaRepository;
        this.openMeteoClient = openMeteoClient;
        this.horizonteMaximoDias = horizonteMaximoDias;
        this.clock = clock;
    }

    /**
     * Lógica de Verificación para Reserva (POST /salidas/{id}/verificaciones).
     * Evalúa secuencialmente:
     * 1. RN-01 (PROGRAMADA y futura)
     * 2. RN-05 (en temporada)
     * 3. RN-02 (cupo suficiente y tope de actividad)
     * 4. RN-03 (edad de cada participante)
     * 5. RN-04 (nivel de cada participante)
     * 6. RN-07 (> 14 días -> no llama a Open-Meteo, retiene cupo y marca climaPendienteVerificar = true)
     * 7. RN-06 y RN-08 (consulta Open-Meteo: si supera umbrales lanza 422 detallando qué valor falló;
     *    si Open-Meteo lanza timeout/error 5xx, captura la excepción, retiene cupo provisorio y
     *    devuelve pendienteValidacionPorFallaClima = true para PENDIENTE_VALIDACION).
     */

    @Transactional
    public VerificacionRespuestaDTO verificarYRetener(Long salidaId, VerificacionSolicitudDTO solicitud,
                                                      boolean retenerCupo) {
        SalidaProgramada salida = obtenerSalidaOrThrow(salidaId);
        Actividad actividad = salida.getActividad();
        LocalDateTime ahora = LocalDateTime.now(clock);

        // RN-01, RN-05, RN-02 (+tope), RN-03 y RN-04
        validarRN01EstadoYFechaFutura(salida, ahora);
        validarRN05Temporada(salida, actividad);
        int cantidad = solicitud.cantidadPersonas();
        validarRN02CupoDisponible(salida, actividad, cantidad, retenerCupo);
        validarRN03yRN04Participantes(solicitud.participantes(), actividad);

        // RN-07: más allá del horizonte de pronóstico
        long diasHastaSalida = ChronoUnit.DAYS.between(ahora.toLocalDate(), salida.getFechaHoraInicio().toLocalDate());
        if (diasHastaSalida > horizonteMaximoDias) {
            if (retenerCupo) {
                retenerCupoAtomicoOrThrow(salidaId, cantidad);
            }
            String motivo = String.format(
                    "RN-07: Salida a %d días (supera el horizonte de %d días). Reserva confirmada con clima pendiente de verificar.",
                    diasHastaSalida, horizonteMaximoDias);
            log.info(motivo);
            return new VerificacionRespuestaDTO(true, true, false, motivo);
        }

        // RN-06 y RN-08: consulta a Open-Meteo
        List<PronosticoHoraDTO> pronosticos;
        try {
            pronosticos = openMeteoClient.obtenerPronosticoVentana(
                    salida.getLatitud(), salida.getLongitud(),
                    salida.getFechaHoraInicio(), salida.getDuracionMinutos());
        } catch (ServicioExternoException ex) {
            log.warn("RN-08 activada para salida {}: {}. Se retiene cupo provisoriamente.", salidaId, ex.getMessage());
            if (retenerCupo) {
                retenerCupoAtomicoOrThrow(salidaId, cantidad);
            }
            return new VerificacionRespuestaDTO(true, false, true,
                    "RN-08: Servicio climático Open-Meteo no disponible temporalmente. Cupo retenido de forma provisoria (PENDIENTE_VALIDACION).");
        }

        Optional<String> incumplimientoClima = evaluarUmbralesRN06(pronosticos, actividad);
        if (incumplimientoClima.isPresent()) {
            throw new ReglaNegocioException(incumplimientoClima.get(), HttpStatus.UNPROCESSABLE_ENTITY);
        }

        // Viable: retener (RN-13) y registrar la evaluación solo con UPDATEs puntuales
        if (retenerCupo) {
            retenerCupoAtomicoOrThrow(salidaId, cantidad);
        }
        salidaRepository.registrarEvaluacion(salidaId, ahora);

        return new VerificacionRespuestaDTO(true, false, false,
                "Salida viable y condiciones climáticas favorables.");
    }

    /**
     * Lógica de Reevaluación (POST /salidas/{id}/reevaluaciones).
     * Valida propiedad (RN-12), consulta Open-Meteo y, si deja de ser viable (RN-11),
     * cambia la salida a SUSPENDIDA guardando motivo_suspension y fecha_ultima_evaluacion.
     * Cumple idempotencia (RN-15): si ya estaba SUSPENDIDA, devuelve el estado actual sin fallar.
     */

    @Transactional
    public ReevaluacionRespuestaDTO reevaluarSalida(Long salidaId, String usuarioSub, boolean esAdmin) {
        SalidaProgramada salida = obtenerSalidaOrThrow(salidaId);
        Actividad actividad = salida.getActividad();

        // RN-12
        validarRN12PropiedadPrestador(salida, usuarioSub, esAdmin);

        LocalDateTime ahora = LocalDateTime.now(clock);

        // RN-15: ya suspendida -> mismo veredicto, sin efectos nuevos
        if (salida.getEstado() == EstadoSalida.SUSPENDIDA) {
            log.info("RN-15: Reevaluación idempotente sobre salida {} que ya se encuentra SUSPENDIDA.", salidaId);
            return new ReevaluacionRespuestaDTO(salida.getId(), EstadoSalida.SUSPENDIDA, true,
                    salida.getMotivoSuspension(),
                    salida.getFechaUltimaEvaluacion() != null ? salida.getFechaUltimaEvaluacion() : ahora);
        }

        if (salida.getEstado() != EstadoSalida.PROGRAMADA) {
            throw new ReglaNegocioException(
                    "Solo se pueden reevaluar salidas en estado PROGRAMADA o SUSPENDIDA. Estado actual: " + salida.getEstado(),
                    HttpStatus.CONFLICT);
        }

        // RN-07: todavía no hay pronóstico
        long diasHastaSalida = ChronoUnit.DAYS.between(ahora.toLocalDate(), salida.getFechaHoraInicio().toLocalDate());
        if (diasHastaSalida > horizonteMaximoDias) {
            salidaRepository.registrarEvaluacion(salidaId, ahora);
            return new ReevaluacionRespuestaDTO(salida.getId(), EstadoSalida.PROGRAMADA, false,
                    "RN-07: La salida aún supera el horizonte de pronóstico de " + horizonteMaximoDias
                            + " días. Se mantiene PROGRAMADA.", ahora);
        }

        // Si Open-Meteo falla: ServicioExternoException -> 503 (NO se suspende por falta de datos)
        List<PronosticoHoraDTO> pronosticos = openMeteoClient.obtenerPronosticoVentana(
                salida.getLatitud(), salida.getLongitud(),
                salida.getFechaHoraInicio(), salida.getDuracionMinutos());

        Optional<String> incumplimientoClima = evaluarUmbralesRN06(pronosticos, actividad);

        if (incumplimientoClima.isPresent()) {
            // RN-11: solo cambia si sigue PROGRAMADA; se tocan únicamente estado, motivo y fecha
            String motivo = incumplimientoClima.get();
            salidaRepository.cambiarEstado(salidaId, EstadoSalida.PROGRAMADA, EstadoSalida.SUSPENDIDA, motivo, ahora);
            log.info("RN-11: Salida {} pasa a SUSPENDIDA. Motivo: {}", salidaId, motivo);
            return new ReevaluacionRespuestaDTO(salida.getId(), EstadoSalida.SUSPENDIDA, true, motivo, ahora);
        }

        salidaRepository.registrarEvaluacion(salidaId, ahora);
        return new ReevaluacionRespuestaDTO(salida.getId(), EstadoSalida.PROGRAMADA, false,
                "Condiciones climáticas dentro de los umbrales permitidos. La salida continúa PROGRAMADA.", ahora);
    }

    /**
     * Liberación atómica de cupos (POST /salidas/{id}/liberaciones) para compensación, rechazo en revalidación
     * o cancelación por parte del turista.
     */
    @Transactional
    public void liberarCupo(Long salidaId, LiberacionCupoDTO dto) {
        obtenerSalidaOrThrow(salidaId);
        salidaRepository.liberarCupoAtomico(salidaId, dto.cantidadPersonas());
        log.info("F-06: Se restituyeron {} cupos en la salida {}. Motivo: {}",
                dto.cantidadPersonas(), salidaId, dto.motivo());
    }

    // =========================================================================
    // MÉTODOS PRIVADOS DE VALIDACIÓN DE REGLAS DE NEGOCIO (RN-01 a RN-13)
    // =========================================================================

    private SalidaProgramada obtenerSalidaOrThrow(Long salidaId) {
        return salidaRepository.findConActividadYPrestadorById(salidaId)
                .orElseThrow(() -> new ReglaNegocioException(
                        "No existe la salida programada con id=" + salidaId, HttpStatus.NOT_FOUND));
    }

    private void validarRN01EstadoYFechaFutura(SalidaProgramada salida, LocalDateTime ahora) {
        if (salida.getEstado() != EstadoSalida.PROGRAMADA) {
            throw new ReglaNegocioException(
                    "RN-01: Solo se puede reservar una salida en estado PROGRAMADA (estado actual: " + salida.getEstado() + ").",
                    HttpStatus.CONFLICT);
        }
        if (!salida.getFechaHoraInicio().isAfter(ahora)) {
            throw new ReglaNegocioException(
                    "RN-01: No se puede reservar una salida cuya fecha/hora de inicio (" + salida.getFechaHoraInicio() + ") no es futura.",
                    HttpStatus.UNPROCESSABLE_ENTITY);
        }
    }

    private void validarRN05Temporada(SalidaProgramada salida, Actividad actividad) {
        if (!actividad.isActiva()) {
            throw new ReglaNegocioException("La actividad '" + actividad.getNombre() + "' no se encuentra activa.", HttpStatus.CONFLICT);
        }
        LocalDate fechaSalida = salida.getFechaHoraInicio().toLocalDate();
        LocalDate inicioTemp = actividad.getTemporadaInicio();
        LocalDate finTemp = actividad.getTemporadaFin();

        if (fechaSalida.isBefore(inicioTemp) || fechaSalida.isAfter(finTemp)) {
            throw new ReglaNegocioException(
                    String.format("RN-05: La fecha de la salida (%s) está fuera de la temporada habilitada de la actividad (%s a %s).",
                            fechaSalida, inicioTemp, finTemp),
                    HttpStatus.UNPROCESSABLE_ENTITY);
        }
    }

    private void validarRN02CupoDisponible(SalidaProgramada salida, Actividad actividad,
                                           int cantidadSolicitada, boolean verificarCupo) {
        if (actividad.getTopeParticipantes() != null && cantidadSolicitada > actividad.getTopeParticipantes()) {
            throw new ReglaNegocioException(
                    String.format("RN-09: La cantidad de participantes (%d) supera el tope permitido por la actividad (%d).",
                            cantidadSolicitada, actividad.getTopeParticipantes()),
                    HttpStatus.UNPROCESSABLE_ENTITY);
        }
        if (verificarCupo && salida.getCupoDisponible() < cantidadSolicitada) {
            throw new ReglaNegocioException(
                    String.format("RN-02: Cupo disponible insuficiente. Solicitado: %d, disponible: %d.",
                            cantidadSolicitada, salida.getCupoDisponible()),
                    HttpStatus.CONFLICT);
        }
    }

    private void validarRN03yRN04Participantes(List<ParticipanteDTO> participantes, Actividad actividad) {
        for (int i = 0; i < participantes.size(); i++) {
            ParticipanteDTO p = participantes.get(i);
            int nro = i + 1;

            // RN-03: Edad mínima (y máxima, si existe)
            if (actividad.getEdadMinima() != null && p.edad() < actividad.getEdadMinima()) {
                throw new ReglaNegocioException(
                        String.format("RN-03: El participante #%d (edad %d años) no cumple la edad mínima requerida (%d años).",
                                nro, p.edad(), actividad.getEdadMinima()),
                        HttpStatus.UNPROCESSABLE_ENTITY);
            }
            if (actividad.getEdadMaxima() != null && p.edad() > actividad.getEdadMaxima()) {
                throw new ReglaNegocioException(
                        String.format("RN-03: El participante #%d (edad %d años) supera la edad máxima permitida (%d años).",
                                nro, p.edad(), actividad.getEdadMaxima()),
                        HttpStatus.UNPROCESSABLE_ENTITY);
            }

            // RN-04: Nivel de dificultad declarado >= dificultad exigida de la actividad
            if (!p.nivelDeclarado().cumple(actividad.getDificultad())) {
                throw new ReglaNegocioException(
                        String.format("RN-04: El participante #%d declaró nivel %s, que es inferior a la dificultad exigida por la actividad (%s).",
                                nro, p.nivelDeclarado(), actividad.getDificultad()),
                        HttpStatus.UNPROCESSABLE_ENTITY);
            }
        }
    }

    /**
     * RN-06: Compara viento, probabilidad de precipitación y rango de temperatura de cada hora
     * dentro de la ventana de la salida contra los umbrales de la Actividad.
     * Si algún valor excede el umbral, devuelve el detalle exacto del valor que falló.
     */

    private Optional<String> evaluarUmbralesRN06(List<PronosticoHoraDTO> pronosticos, Actividad actividad) {
        for (PronosticoHoraDTO h : pronosticos) {
            // 1. Viento máximo
            if (actividad.getMaxVientoKmh() != null
                    && h.vientoKmh().compareTo(actividad.getMaxVientoKmh()) > 0) {
                return Optional.of(String.format(
                        "RN-06: Clima adverso a las %s. El viento pronosticado (%s km/h) supera el umbral máximo permitido (%s km/h).",
                        h.fechaHora(), h.vientoKmh(), actividad.getMaxVientoKmh()));
            }

            // 2. Probabilidad de precipitación máxima
            if (actividad.getMaxProbPrecipitacion() != null
                    && h.probabilidadPrecipitacion() > actividad.getMaxProbPrecipitacion()) {
                return Optional.of(String.format(
                        "RN-06: Clima adverso a las %s. La probabilidad de precipitación (%d%%) supera el umbral máximo permitido (%d%%).",
                        h.fechaHora(), h.probabilidadPrecipitacion(), actividad.getMaxProbPrecipitacion()));
            }

            // 3. Temperatura mínima
            if (actividad.getMinTemperaturaC() != null
                    && h.temperaturaC().compareTo(actividad.getMinTemperaturaC()) < 0) {
                return Optional.of(String.format(
                        "RN-06: Clima adverso a las %s. La temperatura pronosticada (%s °C) es inferior a la temperatura mínima permitida (%s °C).",
                        h.fechaHora(), h.temperaturaC(), actividad.getMinTemperaturaC()));
            }

            // 4. Temperatura máxima
            if (actividad.getMaxTemperaturaC() != null
                    && h.temperaturaC().compareTo(actividad.getMaxTemperaturaC()) > 0) {
                return Optional.of(String.format(
                        "RN-06: Clima adverso a las %s. La temperatura pronosticada (%s °C) supera la temperatura máxima permitida (%s °C).",
                        h.fechaHora(), h.temperaturaC(), actividad.getMaxTemperaturaC()));
            }
        }
        return Optional.empty();
    }

    /**
     * RN-13: Ejecuta el UPDATE atómico condicionado en la BD. Si devuelve 0 filas actualizadas,
     * otra reserva concurrente agotó el cupo.
     */

    private void retenerCupoAtomicoOrThrow(Long salidaId, int cantidad) {
        int filasActualizadas = salidaRepository.retenerCupoAtomico(salidaId, cantidad);
        if (filasActualizadas == 0) {
            throw new ReglaNegocioException(
                    "RN-02 / RN-13: No se pudo retener el cupo de forma atómica; no hay cupo suficiente disponible para "
                            + cantidad + " participante(s).",
                    HttpStatus.CONFLICT);
        }
    }

    /**
     * RN-12: Un prestador solo puede gestionar y reevaluar sus propias salidas.
     * Si no es ADMIN y el sub del JWT no coincide con el keycloak_user_id del Prestador dueño, lanza 403.
     */
    
    private void validarRN12PropiedadPrestador(SalidaProgramada salida, String usuarioSub, boolean esAdmin) {
        if (esAdmin) {
            return;
        }
        String duenioSub = salida.getActividad().getPrestador().getKeycloakUserId();
        if (usuarioSub == null || !usuarioSub.equals(duenioSub)) {
            throw new AccesoDenegadoPropiedadException(
                    "RN-12: Acceso denegado. El prestador autenticado no es dueño de la salida id=" + salida.getId());
        }
    }
}
