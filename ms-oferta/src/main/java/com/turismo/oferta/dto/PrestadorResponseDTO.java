package com.turismo.oferta.dto;

import com.turismo.oferta.entity.Prestador;

public record PrestadorResponseDTO(
        Long id,
        String keycloakUserId,
        String razonSocial,
        String cuit,
        String email,
        boolean habilitado
) {
    public static PrestadorResponseDTO fromEntity(Prestador p) {
        return new PrestadorResponseDTO(
                p.getId(),
                p.getKeycloakUserId(),
                p.getRazonSocial(),
                p.getCuit(),
                p.getEmail(),
                p.isHabilitado()
        );
    }
}