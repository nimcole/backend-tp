package com.turismo.oferta.config;

import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;

import com.turismo.common.excepciones.AccesoDenegadoPropiedadException;
import com.turismo.common.seguridad.Claims;
import com.turismo.common.seguridad.Roles;
import com.turismo.oferta.entity.Prestador;

/**
 * Componente utilitario centralizado para extraer datos del token JWT (claim sub y rol ADMIN)
 * y validar la regla de propiedad RN-12 sin duplicar lógica entre controladores y servicios.
 */
public final class SeguridadUtils {

    private SeguridadUtils() {
    }

    /**
     * Extrae el identificador de usuario (claim "sub") del token JWT de Keycloak.
     */
    public static String extraerSub(Authentication authentication) {
        if (authentication == null) {
            return null;
        }
        if (authentication.getPrincipal() instanceof Jwt jwt) {
            return jwt.getClaimAsString(Claims.SUB);
        }
        return authentication.getName();
    }

    /**
     * Verifica si el usuario autenticado posee el rol ADMIN.
     */
    public static boolean tieneRolAdmin(Authentication authentication) {
        if (authentication == null || authentication.getAuthorities() == null) {
            return false;
        }
        String rolAdmin = "ROLE_" + Roles.ADMIN;
        return authentication.getAuthorities().stream()
                .anyMatch(a -> rolAdmin.equals(a.getAuthority()) || Roles.ADMIN.equals(a.getAuthority()));
    }

    /**
     * RN-12: Verifica que el usuario autenticado sea ADMIN o que su claim sub coincida
     * con el keycloakUserId del Prestador dueño del recurso. Si no coincide, lanza 403 Forbidden.
     */
    public static void validarPropiedadRN12(Prestador duenio, String usuarioSub, boolean esAdmin, String mensajeError) {
        if (esAdmin) {
            return;
        }
        if (duenio == null || usuarioSub == null || !usuarioSub.equals(duenio.getKeycloakUserId())) {
            throw new AccesoDenegadoPropiedadException(mensajeError);
        }
    }
}