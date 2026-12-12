# Guarda una captura de la pantalla principal en la carpeta "capturas"
# Uso: .\capturas\capturar.ps1 nombre_de_la_captura
param([Parameter(Mandatory = $true)][string]$Nombre)

Add-Type -AssemblyName System.Windows.Forms
Add-Type -AssemblyName System.Drawing

Start-Sleep -Milliseconds 400
$pantalla = [System.Windows.Forms.Screen]::PrimaryScreen.Bounds
$imagen = New-Object System.Drawing.Bitmap $pantalla.Width, $pantalla.Height
$grafico = [System.Drawing.Graphics]::FromImage($imagen)
$grafico.CopyFromScreen($pantalla.Location, [System.Drawing.Point]::Empty, $pantalla.Size)

$ruta = Join-Path $PSScriptRoot ($Nombre + ".png")
$imagen.Save($ruta, [System.Drawing.Imaging.ImageFormat]::Png)
$grafico.Dispose()
$imagen.Dispose()
Write-Host "Captura guardada: $ruta"
