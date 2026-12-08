package com.turismo.common.seguridad;

public final class Claims {
    /** Identificador unico del usuario en Keycloak. */
    public static final String SUB = "sub";
    /** Donde Keycloak guarda los roles dentro del JWT: realm_access -> roles. */
    public static final String REALM_ACCESS = "realm_access";
    public static final String ROLES = "roles";

    private Claims() {}
}