package com.patitas.notificacion_service.repository;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.patitas.notificacion_service.model.RecordatorioProgramado;

@Repository
public interface RecordatorioProgramadoRepository extends JpaRepository<RecordatorioProgramado, Long> {

    List<RecordatorioProgramado> findAllByOrderByFechaHoraDesc(); // Lista del panel

    // Los que ya llegaron a su hora y todavía no se publican
    List<RecordatorioProgramado> findByEnviadoFalseAndFechaHoraLessThanEqualOrderByFechaHoraAsc(LocalDateTime ahora);
}
