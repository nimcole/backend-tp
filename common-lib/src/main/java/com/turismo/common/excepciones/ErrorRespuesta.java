package com.turismo.common.excepciones;

import java.time.Instant;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;

public final class ErrorRespuesta {

    private ErrorRespuesta() {}

    public static ProblemDetail de(ExcepcionBase ex) {
        return de(ex.getStatus(), ex.getMessage());
    }

    public static ProblemDetail de(HttpStatus status, String detalle) {
        ProblemDetail problema = ProblemDetail.forStatusAndDetail(status, detalle);
        problema.setTitle(status.getReasonPhrase());
        problema.setProperty("timestamp", Instant.now().toString());
        return problema;
    }
}