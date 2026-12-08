package com.turismo.oferta.controller;

import java.time.LocalDate;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;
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
import com.turismo.oferta.dto.SalidaRequestDTO;
import com.turismo.oferta.dto.SalidaResponseDTO;
import com.turismo.oferta.service.SalidaService;

import jakarta.validation.Valid;

/**
 * Controlador REST para la programación, modificación y consulta pública de Salidas (F-03 y F-04).
 * Rutas base: /salidas
 */
@RestController
@RequestMapping("/salidas")
public class SalidaController {

    private final SalidaService salidaService;

    public SalidaController(SalidaService salidaService) {
        this.salidaService = salidaService;
    }

    /**
     * F-03, RN-12 y RN-05: Programa una nueva salida indicando actividad, fecha/hora,
     * duración, coordenadas (lat/lon) y cupo total.
     */
    @PostMapping
    public ResponseEntity<SalidaResponseDTO> programar(
            @Valid @RequestBody SalidaRequestDTO dto,
            Authentication authentication) {

        String sub = SeguridadUtils.extraerSub(authentication);
        boolean esAdmin = SeguridadUtils.tieneRolAdmin(authentication);
        SalidaResponseDTO creada = salidaService.programar(dto, sub, esAdmin);
        return ResponseEntity.status(HttpStatus.CREATED).body(creada);
    }

    /**
     * F-04: Consulta pública de salidas disponibles filtrando opcionalmente por actividadId,
     * tipo de actividad, fecha (YYYY-MM-DD) y disponibilidad (true = con cupo y PROGRAMADA).
     */
    @GetMapping
    public ResponseEntity<List<SalidaResponseDTO>> listar(
            @RequestParam(name = "actividadId", required = false) Long actividadId,
            @RequestParam(name = "tipo", required = false) String tipo,
            @RequestParam(name = "fecha", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fecha,
            @RequestParam(name = "disponibilidad", required = false) Boolean disponibilidad) {

        return ResponseEntity.ok(salidaService.listarPublico(actividadId, tipo, fecha, disponibilidad));
    }

    /**
     * F-04: Consulta pública del estado, condiciones y cupo disponible de una salida por su ID.
     */
    @GetMapping("/{id}")
    public ResponseEntity<SalidaResponseDTO> obtenerPorId(@PathVariable("id") Long id) {
        return ResponseEntity.ok(salidaService.obtenerPorId(id));
    }

    /**
     * F-03, RN-12 y RN-05: Modifica los datos de una salida programada (solo PRESTADOR dueño o ADMIN).
     */
    @PutMapping("/{id}")
    public ResponseEntity<SalidaResponseDTO> actualizar(
            @PathVariable("id") Long id,
            @Valid @RequestBody SalidaRequestDTO dto,
            Authentication authentication) {

        String sub = SeguridadUtils.extraerSub(authentication);
        boolean esAdmin = SeguridadUtils.tieneRolAdmin(authentication);
        return ResponseEntity.ok(salidaService.actualizar(id, dto, sub, esAdmin));
    }
}