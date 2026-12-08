package com.turismo.common.dto;

public record VerificacionRespuestaDTO(
        boolean viable,
        boolean climaPendienteVerificar,
        boolean pendienteValidacionPorFallaClima,
        String motivo
) {}