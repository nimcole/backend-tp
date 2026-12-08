package com.turismo.common.dto;

import jakarta.validation.constraints.Min;

public record LiberacionCupoDTO(
        @Min(1) int cantidadPersonas,
        String motivo
) {}