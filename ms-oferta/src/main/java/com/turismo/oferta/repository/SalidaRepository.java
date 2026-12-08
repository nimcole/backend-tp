
package com.turismo.oferta.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import com.turismo.common.enums.EstadoSalida;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import com.turismo.oferta.entity.SalidaProgramada;

@Repository
public interface SalidaRepository extends JpaRepository<SalidaProgramada, Long>, JpaSpecificationExecutor<SalidaProgramada> {

    /**
     * Trae la salida junto con su Actividad y su Prestador en una sola consulta
     * para evitar LazyInitializationException al evaluar umbrales y propiedad (RN-12).
     */
    @EntityGraph(attributePaths = {"actividad", "actividad.prestador"})
    Optional<SalidaProgramada> findConActividadYPrestadorById(Long id);

    /**
     * F-04: Consulta dinámica con Specification (evita errores de tipos NULL en PostgreSQL)
     * trayendo Actividad y Prestador en una única consulta.
     */
    @Override
    @EntityGraph(attributePaths = {"actividad", "actividad.prestador"})
    List<SalidaProgramada> findAll(Specification<SalidaProgramada> spec, Sort sort);

    /**
     * RN-13: Retención atómica de cupo condicionada en base de datos.
     * Descuenta cupo únicamente si el cupoDisponible alcanza para la cantidad solicitada.
     * Devuelve la cantidad de filas actualizadas (1 = éxito, 0 = sin cupo suficiente).
     */
    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE SalidaProgramada s SET s.cupoDisponible = s.cupoDisponible - :cant " +
           "WHERE s.id = :id AND s.cupoDisponible >= :cant")
    int retenerCupoAtomico(@Param("id") Long id, @Param("cant") int cantidad);

    /**
     * F-06: Liberación atómica de cupo (compensación o cancelación), sin superar el cupoTotal.
     */
    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE SalidaProgramada s SET s.cupoDisponible = " +
           "CASE WHEN (s.cupoDisponible + :cant) > s.cupoTotal THEN s.cupoTotal ELSE (s.cupoDisponible + :cant) END " +
           "WHERE s.id = :id")
    int liberarCupoAtomico(@Param("id") Long id, @Param("cant") int cantidad);

    /** Registra la fecha de la última evaluación climática sin tocar ningún otro campo. */
    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE SalidaProgramada s SET s.fechaUltimaEvaluacion = :fecha WHERE s.id = :id")
    int registrarEvaluacion(@Param("id") Long id, @Param("fecha") LocalDateTime fecha);

    /** RN-11: cambia el estado solo si la salida sigue en el estado esperado (evita pisar cambios concurrentes). */
    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE SalidaProgramada s SET s.estado = :nuevo, s.motivoSuspension = :motivo, "
         + "s.fechaUltimaEvaluacion = :fecha WHERE s.id = :id AND s.estado = :actual")
    int cambiarEstado(@Param("id") Long id,
                      @Param("actual") EstadoSalida actual,
                      @Param("nuevo") EstadoSalida nuevo,
                      @Param("motivo") String motivo,
                      @Param("fecha") LocalDateTime fecha);
}