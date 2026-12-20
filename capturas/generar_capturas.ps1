# Levanta el sistema con Docker Compose, prueba los 3 microservicios a través del
# API Gateway (puerto 8080) y guarda las capturas de pantalla en la carpeta "capturas".
$ErrorActionPreference = 'Continue'
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8
$carpetaCapturas = $PSScriptRoot
Set-Location (Split-Path $PSScriptRoot -Parent)
Start-Transcript -Path (Join-Path $carpetaCapturas 'registro.txt') -Force | Out-Null

Add-Type -AssemblyName System.Windows.Forms
Add-Type -AssemblyName System.Drawing
Add-Type -Name Ventana -Namespace Consola -MemberDefinition @'
[DllImport("kernel32.dll")] public static extern IntPtr GetConsoleWindow();
[DllImport("user32.dll")] public static extern bool ShowWindow(IntPtr h, int c);
[DllImport("user32.dll")] public static extern bool SetForegroundWindow(IntPtr h);
'@
$ventana = [Consola.Ventana]::GetConsoleWindow()
[Consola.Ventana]::ShowWindow($ventana, 3) | Out-Null   # maximizar
$GATEWAY = 'http://localhost:8080'

function Titulo($texto) {
    Clear-Host
    Write-Host ('=' * 90) -ForegroundColor DarkCyan
    Write-Host "  $texto" -ForegroundColor Cyan
    Write-Host "  $(Get-Date -Format 'dd/MM/yyyy HH:mm:ss')" -ForegroundColor DarkGray
    Write-Host ('=' * 90) -ForegroundColor DarkCyan
}

function Capturar($nombre) {
    [Consola.Ventana]::SetForegroundWindow($ventana) | Out-Null
    Start-Sleep -Milliseconds 800
    $pantalla = [System.Windows.Forms.Screen]::PrimaryScreen.Bounds
    $imagen = New-Object System.Drawing.Bitmap $pantalla.Width, $pantalla.Height
    $grafico = [System.Drawing.Graphics]::FromImage($imagen)
    $grafico.CopyFromScreen($pantalla.Location, [System.Drawing.Point]::Empty, $pantalla.Size)
    $imagen.Save((Join-Path $carpetaCapturas "$nombre.png"), [System.Drawing.Imaging.ImageFormat]::Png)
    $grafico.Dispose(); $imagen.Dispose()
    Start-Sleep -Milliseconds 300
}

function Docker($argumentos) {
    Write-Host "PS> docker $argumentos" -ForegroundColor Yellow
    cmd /c "docker $argumentos 2>&1" | Out-Host
}

function Peticion($metodo, $ruta, $cuerpo = $null) {
    $url = if ($ruta -like "http*") { $ruta } else { "$GATEWAY$ruta" }
    Write-Host ''
    if ($cuerpo) {
        Write-Host "PS> curl.exe -X $metodo $url -H `"Content-Type: application/json`" -d '$cuerpo'" -ForegroundColor Yellow
    } else {
        Write-Host "PS> curl.exe -X $metodo $url" -ForegroundColor Yellow
    }
    $parametros = @{ Uri = $url; Method = $metodo; UseBasicParsing = $true }
    if ($cuerpo) {
        $parametros.Body = [System.Text.Encoding]::UTF8.GetBytes($cuerpo)
        $parametros.ContentType = 'application/json; charset=utf-8'
    }
    try {
        $r = Invoke-WebRequest @parametros
        $codigo = [int]$r.StatusCode
        $texto = [System.Text.Encoding]::UTF8.GetString($r.RawContentStream.ToArray())
    } catch {
        $resp = $_.Exception.Response
        if ($resp) {
            $codigo = [int]$resp.StatusCode
            $lector = New-Object System.IO.StreamReader($resp.GetResponseStream(), [System.Text.Encoding]::UTF8)
            $texto = $lector.ReadToEnd()
        } else {
            $codigo = 0; $texto = $_.Exception.Message
        }
    }
    $color = if ($codigo -ge 200 -and $codigo -lt 300) { 'Green' } else { 'Red' }
    Write-Host "HTTP $codigo" -ForegroundColor $color
    try { $texto = $texto | ConvertFrom-Json | ConvertTo-Json -Depth 6 } catch { }
    Write-Host $texto
    return $texto
}

# ---------------------------------------------------------------- 0. Docker
Titulo 'Verificando Docker'
cmd /c "docker info >nul 2>&1"
if ($LASTEXITCODE -ne 0) {
    Write-Host 'Docker Desktop no está corriendo. Ábrelo y vuelve a ejecutar generar_capturas.bat' -ForegroundColor Red
    Stop-Transcript | Out-Null
    return
}

# ---------------------------------------------------------------- 1. Levantar
Get-ChildItem $carpetaCapturas -Filter *.png -ErrorAction SilentlyContinue | Remove-Item -ErrorAction SilentlyContinue
# TrabajoEnClase usa los mismos puertos (8080, 6379, 5432): se apaga si está corriendo
$trabajo = Join-Path (Split-Path (Get-Location) -Parent) 'TrabajoEnClase'
if (Test-Path (Join-Path $trabajo 'docker-compose.yml')) {
    Titulo 'Apagando TrabajoEnClase (usa los mismos puertos)'
    Push-Location $trabajo; Docker 'compose down'; Pop-Location
}
# Detiene otros contenedores que ocupen los puertos de este proyecto
Titulo 'Liberando puertos 8080, 6379, 5432, 8091, 8092 y 8093'
foreach ($puerto in 8080, 6379, 5432, 8091, 8092, 8093) {
    $filas = docker ps --filter "publish=$puerto" --format "{{.ID}}|{{.Names}}|{{.Labels}}" 2>$null
    foreach ($fila in $filas) {
        $partes = $fila -split '\|', 3
        if ($partes.Count -ge 2 -and $partes[2] -notmatch 'com.docker.compose.project=bibliotecadigital') {
            Write-Host "Deteniendo $($partes[1]) (usa el puerto $puerto)" -ForegroundColor Yellow
            docker stop $partes[0] | Out-Host
        }
    }
}

Titulo 'docker compose up --build -d   (la primera vez tarda varios minutos)'
Docker 'compose up --build -d'
Capturar '01_docker_compose_up'

Titulo 'Esperando a que los 3 microservicios respondan por el gateway...'
$rutas = '/api/catalogo/health', '/api/prestamos/health', '/api/miembros/health'
$limite = (Get-Date).AddMinutes(8)
do {
    $listos = 0
    foreach ($ruta in $rutas) {
        try { if ((Invoke-WebRequest "$GATEWAY$ruta" -UseBasicParsing -TimeoutSec 3).StatusCode -eq 200) { $listos++ } } catch { }
    }
    Write-Host "  servicios listos: $listos / 3"
    if ($listos -lt 3) { Start-Sleep -Seconds 5 }
} while ($listos -lt 3 -and (Get-Date) -lt $limite)

# Caché vacía para que la primera consulta venga de la BASE DE DATOS
cmd /c "docker compose exec -T redis-cache redis-cli FLUSHALL >nul 2>&1"

# ---------------------------------------------------------------- 2. Contenedores
Titulo 'Captura 2 - Contenedores corriendo (docker compose ps)'
Docker 'compose ps'
Capturar '02_docker_compose_ps'

# ---------------------------------------------------------------- 3. Flujo BD -> CACHE
$consultas = @(
    @{ Nombre = 'svc-catalogo';  Ruta = '/api/catalogo/libros/978-3-16-148410-0'; Clave = 'libro:978-3-16-148410-0' },
    @{ Nombre = 'svc-prestamos'; Ruta = '/api/prestamos/PRE-1001';               Clave = 'prestamo:PRE-1001' },
    @{ Nombre = 'svc-miembros';  Ruta = '/api/miembros/M001';                    Clave = 'miembro:M001' }
)
foreach ($c in $consultas) {
    $corto = $c.Nombre.Replace('svc-', '')
    Titulo "Captura 3 - $($c.Nombre): flujo BASE DE DATOS (~80ms) -> CACHE Redis (~2ms)"
    Write-Host '1.a consulta (el dato aun no esta en Redis):' -ForegroundColor Cyan
    Peticion 'GET' $c.Ruta | Out-Null
    Write-Host '2.a consulta (el dato ya esta en Redis):' -ForegroundColor Cyan
    Peticion 'GET' $c.Ruta | Out-Null
    Docker "compose exec -T redis-cache redis-cli TTL $($c.Clave)"
    Capturar "03_flujo_$corto"
}

# ---------------------------------------------------------------- 4. redis-cli KEYS *
Titulo 'Captura 4 - Claves generadas en Redis por los 3 servicios (redis-cli KEYS *)'
Docker 'compose exec -T redis-cache redis-cli KEYS "*"'
Write-Host ''
Docker 'compose exec -T redis-cache redis-cli HGETALL libro:978-3-16-148410-0'
Capturar '04_redis_keys'

# ---------------------------------------------------------------- Pruebas directas por puerto
Titulo 'Pruebas directas por puerto (sin pasar por el Gateway)'
Peticion 'GET' 'http://localhost:8091/catalogo/health' | Out-Null
Peticion 'GET' 'http://localhost:8092/prestamos/health' | Out-Null
Peticion 'GET' 'http://localhost:8093/miembros/health' | Out-Null
Capturar '05_pruebas_directas'

# ---------------------------------------------------------------- 5. Pruebas por el gateway
Titulo 'Captura 5 - svc-catalogo a traves del API Gateway (/api/catalogo/)'
Peticion 'GET' '/api/catalogo/health' | Out-Null
$isbnNuevo = "978-0-14-" + (Get-Random -Minimum 100000 -Maximum 999999)
Peticion 'POST' '/api/catalogo/libros' ('{"isbn":"' + $isbnNuevo + '","titulo":"El Principito","autor":"Antoine de Saint-Exupéry","genero":"Fábula","anioPublicacion":1943,"copiasTotales":4,"copiasDisponibles":4}') | Out-Null
Peticion 'GET' "/api/catalogo/libros/$isbnNuevo" | Out-Null
Capturar '06_gateway_catalogo'

Titulo 'Captura 5 - svc-prestamos a traves del API Gateway (/api/prestamos/)'
Peticion 'GET' '/api/prestamos/health' | Out-Null
$respuesta = Peticion 'POST' '/api/prestamos' '{"isbn":"978-3-16-148410-0","miembroId":"M003"}'
$idPrestamo = ($respuesta | ConvertFrom-Json).datos.id
Peticion 'PUT' "/api/prestamos/$idPrestamo/devolver" | Out-Null
Capturar '06_gateway_prestamos'

Titulo 'Captura 5 - svc-miembros a traves del API Gateway (/api/miembros/)'
Peticion 'GET' '/api/miembros/health' | Out-Null
$respuesta = Peticion 'POST' '/api/miembros' '{"nombre":"Pedro Salazar","email":"pedro.salazar@uisrael.edu.ec","tipoMiembro":"DOCENTE"}'
$idMiembro = ($respuesta | ConvertFrom-Json).datos.id
Peticion 'GET' "/api/miembros/$idMiembro" | Out-Null
Capturar '06_gateway_miembros'

Titulo 'Listo. Capturas guardadas en la carpeta "capturas".'
Get-ChildItem $carpetaCapturas -Filter *.png | Select-Object Name, Length | Format-Table | Out-Host
Stop-Transcript | Out-Null
