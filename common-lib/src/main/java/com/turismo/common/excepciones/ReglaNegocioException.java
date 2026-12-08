package com.turismo.common.excepciones;

import org.springframework.http.HttpStatus;

public class ReglaNegocioException extends ExcepcionBase {

    /** Por defecto responde 422. */
    public ReglaNegocioException(String mensaje) {
        super(mensaje, HttpStatus.UNPROCESSABLE_ENTITY);
    }

    /** Para casos de conflicto, usar HttpStatus.CONFLICT (409). */
    public ReglaNegocioException(String mensaje, HttpStatus status) {
        super(mensaje, status);
    }
}