package com.turismo.oferta.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import com.turismo.common.excepciones.ServicioExternoException;
import com.turismo.oferta.client.dto.PronosticoHoraDTO;

class OpenMeteoClientTest {

    private MockRestServiceServer mockServer;
    private OpenMeteoClient openMeteoClient;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://api.open-meteo.com/v1/forecast");
        mockServer = MockRestServiceServer.bindTo(builder).build();
        openMeteoClient = new OpenMeteoClient(builder.build());
    }

    @Test
    @DisplayName("Filtra correctamente las horas dentro de [10:00, 13:00) excluyendo las 09:00 y las 13:00")
    void obtenerPronosticoVentana_FiltraHorasCorrectamente() {
        String jsonRespuesta = """
                {
                  "latitude": -31.98,
                  "longitude": -64.93,
                  "hourly": {
                    "time": [
                      "2026-11-15T09:00",
                      "2026-11-15T10:00",
                      "2026-11-15T11:00",
                      "2026-11-15T12:00",
                      "2026-11-15T13:00"
                    ],
                    "temperature_2m": [14.0, 16.5, 18.0, 19.5, 21.0],
                    "precipitation_probability": [0, 10, 15, 20, 50],
                    "wind_speed_10m": [10.0, 12.0, 14.5, 18.0, 35.0]
                  }
                }
                """;

        mockServer.expect(requestTo(Matchers.allOf(
                        Matchers.startsWith("https://api.open-meteo.com/v1/forecast"),
                        Matchers.containsString("hourly=temperature_2m,precipitation_probability,wind_speed_10m"),
                        Matchers.containsString("start_date=2026-11-15"),
                        Matchers.containsString("end_date=2026-11-15"))))
                .andRespond(withSuccess(jsonRespuesta, MediaType.APPLICATION_JSON));

        LocalDateTime inicio = LocalDateTime.of(2026, 11, 15, 10, 0);
        List<PronosticoHoraDTO> resultado = openMeteoClient.obtenerPronosticoVentana(
                new BigDecimal("-31.98"), new BigDecimal("-64.93"), inicio, 180);

        // Para salida de 10:00 a 13:00 (180 min), solo deben entrar 10:00, 11:00 y 12:00 (NO las 13:00)
        assertEquals(3, resultado.size());
        assertEquals(LocalDateTime.of(2026, 11, 15, 10, 0), resultado.get(0).fechaHora());
        assertEquals(LocalDateTime.of(2026, 11, 15, 12, 0), resultado.get(2).fechaHora());
        mockServer.verify();
    }

    @Test
    @DisplayName("RN-08: Error 5xx de Open-Meteo se traduce en ServicioExternoException")
    void obtenerPronosticoVentana_Error5xxLanzaServicioExternoException() {
        mockServer.expect(requestTo(Matchers.startsWith("https://api.open-meteo.com/v1/forecast")))
                .andRespond(withServerError());

        LocalDateTime inicio = LocalDateTime.of(2026, 11, 15, 10, 0);
        assertThrows(ServicioExternoException.class, () -> openMeteoClient.obtenerPronosticoVentana(
                new BigDecimal("-31.98"), new BigDecimal("-64.93"), inicio, 120));
    }

    @Test
    @DisplayName("RN-08: Hora mal formada en el JSON de Open-Meteo lanza ServicioExternoException en lugar de 500")
    void obtenerPronosticoVentana_FechaMalFormadaLanzaServicioExternoException() {
        String jsonInvalido = """
                {
                  "hourly": {
                    "time": ["FECHA-ROTA"],
                    "temperature_2m": [16.5],
                    "precipitation_probability": [10],
                    "wind_speed_10m": [12.0]
                  }
                }
                """;

        mockServer.expect(requestTo(Matchers.startsWith("https://api.open-meteo.com/v1/forecast")))
                .andRespond(withSuccess(jsonInvalido, MediaType.APPLICATION_JSON));

        LocalDateTime inicio = LocalDateTime.of(2026, 11, 15, 10, 0);
        assertThrows(ServicioExternoException.class, () -> openMeteoClient.obtenerPronosticoVentana(
                new BigDecimal("-31.98"), new BigDecimal("-64.93"), inicio, 120));
    }
}