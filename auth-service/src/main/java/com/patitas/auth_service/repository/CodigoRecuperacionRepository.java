package com.patitas.auth_service.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.patitas.auth_service.model.CodigoRecuperacion;

@Repository
public interface CodigoRecuperacionRepository extends JpaRepository<CodigoRecuperacion, Long> {
    Optional<CodigoRecuperacion> findTopByCorreoIgnoreCaseOrderByCreadoEnDesc(String correo); // Último pedido (para limitar reenvíos)
    Optional<CodigoRecuperacion> findTopByCorreoIgnoreCaseAndUsadoFalseOrderByCreadoEnDesc(String correo); // Código vigente
    List<CodigoRecuperacion> findByCorreoIgnoreCaseAndUsadoFalse(String correo); // Para anular los anteriores
}
