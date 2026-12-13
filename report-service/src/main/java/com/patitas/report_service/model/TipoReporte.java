package com.patitas.report_service.model;

public enum TipoReporte {
    COMPLETO,    // Página Reportes (indicadores + gráficos)
    EXPORTACION, // Botón "Exportar reporte completo" (Excel con Usuarios, Mascotas y Citas)
    PDF          // Botón "Exportar PDF" (reporte con indicadores en PDF)
}
