package com.turismo.oferta.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import com.turismo.oferta.entity.Actividad;

@Repository
public interface ActividadRepository extends JpaRepository<Actividad, Long>, JpaSpecificationExecutor<Actividad> {

    @EntityGraph(attributePaths = {"prestador"})
    Optional<Actividad> findConPrestadorById(Long id);

    /**
     * F-04: Ejecuta la búsqueda dinámica con Specification trayendo el Prestador en el mismo JOIN.
     */
    @Override
    @EntityGraph(attributePaths = {"prestador"})
    List<Actividad> findAll(Specification<Actividad> spec, Sort sort);
}