package com.turismo.oferta.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * DTO de entrada para programar o modificar una salida (F-03).
 * No expone el campo estado para evitar que un PUT saltee las transiciones controladas por RN-11.
 */
public record SalidaRequestDTO(
        @NotNull(message = "El id de la actividad (actividadId) es obligatorio")
        Long actividadId,

        @NotNull(message = "La fecha y hora de inicio es obligatoria")
        LocalDateTime fechaHoraInicio,

        @NotNull(message = "La duración en minutos es obligatoria")
        @Min(value = 15, message = "La duración mínima de una salida es de 15 minutos")
        Integer duracionMinutos,

        @NotNull(message = "La latitud es obligatoria")
        @DecimalMin(value = "-90.0", message = "La latitud debe estar entre -90 y 90")
        @DecimalMax(value = "90.0", message = "La latitud debe estar entre -90 y 90")
        BigDecimal latitud,

        @NotNull(message = "La longitud es obligatoria")
        @DecimalMin(value = "-180.0", message = "La longitud debe estar entre -180 y 180")
        @DecimalMax(value = "180.0", message = "La longitud debe estar entre -180 y 180")
        BigDecimal longitud,

        @NotNull(message = "El cupo total es obligatorio")
        @Min(value = 1, message = "El cupo total debe ser al menos 1")
        Integer cupoTotal
) {
}