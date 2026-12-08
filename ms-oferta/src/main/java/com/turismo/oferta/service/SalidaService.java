package com.turismo.oferta.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.turismo.common.enums.EstadoSalida;
import com.turismo.common.excepciones.ReglaNegocioException;
import com.turismo.oferta.config.SeguridadUtils;
import com.turismo.oferta.dto.SalidaRequestDTO;
import com.turismo.oferta.dto.SalidaResponseDTO;
import com.turismo.oferta.entity.Actividad;
import com.turismo.oferta.entity.SalidaProgramada;
import com.turismo.oferta.repository.ActividadRepository;
import com.turismo.oferta.repository.SalidaRepository;

import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Predicate;

/**
 * Servicio de negocio para la programación, modificación y consulta pública de Salidas (F-03 y F-04).
 * Aplica las reglas RN-12 (propiedad del prestador sobre la actividad) y RN-05 (fecha de salida
 * dentro de la temporada habilitada de la actividad).
 */
@Service
public class SalidaService {

    private final SalidaRepository salidaRepository;
    private final ActividadRepository actividadRepository;
    private final Clock clock;

    public SalidaService(SalidaRepository salidaRepository, ActividadRepository actividadRepository, Clock clock) {
        this.salidaRepository = salidaRepository;
        this.actividadRepository = actividadRepository;
        this.clock = clock;
    }

    /**
     * F-03, RN-12 y RN-05: Programa una nueva salida para una actividad.
     * - Verifica que la actividad exista, esté activa y pertenezca al prestador autenticado (RN-12).
     * - Verifica que la fecha sea futura y caiga dentro de la temporada de la actividad (RN-05).
     * - Inicializa la salida en estado PROGRAMADA con cupoDisponible igual al cupoTotal.
     */
    @Transactional
    public SalidaResponseDTO programar(SalidaRequestDTO dto, String usuarioSub, boolean esAdmin) {
        Actividad actividad = obtenerActividadConPrestador(dto.actividadId());

        SeguridadUtils.validarPropiedadRN12(actividad.getPrestador(), usuarioSub, esAdmin,
                "RN-12: Acceso denegado. No puede programar salidas sobre una actividad de otro prestador.");
        validarFechaFutura(dto.fechaHoraInicio());
        validarActividadHabilitadaYTemporadaRN05(actividad, dto.fechaHoraInicio());

        SalidaProgramada s = new SalidaProgramada();
        s.setActividad(actividad);
        s.setFechaHoraInicio(dto.fechaHoraInicio());
        s.setDuracionMinutos(dto.duracionMinutos());
        s.setLatitud(dto.latitud());
        s.setLongitud(dto.longitud());
        s.setCupoTotal(dto.cupoTotal());
        s.setCupoDisponible(dto.cupoTotal());
        s.setEstado(EstadoSalida.PROGRAMADA);

        SalidaProgramada guardada = salidaRepository.save(s);
        return SalidaResponseDTO.fromEntity(guardada);
    }

    /**
     * F-04: Consulta pública de salidas futuras usando JPA Specification (evita errores con NULL en PostgreSQL),
     * filtrando opcionalmente por actividadId, tipo de actividad, fecha y disponibilidad de cupos.
     */
    @Transactional(readOnly = true)
    public List<SalidaResponseDTO> listarPublico(Long actividadId, String tipo, LocalDate fecha, Boolean disponibilidad) {
        LocalDateTime ahora = LocalDateTime.now(clock);

        Specification<SalidaProgramada> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            Join<SalidaProgramada, Actividad> actividadJoin = root.join("actividad");

            // Solo mostrar salidas futuras en el catálogo público
            predicates.add(cb.greaterThan(root.get("fechaHoraInicio"), ahora));

            if (actividadId != null) {
                predicates.add(cb.equal(actividadJoin.get("id"), actividadId));
            }
            if (tipo != null && !tipo.isBlank()) {
                predicates.add(cb.equal(cb.lower(actividadJoin.get("tipo")), tipo.trim().toLowerCase()));
            }
            if (fecha != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("fechaHoraInicio"), fecha.atStartOfDay()));
                predicates.add(cb.lessThanOrEqualTo(root.get("fechaHoraInicio"), fecha.atTime(LocalTime.MAX)));
            }
            if (disponibilidad != null) {
                if (disponibilidad) {
                    predicates.add(cb.greaterThan(root.get("cupoDisponible"), 0));
                    predicates.add(cb.equal(root.get("estado"), EstadoSalida.PROGRAMADA));
                } else {
                    predicates.add(cb.or(
                            cb.equal(root.get("cupoDisponible"), 0),
                            cb.notEqual(root.get("estado"), EstadoSalida.PROGRAMADA)
                    ));
                }
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        return salidaRepository.findAll(spec, Sort.by(Sort.Direction.ASC, "fechaHoraInicio")).stream()
                .map(SalidaResponseDTO::fromEntity)
                .toList();
    }

    /**
     * F-04: Consulta pública del detalle, estado y cupo disponible de una salida por su ID.
     */
    @Transactional(readOnly = true)
    public SalidaResponseDTO obtenerPorId(Long id) {
        SalidaProgramada s = obtenerSalidaConActividadYPrestador(id);
        return SalidaResponseDTO.fromEntity(s);
    }

    /**
     * F-03, RN-12 y RN-05: Modifica los datos de una salida programada existente.
     * - Valida que la salida pertenezca al prestador autenticado (RN-12).
     * - Impide editar salidas que ya no estén en estado PROGRAMADA (ej. SUSPENDIDA o REALIZADA).
     * - Valida que la nueva fecha sea futura y caiga dentro de la temporada habilitada de la actividad (RN-05).
     * - Ajusta el cupoDisponible proporcionalmente sin permitir un cupoTotal menor a los cupos ya reservados.
     */
    @Transactional
    public SalidaResponseDTO actualizar(Long id, SalidaRequestDTO dto, String usuarioSub, boolean esAdmin) {
        SalidaProgramada s = obtenerSalidaConActividadYPrestador(id);

        SeguridadUtils.validarPropiedadRN12(s.getActividad().getPrestador(), usuarioSub, esAdmin,
                "RN-12: Acceso denegado. No puede modificar una salida que pertenece a otro prestador.");

        if (s.getEstado() != EstadoSalida.PROGRAMADA) {
            throw new ReglaNegocioException(
                    "Solo se pueden modificar salidas en estado PROGRAMADA (estado actual: " + s.getEstado() + ").",
                    HttpStatus.CONFLICT);
        }

        Actividad actividadDestino = s.getActividad();
        if (!dto.actividadId().equals(actividadDestino.getId())) {
            actividadDestino = obtenerActividadConPrestador(dto.actividadId());
            SeguridadUtils.validarPropiedadRN12(actividadDestino.getPrestador(), usuarioSub, esAdmin,
                    "RN-12: Acceso denegado. No puede reasignar la salida a una actividad de otro prestador.");
        }

        validarFechaFutura(dto.fechaHoraInicio());
        validarActividadHabilitadaYTemporadaRN05(actividadDestino, dto.fechaHoraInicio());

        int cuposReservados = s.getCupoTotal() - s.getCupoDisponible();
        if (dto.cupoTotal() < cuposReservados) {
            throw new ReglaNegocioException(
                    String.format("El nuevo cupo total (%d) no puede ser menor a la cantidad de cupos ya reservados (%d).",
                            dto.cupoTotal(), cuposReservados),
                    HttpStatus.CONFLICT);
        }

        s.setActividad(actividadDestino);
        s.setFechaHoraInicio(dto.fechaHoraInicio());
        s.setDuracionMinutos(dto.duracionMinutos());
        s.setLatitud(dto.latitud());
        s.setLongitud(dto.longitud());
        s.setCupoTotal(dto.cupoTotal());
        s.setCupoDisponible(dto.cupoTotal() - cuposReservados);

        return SalidaResponseDTO.fromEntity(salidaRepository.save(s));
    }

    /**
     * Verifica que la fecha y hora de inicio de la salida sea posterior al instante actual.
     */
    private void validarFechaFutura(LocalDateTime fechaHoraInicio) {
        LocalDateTime ahora = LocalDateTime.now(clock);
        if (!fechaHoraInicio.isAfter(ahora)) {
            throw new ReglaNegocioException(
                    "La fecha y hora de inicio de la salida (" + fechaHoraInicio + ") debe ser futura.",
                    HttpStatus.UNPROCESSABLE_ENTITY);
        }
    }

    /**
     * RN-05: Verifica que la actividad esté activa, su prestador habilitado y que la fecha de la salida
     * caiga dentro del rango [temporadaInicio, temporadaFin] de la actividad.
     */
    private void validarActividadHabilitadaYTemporadaRN05(Actividad actividad, LocalDateTime fechaHoraInicio) {
        if (!actividad.isActiva()) {
            throw new ReglaNegocioException(
                    "La actividad '" + actividad.getNombre() + "' no se encuentra activa para programar salidas.",
                    HttpStatus.CONFLICT);
        }
        if (!actividad.getPrestador().isHabilitado()) {
            throw new ReglaNegocioException(
                    "El prestador dueño de la actividad no se encuentra habilitado.",
                    HttpStatus.CONFLICT);
        }

        LocalDate fechaSalida = fechaHoraInicio.toLocalDate();
        LocalDate inicioTemp = actividad.getTemporadaInicio();
        LocalDate finTemp = actividad.getTemporadaFin();

        if (fechaSalida.isBefore(inicioTemp) || fechaSalida.isAfter(finTemp)) {
            throw new ReglaNegocioException(
                    String.format("RN-05: La fecha de la salida (%s) está fuera de la temporada habilitada de la actividad (%s a %s).",
                            fechaSalida, inicioTemp, finTemp),
                    HttpStatus.UNPROCESSABLE_ENTITY);
        }
    }

    /**
     * Busca la Actividad con su Prestador o lanza 404 Not Found.
     */
    private Actividad obtenerActividadConPrestador(Long actividadId) {
        return actividadRepository.findConPrestadorById(actividadId)
                .orElseThrow(() -> new ReglaNegocioException(
                        "No existe la actividad con id=" + actividadId, HttpStatus.NOT_FOUND));
    }

    /**
     * Busca la SalidaProgramada con su Actividad y Prestador o lanza 404 Not Found.
     */
    private SalidaProgramada obtenerSalidaConActividadYPrestador(Long salidaId) {
        return salidaRepository.findConActividadYPrestadorById(salidaId)
                .orElseThrow(() -> new ReglaNegocioException(
                        "No existe la salida programada con id=" + salidaId, HttpStatus.NOT_FOUND));
    }
}