package com.turismo.common.excepciones;

import org.springframework.http.HttpStatus;

public abstract class ExcepcionBase extends RuntimeException {

    private final HttpStatus status;

    protected ExcepcionBase(String mensaje, HttpStatus status) {
        super(mensaje);
        this.status = status;
    }

    protected ExcepcionBase(String mensaje, HttpStatus status, Throwable causa) {
        super(mensaje, causa);
        this.status = status;
    }

    public HttpStatus getStatus() {
        return status;
    }
}