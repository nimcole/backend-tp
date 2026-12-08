package com.turismo.oferta.client.dto;

import java.math.BigDecimal;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Mapea el JSON que devuelve https://api.open-meteo.com/v1/forecast
 */

@JsonIgnoreProperties(ignoreUnknown = true)
public record OpenMeteoResponseDTO(
        Double latitude,
        Double longitude,
        HourlyData hourly
) {
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record HourlyData(
            List<String> time,
            @JsonProperty("temperature_2m") List<BigDecimal> temperature2m,
            @JsonProperty("precipitation_probability") List<Integer> precipitationProbability,
            @JsonProperty("wind_speed_10m") List<BigDecimal> windSpeed10m
    ) {}
}
