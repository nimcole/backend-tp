package com.turismo.oferta.config;

import java.io.IOException;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.turismo.common.excepciones.ErrorRespuesta;
import com.turismo.common.seguridad.Claims;
import com.turismo.common.seguridad.Roles;

import jakarta.servlet.http.HttpServletResponse;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private final ObjectMapper objectMapper;

    public SecurityConfig(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    /**
     * Configura la cadena de filtros de seguridad OAuth2 Resource Server (Keycloak JWT),
     * definiendo permisos públicos y por rol según la matriz de seguridad del TPI.
     */
    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        // Documentación OpenAPI / Swagger y ruta interna de error
                        .requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html", "/error").permitAll()
                        // Catálogo público (F-04)
                        .requestMatchers(HttpMethod.GET, "/actividades", "/actividades/*", "/salidas", "/salidas/*").permitAll()
                        // Gestión de Prestadores (F-01): ADMIN para alta, listado y edición; PRESTADOR puede consultar el suyo (RN-12)
                        .requestMatchers(HttpMethod.POST, "/prestadores").hasRole(Roles.ADMIN)
                        .requestMatchers(HttpMethod.GET, "/prestadores").hasRole(Roles.ADMIN)
                        .requestMatchers(HttpMethod.GET, "/prestadores/*").hasAnyRole(Roles.ADMIN, Roles.PRESTADOR)
                        .requestMatchers(HttpMethod.PUT, "/prestadores/*").hasRole(Roles.ADMIN)
                        // Gestión de Actividades (F-02): PRESTADOR o ADMIN
                        .requestMatchers(HttpMethod.POST, "/actividades").hasAnyRole(Roles.PRESTADOR, Roles.ADMIN)
                        .requestMatchers(HttpMethod.PUT, "/actividades/*").hasAnyRole(Roles.PRESTADOR, Roles.ADMIN)
                        // Gestión de Salidas Programadas (F-03): PRESTADOR o ADMIN
                        .requestMatchers(HttpMethod.POST, "/salidas").hasAnyRole(Roles.PRESTADOR, Roles.ADMIN)
                        .requestMatchers(HttpMethod.PUT, "/salidas/*").hasAnyRole(Roles.PRESTADOR, Roles.ADMIN)
                        // Endpoints internos invocados desde ms-reservas con el JWT reenviado
                        .requestMatchers(HttpMethod.POST, "/salidas/*/verificaciones")
                            .hasAnyRole(Roles.TURISTA, Roles.PRESTADOR, Roles.ADMIN)
                        .requestMatchers(HttpMethod.POST, "/salidas/*/liberaciones")
                            .hasAnyRole(Roles.TURISTA, Roles.PRESTADOR, Roles.ADMIN)
                        .requestMatchers(HttpMethod.POST, "/salidas/*/reevaluaciones")
                            .hasAnyRole(Roles.PRESTADOR, Roles.ADMIN)
                        // Resto de endpoints autenticados
                        .anyRequest().authenticated()
                )
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(problemDetailEntryPoint())
                        .accessDeniedHandler(problemDetailAccessDeniedHandler())
                )
                .oauth2ResourceServer(oauth2 -> oauth2
                        .authenticationEntryPoint(problemDetailEntryPoint())
                        .accessDeniedHandler(problemDetailAccessDeniedHandler())
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter()))
                );

        return http.build();
    }

    /**
     * Respuesta 401 Unauthorized con formato estándar ProblemDetail (common-lib).
     */
    @Bean
    public AuthenticationEntryPoint problemDetailEntryPoint() {
        return (request, response, authException) -> escribirProblemDetail(
                response,
                HttpStatus.UNAUTHORIZED,
                "Token JWT ausente, vencido o inválido.");
    }

    /**
     * Respuesta 403 Forbidden con formato estándar ProblemDetail (common-lib).
     */
    @Bean
    public AccessDeniedHandler problemDetailAccessDeniedHandler() {
        return (request, response, accessDeniedException) -> escribirProblemDetail(
                response,
                HttpStatus.FORBIDDEN,
                "No posee los permisos o el rol requerido para realizar esta operación.");
    }

    private void escribirProblemDetail(HttpServletResponse response, HttpStatus status, String detalle) throws IOException {
        ProblemDetail problem = ErrorRespuesta.de(status, detalle);
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        objectMapper.writeValue(response.getWriter(), problem);
    }

    /**
     * Extrae los roles de Keycloak ubicados en el claim "realm_access.roles"
     * y los convierte a autoridades con prefijo "ROLE_" (ej. ROLE_TURISTA, ROLE_PRESTADOR, ROLE_ADMIN).
     */
    @Bean
    public Converter<Jwt, AbstractAuthenticationToken> jwtAuthenticationConverter() {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(new KeycloakRealmRoleConverter());
        return converter;
    }

    static class KeycloakRealmRoleConverter implements Converter<Jwt, Collection<GrantedAuthority>> {
        @Override
        @SuppressWarnings("unchecked")
        public Collection<GrantedAuthority> convert(Jwt jwt) {
            Map<String, Object> realmAccess = jwt.getClaim(Claims.REALM_ACCESS);
            if (realmAccess == null || !realmAccess.containsKey(Claims.ROLES)) {
                return Collections.emptyList();
            }
            List<String> roles = (List<String>) realmAccess.get(Claims.ROLES);
            return roles.stream()
                    .map(role -> new SimpleGrantedAuthority("ROLE_" + role))
                    .collect(Collectors.toList());
        }
    }
}