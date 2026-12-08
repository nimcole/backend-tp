package com.turismo.oferta.config;

import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
public class OpenMeteoClientConfig {

    @Bean
    public RestClient openMeteoRestClient(
            RestClient.Builder builder,
            @Value("${openmeteo.base-url:https://api.open-meteo.com/v1/forecast}") String baseUrl,
            @Value("${openmeteo.connect-timeout-ms:3000}") int connectTimeoutMs,
            @Value("${openmeteo.read-timeout-ms:5000}") int readTimeoutMs) {

        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofMillis(connectTimeoutMs));
        requestFactory.setReadTimeout(Duration.ofMillis(readTimeoutMs));

        return builder
                .baseUrl(baseUrl)
                .requestFactory(requestFactory)
                .build();
    }
}