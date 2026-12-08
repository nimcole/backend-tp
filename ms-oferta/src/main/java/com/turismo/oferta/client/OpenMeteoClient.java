package com.turismo.oferta.client;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.turismo.common.excepciones.ServicioExternoException;
import com.turismo.oferta.client.dto.OpenMeteoResponseDTO;
import com.turismo.oferta.client.dto.PronosticoHoraDTO;

/**
 * Cliente REST hacia la API pública Open-Meteo.
 * Envía latitude, longitude, hourly=temperature_2m,precipitation_probability,wind_speed_10m y rango de fechas,
 * y filtra las horas que caen dentro de la ventana de la salida (fechaHoraInicio + duracionMinutos).
 */
@Component
public class OpenMeteoClient {

    private static final Logger log = LoggerFactory.getLogger(OpenMeteoClient.class);
    private static final String HOURLY_PARAMS = "temperature_2m,precipitation_probability,wind_speed_10m";

    private final RestClient openMeteoRestClient;

    public OpenMeteoClient(RestClient openMeteoRestClient) {
        this.openMeteoRestClient = openMeteoRestClient;
    }

    /**
     * Consulta el pronóstico en Open-Meteo y devuelve únicamente las horas comprendidas
     * dentro de la ventana horaria de la salida [inicio, fin).
     */
    public List<PronosticoHoraDTO> obtenerPronosticoVentana(
            BigDecimal latitud,
            BigDecimal longitud,
            LocalDateTime inicio,
            int duracionMinutos) {

        LocalDateTime fin = inicio.plusMinutes(duracionMinutos);
        LocalDate startDate = inicio.toLocalDate();
        LocalDate endDate = fin.toLocalDate();

        OpenMeteoResponseDTO respuesta;
        try {
            log.info("Consultando Open-Meteo para lat={}, lon={}, desde={} hasta={}",
                    latitud, longitud, startDate, endDate);

            respuesta = openMeteoRestClient.get()
                    .uri(uriBuilder -> uriBuilder
                            .queryParam("latitude", latitud)
                            .queryParam("longitude", longitud)
                            .queryParam("hourly", HOURLY_PARAMS)
                            .queryParam("start_date", startDate.toString())
                            .queryParam("end_date", endDate.toString())
                            .queryParam("timezone", "auto")
                            .build())
                    .retrieve()
                    .body(OpenMeteoResponseDTO.class);

        } catch (RestClientException ex) {
            log.error("Falla al invocar Open-Meteo (timeout / error 5xx / conexión): {}", ex.getMessage());
            throw new ServicioExternoException(
                    "El servicio meteorológico Open-Meteo no se encuentra disponible: " + ex.getMessage(), ex);
        }

        return filtrarHorasEnVentana(respuesta, inicio, fin);
    }

    /**
     * Filtra los arreglos paralelos de Open-Meteo para quedarse con las horas que se solapan
     * con la ventana [inicio, fin) de la salida programada.
     */
    private List<PronosticoHoraDTO> filtrarHorasEnVentana(
            OpenMeteoResponseDTO respuesta,
            LocalDateTime inicio,
            LocalDateTime fin) {

        if (respuesta == null || respuesta.hourly() == null || respuesta.hourly().time() == null) {
            throw new ServicioExternoException("Open-Meteo devolvió una respuesta vacía o con estructura inválida.");
        }

        OpenMeteoResponseDTO.HourlyData hourly = respuesta.hourly();
        List<String> times = hourly.time();
        List<BigDecimal> temps = hourly.temperature2m();
        List<Integer> probs = hourly.precipitationProbability();
        List<BigDecimal> winds = hourly.windSpeed10m();

        if (temps == null || probs == null || winds == null
                || times.size() != temps.size()
                || times.size() != probs.size()
                || times.size() != winds.size()) {
            throw new ServicioExternoException("Open-Meteo devolvió series horarias incompletas o desfasadas.");
        }

        // Truncamos el inicio al comienzo de su hora (ej. 10:30 -> 10:00) para incluir la hora en curso
        LocalDateTime horaDesde = inicio.withMinute(0).withSecond(0).withNano(0);

        List<PronosticoHoraDTO> resultado = new ArrayList<>();
        for (int i = 0; i < times.size(); i++) {
            LocalDateTime horaPronostico;
            try {
                horaPronostico = LocalDateTime.parse(times.get(i), DateTimeFormatter.ISO_LOCAL_DATE_TIME);
            } catch (DateTimeParseException ex) {
                throw new ServicioExternoException(
                        "Open-Meteo devolvió un formato de fecha/hora inválido: " + times.get(i), ex);
            }

            // Incluimos toda hora h tal que: horaDesde <= h < fin (o h == horaDesde si duración < 1h)
            boolean dentroDeVentana = !horaPronostico.isBefore(horaDesde)
                    && (horaPronostico.isBefore(fin) || horaPronostico.isEqual(horaDesde));

            if (dentroDeVentana) {
                BigDecimal temp = temps.get(i);
                Integer prob = probs.get(i);
                BigDecimal wind = winds.get(i);

                if (temp == null || prob == null || wind == null) {
                    throw new ServicioExternoException("Open-Meteo devolvió valores nulos dentro de la ventana horaria.");
                }
                resultado.add(new PronosticoHoraDTO(horaPronostico, temp, prob, wind));
            }
        }

        if (resultado.isEmpty()) {
            throw new ServicioExternoException("No se encontraron datos horarios en Open-Meteo para la ventana de la salida.");
        }

        return resultado;
    }
}