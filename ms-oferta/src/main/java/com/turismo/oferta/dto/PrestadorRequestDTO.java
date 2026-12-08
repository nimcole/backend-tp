package com.turismo.oferta.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

public record PrestadorRequestDTO(
        @NotBlank(message = "El identificador de usuario en Keycloak (keycloakUserId) es obligatorio")
        String keycloakUserId,

        @NotBlank(message = "La razón social es obligatoria")
        String razonSocial,

        @NotBlank(message = "El CUIT es obligatorio")
        String cuit,

        @NotBlank(message = "El email es obligatorio")
        @Email(message = "El formato del email es inválido")
        String email,

        Boolean habilitado
) {
    public boolean habilitadoOrDefault() {
        return habilitado == null || habilitado;
    }
}