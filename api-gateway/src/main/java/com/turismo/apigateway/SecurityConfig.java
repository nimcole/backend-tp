package com.turismo.apigateway;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.web.server.SecurityWebFilterChain;

@Configuration
@EnableWebFluxSecurity
public class SecurityConfig {

    @Bean
    public SecurityWebFilterChain securityWebFilterChain(ServerHttpSecurity http) {
        http
                .csrf(ServerHttpSecurity.CsrfSpec::disable)
                .authorizeExchange(auth -> auth
                        // Endpoints internos: nunca accesibles desde afuera
                        .pathMatchers("/salidas/*/verificaciones",
                                "/salidas/*/liberaciones",
                                "/salidas/*/reevaluaciones").denyAll()
                        // Catálogo público
                        .pathMatchers(HttpMethod.GET,
                                "/actividades", "/actividades/*",
                                "/salidas", "/salidas/*").permitAll()
                        // Todo lo demás exige token válido
                        .anyExchange().authenticated()
                )
                .oauth2ResourceServer(oauth2 -> oauth2.jwt(Customizer.withDefaults()));
        return http.build();
    }
}