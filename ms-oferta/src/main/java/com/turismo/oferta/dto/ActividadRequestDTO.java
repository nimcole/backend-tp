package com.turismo.oferta.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.turismo.common.enums.NivelDificultad;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record ActividadRequestDTO(
        /** Opcional para rol PRESTADOR (se toma de su JWT sub); utilizado si crea un ADMIN. */
        Long prestadorId,

        @NotBlank(message = "El nombre de la actividad es obligatorio")
        String nombre,

        @NotBlank(message = "El tipo de actividad es obligatorio (ej. TREKKING, KAYAK, CABALGATA)")
        String tipo,

        String descripcion,

        @NotNull(message = "El nivel de dificultad exigida es obligatorio")
        NivelDificultad dificultad,

        @NotNull(message = "La edad mínima es obligatoria")
        @Min(value = 0, message = "La edad mínima no puede ser negativa")
        Integer edadMinima,

        @Min(value = 1, message = "La edad máxima debe ser mayor a 0")
        Integer edadMaxima,

        @Min(value = 1, message = "El tope de participantes debe ser al menos 1")
        @Max(value = 10, message = "El tope de participantes por reserva no puede superar 10 (RN-09)")
        Integer topeParticipantes,

        @NotNull(message = "La fecha de inicio de temporada es obligatoria")
        LocalDate temporadaInicio,

        @NotNull(message = "La fecha de fin de temporada es obligatoria")
        LocalDate temporadaFin,

        @NotNull(message = "El umbral de viento máximo (maxVientoKmh) es obligatorio")
        @DecimalMin(value = "0.0", inclusive = false, message = "El viento máximo debe ser mayor a 0")
        BigDecimal maxVientoKmh,

        @NotNull(message = "El umbral de probabilidad de precipitación máxima es obligatorio")
        @Min(value = 0, message = "La probabilidad de precipitación debe estar entre 0 y 100")
        @Max(value = 100, message = "La probabilidad de precipitación debe estar entre 0 y 100")
        Integer maxProbPrecipitacion,

        @NotNull(message = "El umbral de temperatura mínima (minTemperaturaC) es obligatorio")
        BigDecimal minTemperaturaC,

        @NotNull(message = "El umbral de temperatura máxima (maxTemperaturaC) es obligatorio")
        BigDecimal maxTemperaturaC,

        Boolean activa
) {
    public Integer topeParticipantesOrDefault() {
        return topeParticipantes != null ? topeParticipantes : 10;
    }

    public boolean activaOrDefault() {
        return activa == null || activa;
    }
}