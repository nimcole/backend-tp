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
import org.springframework.web.bind.annotation.RestController;

import com.turismo.oferta.config.SeguridadUtils;
import com.turismo.oferta.dto.PrestadorRequestDTO;
import com.turismo.oferta.dto.PrestadorResponseDTO;
import com.turismo.oferta.service.PrestadorService;

import jakarta.validation.Valid;

/**
 * Controlador REST para la gestión de Prestadores Turísticos (F-01).
 * Rutas base: /prestadores
 */
@RestController
@RequestMapping("/prestadores")
public class PrestadorController {

    private final PrestadorService prestadorService;

    public PrestadorController(PrestadorService prestadorService) {
        this.prestadorService = prestadorService;
    }

    /**
     * F-01: Da de alta un nuevo prestador vinculado a su usuario de Keycloak (Rol ADMIN).
     */
    @PostMapping
    public ResponseEntity<PrestadorResponseDTO> crear(@Valid @RequestBody PrestadorRequestDTO dto) {
        PrestadorResponseDTO creado = prestadorService.crear(dto);
        return ResponseEntity.status(HttpStatus.CREATED).body(creado);
    }

    /**
     * F-01: Lista todos los prestadores registrados en la plataforma (Rol ADMIN).
     */
    @GetMapping
    public ResponseEntity<List<PrestadorResponseDTO>> listar() {
        return ResponseEntity.ok(prestadorService.listarTodos());
    }

    /**
     * F-01 y RN-12: Consulta los datos de un prestador por su ID (ADMIN o PRESTADOR dueño).
     */
    @GetMapping("/{id}")
    public ResponseEntity<PrestadorResponseDTO> obtenerPorId(
            @PathVariable("id") Long id,
            Authentication authentication) {

        String sub = SeguridadUtils.extraerSub(authentication);
        boolean esAdmin = SeguridadUtils.tieneRolAdmin(authentication);
        return ResponseEntity.ok(prestadorService.obtenerPorId(id, sub, esAdmin));
    }

    /**
     * F-01: Actualiza los datos de un prestador existente (Rol ADMIN).
     */
    @PutMapping("/{id}")
    public ResponseEntity<PrestadorResponseDTO> actualizar(
            @PathVariable("id") Long id,
            @Valid @RequestBody PrestadorRequestDTO dto) {

        return ResponseEntity.ok(prestadorService.actualizar(id, dto));
    }
}