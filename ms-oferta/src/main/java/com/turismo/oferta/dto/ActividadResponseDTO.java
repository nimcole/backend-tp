package com.turismo.oferta.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.turismo.common.enums.NivelDificultad;
import com.turismo.oferta.entity.Actividad;

public record ActividadResponseDTO(
        Long id,
        Long prestadorId,
        String prestadorRazonSocial,
        String prestadorKeycloakUserId,
        String nombre,
        String tipo,
        String descripcion,
        NivelDificultad dificultad,
        Integer edadMinima,
        Integer edadMaxima,
        Integer topeParticipantes,
        LocalDate temporadaInicio,
        LocalDate temporadaFin,
        BigDecimal maxVientoKmh,
        Integer maxProbPrecipitacion,
        BigDecimal minTemperaturaC,
        BigDecimal maxTemperaturaC,
        boolean activa
) {
    public static ActividadResponseDTO fromEntity(Actividad a) {
        return new ActividadResponseDTO(
                a.getId(),
                a.getPrestador() != null ? a.getPrestador().getId() : null,
                a.getPrestador() != null ? a.getPrestador().getRazonSocial() : null,
                a.getPrestador() != null ? a.getPrestador().getKeycloakUserId() : null,
                a.getNombre(),
                a.getTipo(),
                a.getDescripcion(),
                a.getDificultad(),
                a.getEdadMinima(),
                a.getEdadMaxima(),
                a.getTopeParticipantes(),
                a.getTemporadaInicio(),
                a.getTemporadaFin(),
                a.getMaxVientoKmh(),
                a.getMaxProbPrecipitacion(),
                a.getMinTemperaturaC(),
                a.getMaxTemperaturaC(),
                a.isActiva()
        );
    }
}