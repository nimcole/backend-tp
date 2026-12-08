package com.turismo.oferta.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.turismo.common.enums.EstadoSalida;
import com.turismo.common.enums.NivelDificultad;
import com.turismo.oferta.entity.Actividad;
import com.turismo.oferta.entity.Prestador;
import com.turismo.oferta.entity.SalidaProgramada;

public record SalidaResponseDTO(
        Long id,
        Long actividadId,
        String actividadNombre,
        String actividadTipo,
        NivelDificultad dificultadExigida,
        Integer edadMinima,
        Integer edadMaxima,
        Integer topeParticipantes,
        Long prestadorId,
        String prestadorRazonSocial,
        String prestadorKeycloakUserId,
        LocalDateTime fechaHoraInicio,
        LocalDateTime fechaHoraFin,
        Integer duracionMinutos,
        BigDecimal latitud,
        BigDecimal longitud,
        Integer cupoTotal,
        Integer cupoDisponible,
        EstadoSalida estado,
        String motivoSuspension,
        LocalDateTime fechaUltimaEvaluacion
) {
    public static SalidaResponseDTO fromEntity(SalidaProgramada s) {
        Actividad a = s.getActividad();
        Prestador p = a != null ? a.getPrestador() : null;
        return new SalidaResponseDTO(
                s.getId(),
                a != null ? a.getId() : null,
                a != null ? a.getNombre() : null,
                a != null ? a.getTipo() : null,
                a != null ? a.getDificultad() : null,
                a != null ? a.getEdadMinima() : null,
                a != null ? a.getEdadMaxima() : null,
                a != null ? a.getTopeParticipantes() : null,
                p != null ? p.getId() : null,
                p != null ? p.getRazonSocial() : null,
                p != null ? p.getKeycloakUserId() : null,
                s.getFechaHoraInicio(),
                s.getFechaHoraFin(),
                s.getDuracionMinutos(),
                s.getLatitud(),
                s.getLongitud(),
                s.getCupoTotal(),
                s.getCupoDisponible(),
                s.getEstado(),
                s.getMotivoSuspension(),
                s.getFechaUltimaEvaluacion()
        );
    }
}