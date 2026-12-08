package com.turismo.oferta.config;

import java.time.Clock;
import java.time.ZoneId;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ClockConfig {

    /** Las fechas de las salidas son hora local del lugar; Docker corre en UTC, por eso se fija la zona. */
    @Bean
    public Clock clock(@Value("${app.zona-horaria:America/Argentina/Cordoba}") String zona) {
        return Clock.system(ZoneId.of(zona));
    }
}