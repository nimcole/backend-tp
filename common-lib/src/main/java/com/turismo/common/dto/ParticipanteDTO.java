package com.turismo.common.dto;

import com.turismo.common.enums.NivelDificultad;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record ParticipanteDTO(
        @NotNull @Min(0) Integer edad,
        @NotNull NivelDificultad nivelDeclarado
) {}