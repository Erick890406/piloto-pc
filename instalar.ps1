<#
.SYNOPSIS
  Instala Piloto-PC en tu PC Windows en un paso, sin cuenta y sin pagar nada.

.DESCRIPTION
  Descarga la última versión desde GitHub Releases, verifica su SHA-256,
  instala en tu carpeta de usuario (sin administrador), crea las reglas de
  cortafuegos solo para tu red local (ese único paso puede pedir permiso de
  administrador y te lo explica), activa el arranque con tu sesión, enciende
  el servidor y te muestra el código de emparejamiento y el enlace de la
  app Android. Correrlo otra vez actualiza y conserva tus emparejamientos.

  Instalación en un comando (PowerShell):
    irm https://raw.githubusercontent.com/Erick890406/piloto-pc/main/instalar.ps1 | iex

.EXAMPLE
  .\instalar.ps1
  .\instalar.ps1 -Silencioso          # para agentes de IA / consola
  .\instalar.ps1 -Version v1.0.5
  .\instalar.ps1 -DesdeCarpeta .\dist-release   # sin internet, desde archivos locales
#>
[CmdletBinding()]
param(
    [string]$Version = 'latest',
    [string]$Repo = 'Erick890406/piloto-pc',
    [string]$Carpeta = '',
    [string]$DesdeCarpeta = '',
    [switch]$Silencioso,
    [switch]$SinAutoinicio,
    [switch]$SinCortafuegos
)

$ErrorActionPreference = 'Stop'
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12

function Escribir($texto) { if (-not $Silencioso) { Write-Host $texto } }

$temporal = Join-Path ([IO.Path]::GetTempPath()) ("piloto-pc-" + [Guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $temporal | Out-Null

try {
    Escribir ''
    Escribir 'Piloto-PC — instalación en un paso'
    Escribir '===================================='

    # ---- 1. Conseguir los archivos (GitHub Releases o carpeta local) ----
    $zipNombre = 'PilotoPC-Windows.zip'
    $zipRuta = Join-Path $temporal $zipNombre
    $sumasRuta = Join-Path $temporal 'SHA256SUMS.txt'
    $urlApp = "https://github.com/$Repo/releases/latest/download/PilotoPC-Android.apk"

    if ($DesdeCarpeta) {
        Copy-Item (Join-Path $DesdeCarpeta $zipNombre) $zipRuta
        $sumasLocal = Join-Path $DesdeCarpeta 'SHA256SUMS.txt'
        if (Test-Path $sumasLocal) { Copy-Item $sumasLocal $sumasRuta }
        Escribir "Usando archivos locales de $DesdeCarpeta"
    }
    else {
        if ($Version -eq 'latest') {
            $base = "https://github.com/$Repo/releases/latest/download"
        } else {
            $base = "https://github.com/$Repo/releases/download/$Version"
            $urlApp = "https://github.com/$Repo/releases/download/$Version/PilotoPC-Android.apk"
        }
        Escribir "Descargando Piloto-PC ($Version) desde GitHub..."
        Invoke-WebRequest -Uri "$base/$zipNombre" -OutFile $zipRuta -UseBasicParsing
        try { Invoke-WebRequest -Uri "$base/SHA256SUMS.txt" -OutFile $sumasRuta -UseBasicParsing }
        catch { Escribir 'Aviso: no pude descargar SHA256SUMS.txt; sigo sin verificación de hash.' }
    }

    # ---- 2. Verificar SHA-256 antes de ejecutar nada ----
    if (Test-Path $sumasRuta) {
        $esperado = $null
        foreach ($linea in Get-Content $sumasRuta) {
            if ($linea -match '^([0-9a-fA-F]{64})\s+\*?(.+)$' -and $Matches[2].Trim() -eq $zipNombre) {
                $esperado = $Matches[1].ToLowerInvariant()
            }
        }
        if ($esperado) {
            $real = (Get-FileHash $zipRuta -Algorithm SHA256).Hash.ToLowerInvariant()
            if ($real -ne $esperado) {
                throw "El SHA-256 no coincide (esperado $esperado, recibido $real). No ejecuto nada."
            }
            Escribir 'SHA-256 verificado.'
        }
    }

    # ---- 3. Descomprimir e instalar con la CLI del propio servidor ----
    $extraido = Join-Path $temporal 'extraido'
    Expand-Archive -Path $zipRuta -DestinationPath $extraido -Force
    $exe = Get-ChildItem -Path $extraido -Filter 'PilotoPC.exe' -Recurse | Select-Object -First 1
    if (-not $exe) { throw 'El paquete no contiene PilotoPC.exe.' }

    $argumentos = @('--instalar', '--silencioso', '--json')
    if (-not $SinAutoinicio) { $argumentos += '--autoinicio' } else { $argumentos += '--sin-autoinicio' }
    if (-not $SinCortafuegos) { $argumentos += '--cortafuegos-local' } else { $argumentos += '--sin-cortafuegos' }
    if ($Carpeta) { $argumentos += @('--carpeta', $Carpeta) }

    Escribir 'Instalando en tu carpeta de usuario (sin administrador)...'
    $salida = & $exe.FullName @argumentos
    $codigoSalida = $LASTEXITCODE
    $resultado = $null
    try { $resultado = ($salida | Select-Object -Last 1) | ConvertFrom-Json } catch { }

    # ---- 4. Cortafuegos: único paso que puede pedir administrador ----
    if ($codigoSalida -eq 3 -and $resultado) {
        Escribir ''
        Escribir 'Solo falta crear las reglas de cortafuegos (permiten que tu teléfono'
        Escribir 'llegue a esta PC solo desde tu red local; nada se abre a internet).'
        Escribir 'Windows te pedirá permiso de administrador para ese paso.'
        $exeInstalado = $resultado.ejecutable
        $proceso = Start-Process -FilePath $exeInstalado `
            -ArgumentList @('--cortafuegos-local', '--silencioso', '--json') `
            -Verb RunAs -Wait -PassThru
        if ($proceso.ExitCode -eq 0) {
            $codigoSalida = 0
            Escribir 'Reglas de cortafuegos creadas: solo red local.'
        } else {
            Escribir 'No se crearon las reglas. Puedes repetirlo como administrador con:'
            Escribir "  `"$exeInstalado`" --cortafuegos-local"
        }
    }
    elseif ($codigoSalida -ne 0) {
        throw "La instalación devolvió el código $codigoSalida. Salida: $salida"
    }

    # ---- 5. Código de emparejamiento y app ----
    $codigo = $null
    if ($resultado) { $codigo = $resultado.codigoEmparejamiento }
    if (-not $codigo -and $resultado) {
        try {
            $estado = (& $resultado.ejecutable --codigo-emparejamiento --json | Select-Object -Last 1) | ConvertFrom-Json
            $codigo = $estado.codigoEmparejamiento
        } catch { }
    }

    Escribir ''
    Escribir 'Listo. Piloto-PC está instalado y encendido en la bandeja del sistema.'
    if ($codigo) { Escribir "Código de emparejamiento: $codigo  (caduca en 5 minutos)" }
    Escribir ''
    Escribir 'En tu teléfono Android:'
    Escribir "  1. Descarga la app: $urlApp"
    Escribir '  2. Ábrela y permite instalarla si Android lo pregunta'
    Escribir '     (es normal fuera de Play Store: Ajustes > Instalar apps desconocidas).'
    Escribir '  3. Con la misma red Wi-Fi que esta PC, elige tu PC y escribe el código.'
    Escribir ''
    Escribir 'Sin instalar nada también puedes abrir el cliente web desde el teléfono:'
    Escribir '  http://<IP-de-esta-PC>:19513  (mismo código)'
    Escribir ''
    Escribir 'Desinstalar cuando quieras:  PilotoPC.exe --desinstalar --silencioso'

    if ($Silencioso -and $resultado) {
        $resultado | Add-Member -NotePropertyName descargaAppAndroid -NotePropertyValue $urlApp -Force
        $resultado | ConvertTo-Json -Compress
    }
    exit $codigoSalida
}
finally {
    Remove-Item -Recurse -Force $temporal -ErrorAction SilentlyContinue
}
