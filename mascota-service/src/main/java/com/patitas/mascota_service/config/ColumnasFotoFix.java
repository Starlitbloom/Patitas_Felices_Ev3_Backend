package com.patitas.mascota_service.config;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Arregla la columna de la foto al iniciar.
 *
 * Si la tabla se creó cuando "imagen" era un texto corto (VARCHAR 255), una foto subida desde el sitio
 * no cabe y no se pueden guardar los cambios de la mascota. Hibernate (ddl-auto=update) no cambia el tipo
 * de una columna que ya existe, así que aquí se revisa y, si hace falta, se cambia a LONGTEXT.
 * No borra datos. Si algo falla solo se avisa en la consola.
 */
@Component
@Order(0)
public class ColumnasFotoFix implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(ColumnasFotoFix.class);

    private final JdbcTemplate jdbc;

    public ColumnasFotoFix(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void run(String... args) {
        for (String tabla : List.of("mascotas", "solicitud_cambio")) {
            try {
                List<String> tipo = jdbc.queryForList(
                    "SELECT DATA_TYPE FROM information_schema.COLUMNS "
                        + "WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = ? AND COLUMN_NAME = 'imagen'",
                    String.class, tabla);
                if (!tipo.isEmpty() && !"longtext".equalsIgnoreCase(tipo.get(0))) {
                    jdbc.execute("ALTER TABLE " + tabla + " MODIFY imagen LONGTEXT");
                    log.info("Columna {}.imagen cambiada de {} a LONGTEXT para guardar fotos", tabla, tipo.get(0));
                }
            } catch (Exception e) {
                log.warn("No se pudo revisar la columna {}.imagen: {}", tabla, e.getMessage());
            }
        }
    }
}
