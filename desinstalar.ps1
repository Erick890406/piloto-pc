<#
.SYNOPSIS
  Desinstala Piloto-PC de tu PC Windows.

.DESCRIPTION
  Para el servidor, quita el arranque con la sesión, el acceso directo y las
  reglas de cortafuegos, y borra la carpeta del programa. Por defecto
  conserva tus emparejamientos y ajustes (%AppData%\NexaRemote) por si
  reinstalas; con -BorrarDatos se borran también.

.EXAMPLE
  .\desinstalar.ps1
  .\desinstalar.ps1 -BorrarDatos
  .\desinstalar.ps1 -Silencioso   # para agentes de IA / consola
#>
[CmdletBinding()]
param(
    [string]$Carpeta = (Join-Path $env:LOCALAPPDATA 'Programs\PilotoPC'),
    [switch]$BorrarDatos,
    [switch]$Silencioso
)

$ErrorActionPreference = 'Stop'
$exe = Join-Path $Carpeta 'PilotoPC.exe'

if (-not (Test-Path $exe)) {
    if (-not $Silencioso) { Write-Host "Piloto-PC no está instalado en $Carpeta." }
    if ($Silencioso) { '{"ok":false,"instalado":false,"codigoSalida":2}' }
    exit 2
}

$argumentos = @('--desinstalar', '--silencioso', '--json', '--carpeta', $Carpeta)
if ($BorrarDatos) { $argumentos += '--borrar-datos' }
$salida = & $exe @argumentos
$codigoSalida = $LASTEXITCODE

if ($codigoSalida -eq 3) {
    # Las reglas de cortafuegos necesitan administrador para quitarse.
    if (-not $Silencioso) {
        Write-Host 'Falta quitar las reglas de cortafuegos: Windows pedirá permiso de administrador.'
    }
    $proceso = Start-Process -FilePath $exe -ArgumentList $argumentos -Verb RunAs -Wait -PassThru
    $codigoSalida = $proceso.ExitCode
}

if ($Silencioso) { $salida | Select-Object -Last 1 }
elseif ($codigoSalida -eq 0) {
    Write-Host 'Piloto-PC desinstalado.'
    if (-not $BorrarDatos) { Write-Host 'Tus emparejamientos y ajustes se conservan por si reinstalas.' }
}
exit $codigoSalida
