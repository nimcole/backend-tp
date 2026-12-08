package com.turismo.common.excepciones;

import org.springframework.http.HttpStatus;

public class AccesoDenegadoPropiedadException extends ExcepcionBase {

    public AccesoDenegadoPropiedadException(String mensaje) {
        super(mensaje, HttpStatus.FORBIDDEN);
    }
}