package com.turismo.oferta.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;


import com.turismo.common.dto.LiberacionCupoDTO;
import com.turismo.common.dto.ReevaluacionRespuestaDTO;
import com.turismo.common.dto.VerificacionRespuestaDTO;
import com.turismo.common.dto.VerificacionSolicitudDTO;
import com.turismo.common.seguridad.Claims;
import com.turismo.common.seguridad.Roles;
import com.turismo.oferta.service.viabilidad.ViabilidadService;

import jakarta.validation.Valid;

/**
 * Endpoints internos de verificación, reevaluación y liberación de cupo en ms-oferta.
 * Rutas:
 * - POST /salidas/{id}/verificaciones
 * - POST /salidas/{id}/reevaluaciones
 * - POST /salidas/{id}/liberaciones
 */

@RestController
@RequestMapping("/salidas")
public class SalidaViabilidadController {

    private final ViabilidadService viabilidadService;

    public SalidaViabilidadController(ViabilidadService viabilidadService) {
        this.viabilidadService = viabilidadService;
    }

    /**
     * F-06: Evalúa la viabilidad de la salida para una reserva (RN-01 a RN-08) y retiene el cupo atómicamente (RN-13).
     */

    @PostMapping("/{id}/verificaciones")
    public ResponseEntity<VerificacionRespuestaDTO> verificarYRetener(
            @PathVariable("id") Long id,
            @Valid @RequestBody VerificacionSolicitudDTO solicitud,
            @RequestParam(name = "retenerCupo", defaultValue = "true") boolean retenerCupo) {

        VerificacionRespuestaDTO respuesta = viabilidadService.verificarYRetener(id, solicitud, retenerCupo);
        return ResponseEntity.ok(respuesta);
    }

    /**
     * F-07: Reconsulta el pronóstico climático vigente (RN-06), valida propiedad del prestador (RN-12)
     * y suspende la salida de forma idempotente (RN-11, RN-15) si dejó de ser viable.
     */


    @PostMapping("/{id}/reevaluaciones")
    public ResponseEntity<ReevaluacionRespuestaDTO> reevaluarSalida(
            @PathVariable("id") Long id,
            Authentication authentication) {

        String sub = extraerSub(authentication);
        boolean esAdmin = tieneRolAdmin(authentication);

        ReevaluacionRespuestaDTO respuesta = viabilidadService.reevaluarSalida(id, sub, esAdmin);
        return ResponseEntity.ok(respuesta);
    }

    /**
     * F-06: Restituye el cupo a la salida ante compensación, cancelación o rechazo en revalidación.
     */

    
    @PostMapping("/{id}/liberaciones")
    public ResponseEntity<Void> liberarCupo(
            @PathVariable("id") Long id,
            @Valid @RequestBody LiberacionCupoDTO dto) {

        viabilidadService.liberarCupo(id, dto);
        return ResponseEntity.ok().build();
    }

    private String extraerSub(Authentication authentication) {
        if (authentication == null) {
            return null;
        }
        if (authentication.getPrincipal() instanceof Jwt jwt) {
            return jwt.getClaimAsString(Claims.SUB);
        }
        return authentication.getName();
    }

    private boolean tieneRolAdmin(Authentication authentication) {
        if (authentication == null || authentication.getAuthorities() == null) {
            return false;
        }
        String rolAdmin = "ROLE_" + Roles.ADMIN;
        return authentication.getAuthorities().stream()
                .anyMatch(a -> rolAdmin.equals(a.getAuthority()) || Roles.ADMIN.equals(a.getAuthority()));
    }
}
