package com.turismo.oferta.client.dto;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Representa los datos meteorológicos de una hora puntual dentro de la ventana de la salida.
 */

public record PronosticoHoraDTO(

        LocalDateTime fechaHora,
        BigDecimal temperaturaC,
        Integer probabilidadPrecipitacion,
        BigDecimal vientoKmh
) {}