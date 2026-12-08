package com.turismo.oferta.config;

import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.turismo.common.excepciones.ErrorRespuesta;
import com.turismo.common.excepciones.ExcepcionBase;

/**
 * Manejador global de excepciones que utiliza ErrorRespuesta (ProblemDetail) de common-lib.
 * Convierte ReglaNegocioException -> 422/409, AccesoDenegadoPropiedadException -> 403,
 * ServicioExternoException -> 503 y errores de formato/validación -> 400.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(ExcepcionBase.class)
    public ResponseEntity<ProblemDetail> handleExcepcionBase(ExcepcionBase ex) {
        ProblemDetail problem = ErrorRespuesta.de(ex);
        return ResponseEntity.status(ex.getStatus()).body(problem);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ProblemDetail> handleValidation(MethodArgumentNotValidException ex) {
        String detalles = ex.getBindingResult().getFieldErrors().stream()
                .map(fe -> fe.getField() + ": " + fe.getDefaultMessage())
                .collect(Collectors.joining("; "));
        ProblemDetail problem = ErrorRespuesta.de(HttpStatus.BAD_REQUEST, detalles);
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(problem);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ProblemDetail> handleJsonMalformed(HttpMessageNotReadableException ex) {
        ProblemDetail problem = ErrorRespuesta.de(
                HttpStatus.BAD_REQUEST,
                "El cuerpo de la solicitud JSON es inválido o está mal formado.");
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(problem);
    }
}