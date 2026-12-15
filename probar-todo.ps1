# =========================================================
# probar-todo.ps1 — Corre las pruebas unitarias de los 10 microservicios
# y al final muestra un resumen: cuántas pruebas pasaron en cada uno.
# No necesita MySQL ni Eureka encendidos (las pruebas usan Mockito).
# Uso (en la carpeta del backend):
#   powershell -ExecutionPolicy Bypass -File .\probar-todo.ps1
# =========================================================

$raiz = $PSScriptRoot

# Java 21 (Temurin). Si no se encuentra, se usa el JAVA_HOME que ya exista.
$jdk = (Get-ChildItem "C:\Program Files\Eclipse Adoptium" -Directory -ErrorAction SilentlyContinue |
        Where-Object Name -like "jdk-21*" | Select-Object -First 1).FullName
if ($jdk) { $env:JAVA_HOME = $jdk }
$env:MAVEN_OPTS = "-Xmx512m"
Write-Host "Usando Java en: $env:JAVA_HOME"

$servicios = @(
    "auth-service", "mascota-service", "historial-service", "servicio-clinico-service",
    "veterinario-service", "cita-service", "novedad-service",
    "contacto-service", "notificacion-service", "report-service"
)

$resumen = @()
foreach ($servicio in $servicios) {
    Write-Host ""
    Write-Host "===== Probando $servicio =====" -ForegroundColor Cyan
    Push-Location "$raiz\$servicio"
    $salida = & .\mvnw -q test 2>&1
    $ok = ($LASTEXITCODE -eq 0)
    Pop-Location

    # Suma las pruebas de los reportes de Surefire
    $total = 0; $fallas = 0
    Get-ChildItem "$raiz\$servicio\target\surefire-reports\TEST-*.xml" -ErrorAction SilentlyContinue | ForEach-Object {
        $xml = [xml](Get-Content $_.FullName)
        $total  += [int]$xml.testsuite.tests
        $fallas += [int]$xml.testsuite.failures + [int]$xml.testsuite.errors
    }

    if ($ok) {
        Write-Host "OK: $total pruebas pasaron" -ForegroundColor Green
    } else {
        Write-Host "FALLARON $fallas de $total pruebas. Detalle:" -ForegroundColor Red
        $salida | Select-String -Pattern "FAIL|ERROR|expected|Tests run" | Select-Object -First 25 | ForEach-Object { Write-Host $_ }
    }
    $resumen += [pscustomobject]@{ Servicio = $servicio; Pruebas = $total; Fallidas = $fallas; Resultado = $(if ($ok) { "OK" } else { "REVISAR" }) }
}

Write-Host ""
Write-Host "===== RESUMEN =====" -ForegroundColor Cyan
$resumen | Format-Table -AutoSize
Write-Host ("Total de pruebas: " + ($resumen | Measure-Object -Property Pruebas -Sum).Sum)
