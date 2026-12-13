package com.patitas.contacto_service.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.patitas.contacto_service.model.EncuestaSatisfaccion;

@Repository
public interface EncuestaSatisfaccionRepository extends JpaRepository<EncuestaSatisfaccion, Long> {
    List<EncuestaSatisfaccion> findAllByOrderByFechaDesc(); // Más recientes primero
}
