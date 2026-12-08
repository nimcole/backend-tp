package com.turismo.oferta.service;

import java.util.ArrayList;
import java.util.List;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.turismo.common.excepciones.AccesoDenegadoPropiedadException;
import com.turismo.common.excepciones.ReglaNegocioException;
import com.turismo.oferta.config.SeguridadUtils;
import com.turismo.oferta.dto.ActividadRequestDTO;
import com.turismo.oferta.dto.ActividadResponseDTO;
import com.turismo.oferta.entity.Actividad;
import com.turismo.oferta.entity.Prestador;
import com.turismo.oferta.repository.ActividadRepository;
import com.turismo.oferta.repository.PrestadorRepository;

import jakarta.persistence.criteria.Predicate;

/**
 * Servicio de negocio para la gestión del catálogo de Actividades Turísticas (F-02 y F-04).
 * Controla la propiedad de los recursos por parte del Prestador (RN-12) y la consistencia
 * de los requisitos de edad, temporada y umbrales climáticos.
 */
@Service
public class ActividadService {

    private final ActividadRepository actividadRepository;
    private final PrestadorRepository prestadorRepository;

    public ActividadService(ActividadRepository actividadRepository, PrestadorRepository prestadorRepository) {
        this.actividadRepository = actividadRepository;
        this.prestadorRepository = prestadorRepository;
    }

    /**
     * F-02 y RN-12: Publica una nueva actividad en el catálogo.
     * - Si el usuario es PRESTADOR, se asocia a su propio perfil (según el sub del JWT) y
     *   rechaza con 403 si intenta crear una actividad a nombre de otro prestadorId.
     * - Si el usuario es ADMIN, puede indicar explícitamente el prestadorId dueño.
     */
    @Transactional
    public ActividadResponseDTO crear(ActividadRequestDTO dto, String usuarioSub, boolean esAdmin) {
        validarRangosActividad(dto);
        Prestador prestador = resolverPrestadorParaAlta(dto.prestadorId(), usuarioSub, esAdmin);

        if (!prestador.isHabilitado()) {
            throw new ReglaNegocioException(
                    "El prestador '" + prestador.getRazonSocial() + "' no se encuentra habilitado para publicar actividades.",
                    HttpStatus.CONFLICT);
        }

        Actividad a = new Actividad();
        a.setPrestador(prestador);
        mapearDatosEnEntidad(dto, a);

        Actividad guardada = actividadRepository.save(a);
        return ActividadResponseDTO.fromEntity(guardada);
    }

    /**
     * F-04: Consulta pública de actividades del catálogo usando JPA Specification
     * (evita problemas de parámetros NULL en PostgreSQL).
     */
    @Transactional(readOnly = true)
    public List<ActividadResponseDTO> listarPublico(String tipo, boolean soloActivas) {
        Specification<Actividad> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (soloActivas) {
                predicates.add(cb.isTrue(root.get("activa")));
            }
            if (tipo != null && !tipo.isBlank()) {
                predicates.add(cb.equal(cb.lower(root.get("tipo")), tipo.trim().toLowerCase()));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        return actividadRepository.findAll(spec, Sort.by(Sort.Direction.ASC, "id")).stream()
                .map(ActividadResponseDTO::fromEntity)
                .toList();
    }

    /**
     * F-04: Consulta pública del detalle y condiciones de una actividad por su ID.
     */
    @Transactional(readOnly = true)
    public ActividadResponseDTO obtenerPorId(Long id) {
        Actividad a = obtenerEntidadConPrestador(id);
        return ActividadResponseDTO.fromEntity(a);
    }

    /**
     * F-02 y RN-12: Modifica las condiciones de una actividad existente.
     * Verifica que el PRESTADOR autenticado sea el dueño de la actividad (o sea ADMIN);
     * si pertenece a otro prestador, lanza 403 Forbidden.
     */
    @Transactional
    public ActividadResponseDTO actualizar(Long id, ActividadRequestDTO dto, String usuarioSub, boolean esAdmin) {
        validarRangosActividad(dto);
        Actividad a = obtenerEntidadConPrestador(id);

        SeguridadUtils.validarPropiedadRN12(a.getPrestador(), usuarioSub, esAdmin,
                "RN-12: Acceso denegado. No puede modificar una actividad que pertenece a otro prestador.");

        mapearDatosEnEntidad(dto, a);
        return ActividadResponseDTO.fromEntity(actividadRepository.save(a));
    }

    /**
     * Valida que los rangos de edad, fechas de temporada y umbrales de temperatura sean coherentes.
     */
    private void validarRangosActividad(ActividadRequestDTO dto) {
        if (dto.edadMaxima() != null && dto.edadMaxima() < dto.edadMinima()) {
            throw new ReglaNegocioException(
                    "La edad máxima (" + dto.edadMaxima() + ") no puede ser menor que la edad mínima (" + dto.edadMinima() + ").",
                    HttpStatus.UNPROCESSABLE_ENTITY);
        }
        if (dto.temporadaFin().isBefore(dto.temporadaInicio())) {
            throw new ReglaNegocioException(
                    "La fecha de fin de temporada (" + dto.temporadaFin() + ") no puede ser anterior al inicio (" + dto.temporadaInicio() + ").",
                    HttpStatus.UNPROCESSABLE_ENTITY);
        }
        if (dto.maxTemperaturaC().compareTo(dto.minTemperaturaC()) < 0) {
            throw new ReglaNegocioException(
                    "La temperatura máxima permitida (" + dto.maxTemperaturaC() + " °C) no puede ser menor que la mínima (" + dto.minTemperaturaC() + " °C).",
                    HttpStatus.UNPROCESSABLE_ENTITY);
        }
    }

    /**
     * Determina a qué Prestador asociar una nueva actividad según el rol del usuario autenticado (RN-12).
     */
    private Prestador resolverPrestadorParaAlta(Long prestadorIdSolicitado, String usuarioSub, boolean esAdmin) {
        if (esAdmin) {
            if (prestadorIdSolicitado != null) {
                return prestadorRepository.findById(prestadorIdSolicitado)
                        .orElseThrow(() -> new ReglaNegocioException(
                                "No existe el prestador con id=" + prestadorIdSolicitado, HttpStatus.NOT_FOUND));
            }
            return prestadorRepository.findByKeycloakUserId(usuarioSub)
                    .orElseThrow(() -> new ReglaNegocioException(
                            "Cuando un ADMIN crea una actividad debe especificar un prestadorId válido.",
                            HttpStatus.BAD_REQUEST));
        }

        // Usuario con rol PRESTADOR: se busca su registro por el claim sub del JWT
        Prestador propio = prestadorRepository.findByKeycloakUserId(usuarioSub)
                .orElseThrow(() -> new AccesoDenegadoPropiedadException(
                        "RN-12: El usuario autenticado (sub=" + usuarioSub + ") no está dado de alta como Prestador en el sistema."));

        if (prestadorIdSolicitado != null && !prestadorIdSolicitado.equals(propio.getId())) {
            throw new AccesoDenegadoPropiedadException(
                    "RN-12: Acceso denegado. Un prestador no puede crear actividades a nombre de otro prestador.");
        }
        return propio;
    }

    /**
     * Copia los atributos del DTO hacia la entidad JPA Actividad.
     */
    private void mapearDatosEnEntidad(ActividadRequestDTO dto, Actividad a) {
        a.setNombre(dto.nombre().trim());
        a.setTipo(dto.tipo().trim().toUpperCase());
        a.setDescripcion(dto.descripcion());
        a.setDificultad(dto.dificultad());
        a.setEdadMinima(dto.edadMinima());
        a.setEdadMaxima(dto.edadMaxima());
        a.setTopeParticipantes(dto.topeParticipantesOrDefault());
        a.setTemporadaInicio(dto.temporadaInicio());
        a.setTemporadaFin(dto.temporadaFin());
        a.setMaxVientoKmh(dto.maxVientoKmh());
        a.setMaxProbPrecipitacion(dto.maxProbPrecipitacion());
        a.setMinTemperaturaC(dto.minTemperaturaC());
        a.setMaxTemperaturaC(dto.maxTemperaturaC());
        a.setActiva(dto.activaOrDefault());
    }

    /**
     * Busca la actividad junto con su prestador o lanza 404 Not Found.
     */
    private Actividad obtenerEntidadConPrestador(Long id) {
        return actividadRepository.findConPrestadorById(id)
                .orElseThrow(() -> new ReglaNegocioException(
                        "No existe la actividad con id=" + id, HttpStatus.NOT_FOUND));
    }
}