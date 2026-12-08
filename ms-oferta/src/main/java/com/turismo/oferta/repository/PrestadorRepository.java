package com.turismo.oferta.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.turismo.oferta.entity.Prestador;

@Repository
public interface PrestadorRepository extends JpaRepository<Prestador, Long> {

    Optional<Prestador> findByKeycloakUserId(String keycloakUserId);

    boolean existsByKeycloakUserId(String keycloakUserId);

    boolean existsByCuit(String cuit);

    boolean existsByKeycloakUserIdAndIdNot(String keycloakUserId, Long id);

    boolean existsByCuitAndIdNot(String cuit, Long id);
}