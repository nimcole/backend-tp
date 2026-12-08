package com.turismo.common.excepciones;

import org.springframework.http.HttpStatus;

public class ServicioExternoException extends ExcepcionBase {

    public ServicioExternoException(String mensaje) {
        super(mensaje, HttpStatus.SERVICE_UNAVAILABLE);
    }

    public ServicioExternoException(String mensaje, Throwable causa) {
        super(mensaje, HttpStatus.SERVICE_UNAVAILABLE, causa);
    }
}