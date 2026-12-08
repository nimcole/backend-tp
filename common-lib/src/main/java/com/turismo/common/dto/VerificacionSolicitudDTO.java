package com.turismo.common.dto;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;

public record VerificacionSolicitudDTO(
        @NotEmpty @Valid List<ParticipanteDTO> participantes
) {
    /** La cantidad de cupos a retener sale de la lista. */
    public int cantidadPersonas() {
        return participantes.size();
    }
}