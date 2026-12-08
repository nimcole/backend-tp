package com.turismo.oferta.service;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.turismo.common.excepciones.ReglaNegocioException;
import com.turismo.oferta.config.SeguridadUtils;
import com.turismo.oferta.dto.PrestadorRequestDTO;
import com.turismo.oferta.dto.PrestadorResponseDTO;
import com.turismo.oferta.entity.Prestador;
import com.turismo.oferta.repository.PrestadorRepository;

/**
 * Servicio de negocio para la gestión de Prestadores Turísticos (F-01).
 * Administra el alta, listado, consulta y modificación de prestadores vinculados
 * a usuarios de Keycloak (claim sub), garantizando unicidad de CUIT/Keycloak ID
 * y control de propiedad (RN-12).
 */
@Service
public class PrestadorService {

    private final PrestadorRepository prestadorRepository;

    public PrestadorService(PrestadorRepository prestadorRepository) {
        this.prestadorRepository = prestadorRepository;
    }

    /**
     * F-01: Da de alta un nuevo prestador turístico (exclusivo Rol ADMIN).
     * Valida que no exista otro prestador con el mismo keycloakUserId o CUIT (409 Conflict).
     */
    @Transactional
    public PrestadorResponseDTO crear(PrestadorRequestDTO dto) {
        if (prestadorRepository.existsByKeycloakUserId(dto.keycloakUserId())) {
            throw new ReglaNegocioException(
                    "Ya existe un prestador registrado con keycloakUserId=" + dto.keycloakUserId(),
                    HttpStatus.CONFLICT);
        }
        if (prestadorRepository.existsByCuit(dto.cuit())) {
            throw new ReglaNegocioException(
                    "Ya existe un prestador registrado con CUIT=" + dto.cuit(),
                    HttpStatus.CONFLICT);
        }

        Prestador p = new Prestador();
        p.setKeycloakUserId(dto.keycloakUserId().trim());
        p.setRazonSocial(dto.razonSocial().trim());
        p.setCuit(dto.cuit().trim());
        p.setEmail(dto.email().trim());
        p.setHabilitado(dto.habilitadoOrDefault());

        Prestador guardado = prestadorRepository.save(p);
        return PrestadorResponseDTO.fromEntity(guardado);
    }

    /**
     * F-01: Lista todos los prestadores registrados en la plataforma (exclusivo Rol ADMIN).
     */
    @Transactional(readOnly = true)
    public List<PrestadorResponseDTO> listarTodos() {
        return prestadorRepository.findAll().stream()
                .map(PrestadorResponseDTO::fromEntity)
                .toList();
    }

    /**
     * F-01 y RN-12: Consulta los datos de un prestador por su ID.
     * Si quien consulta es ADMIN puede ver cualquiera; si es PRESTADOR solo puede
     * consultar su propio registro (comparando el sub del JWT contra keycloakUserId).
     */
    @Transactional(readOnly = true)
    public PrestadorResponseDTO obtenerPorId(Long id, String usuarioSub, boolean esAdmin) {
        Prestador p = buscarEntidadPorId(id);

        SeguridadUtils.validarPropiedadRN12(p, usuarioSub, esAdmin,
                "RN-12: Acceso denegado. Un prestador solo puede consultar sus propios datos.");

        return PrestadorResponseDTO.fromEntity(p);
    }

    /**
     * F-01: Actualiza los datos de un prestador existente (exclusivo Rol ADMIN).
     * Verifica que el nuevo CUIT o keycloakUserId no colisionen con otro prestador distinto.
     */
    @Transactional
    public PrestadorResponseDTO actualizar(Long id, PrestadorRequestDTO dto) {
        Prestador p = buscarEntidadPorId(id);

        if (prestadorRepository.existsByKeycloakUserIdAndIdNot(dto.keycloakUserId(), id)) {
            throw new ReglaNegocioException(
                    "Otro prestador ya utiliza el keycloakUserId=" + dto.keycloakUserId(),
                    HttpStatus.CONFLICT);
        }
        if (prestadorRepository.existsByCuitAndIdNot(dto.cuit(), id)) {
            throw new ReglaNegocioException(
                    "Otro prestador ya utiliza el CUIT=" + dto.cuit(),
                    HttpStatus.CONFLICT);
        }

        p.setKeycloakUserId(dto.keycloakUserId().trim());
        p.setRazonSocial(dto.razonSocial().trim());
        p.setCuit(dto.cuit().trim());
        p.setEmail(dto.email().trim());
        if (dto.habilitado() != null) {
            p.setHabilitado(dto.habilitado());
        }

        return PrestadorResponseDTO.fromEntity(prestadorRepository.save(p));
    }

    /**
     * Método interno auxiliar que busca el Prestador en BD o lanza 404 Not Found.
     */
    private Prestador buscarEntidadPorId(Long id) {
        return prestadorRepository.findById(id)
                .orElseThrow(() -> new ReglaNegocioException(
                        "No existe el prestador con id=" + id, HttpStatus.NOT_FOUND));
    }
}