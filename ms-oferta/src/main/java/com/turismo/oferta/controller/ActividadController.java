package com.turismo.oferta.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.turismo.oferta.config.SeguridadUtils;
import com.turismo.oferta.dto.ActividadRequestDTO;
import com.turismo.oferta.dto.ActividadResponseDTO;
import com.turismo.oferta.service.ActividadService;

import jakarta.validation.Valid;

/**
 * Controlador REST para la gestión del catálogo de Actividades Turísticas (F-02 y F-04).
 * Rutas base: /actividades
 */
@RestController
@RequestMapping("/actividades")
public class ActividadController {

    private final ActividadService actividadService;

    public ActividadController(ActividadService actividadService) {
        this.actividadService = actividadService;
    }

    /**
     * F-02 y RN-12: Publica una nueva actividad con sus requisitos, temporada y umbrales climáticos.
     */
    @PostMapping
    public ResponseEntity<ActividadResponseDTO> crear(
            @Valid @RequestBody ActividadRequestDTO dto,
            Authentication authentication) {

        String sub = SeguridadUtils.extraerSub(authentication);
        boolean esAdmin = SeguridadUtils.tieneRolAdmin(authentication);
        ActividadResponseDTO creada = actividadService.crear(dto, sub, esAdmin);
        return ResponseEntity.status(HttpStatus.CREATED).body(creada);
    }

    /**
     * F-04: Consulta pública para explorar el catálogo de actividades con filtro opcional por tipo.
     */
    @GetMapping
    public ResponseEntity<List<ActividadResponseDTO>> listar(
            @RequestParam(name = "tipo", required = false) String tipo,
            @RequestParam(name = "soloActivas", defaultValue = "true") boolean soloActivas) {

        return ResponseEntity.ok(actividadService.listarPublico(tipo, soloActivas));
    }

    /**
     * F-04: Consulta pública del detalle y condiciones de una actividad por su ID.
     */
    @GetMapping("/{id}")
    public ResponseEntity<ActividadResponseDTO> obtenerPorId(@PathVariable("id") Long id) {
        return ResponseEntity.ok(actividadService.obtenerPorId(id));
    }

    /**
     * F-02 y RN-12: Modifica las condiciones de una actividad existente (solo PRESTADOR dueño o ADMIN).
     */
    @PutMapping("/{id}")
    public ResponseEntity<ActividadResponseDTO> actualizar(
            @PathVariable("id") Long id,
            @Valid @RequestBody ActividadRequestDTO dto,
            Authentication authentication) {

        String sub = SeguridadUtils.extraerSub(authentication);
        boolean esAdmin = SeguridadUtils.tieneRolAdmin(authentication);
        return ResponseEntity.ok(actividadService.actualizar(id, dto, sub, esAdmin));
    }
}