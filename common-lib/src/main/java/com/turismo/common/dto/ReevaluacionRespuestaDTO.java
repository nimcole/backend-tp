package com.turismo.common.dto;

import java.time.LocalDateTime;

import com.turismo.common.enums.EstadoSalida;

public record ReevaluacionRespuestaDTO(
        Long salidaId,
        EstadoSalida estadoSalida,
        boolean salidaSuspendida,
        String motivo,
        LocalDateTime fechaEvaluacion
) {}