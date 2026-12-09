# Genera la instalación local de Windows (PointSale.exe + runtime + H2).
#
# Uso:
#   mvn clean install
#   .\scripts\build-local-exe.ps1
#
# El resultado queda en target\dist\PointSale\PointSale.exe
# Hay que distribuir la carpeta completa: el .exe no funciona solo.

param(
    [switch]$SkipPackage,
    [string]$Version = "1.0.0"
)

$ErrorActionPreference = "Stop"
$root = Split-Path -Parent (Split-Path -Parent $MyInvocation.MyCommand.Path)
Set-Location $root

function Resolve-Jpackage {
    if ($env:JAVA_HOME) {
        $candidate = Join-Path $env:JAVA_HOME "bin\jpackage.exe"
        if (Test-Path $candidate) { return $candidate }
    }
    $cmd = Get-Command jpackage -ErrorAction SilentlyContinue
    if ($cmd) { return $cmd.Source }
    throw "No se encontró jpackage. Instala un JDK 17 o superior (no basta el JRE) y define JAVA_HOME."
}

if (-not $SkipPackage) {
    Write-Host "Compilando el jar..."
    & mvn -DskipTests package
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
}

$jar = Get-ChildItem (Join-Path $root "target") -Filter "point-sale-*.jar" |
    Where-Object { $_.Name -notmatch '\.original$' -and $_.Name -notmatch 'sources|javadoc' } |
    Sort-Object LastWriteTime -Descending |
    Select-Object -First 1

if (-not $jar) {
    throw "No está el jar en target. Ejecuta antes: mvn -DskipTests package"
}

$appVersion = ($Version -replace '-SNAPSHOT', '' -replace '[^0-9.]', '').Trim('.')
if ([string]::IsNullOrWhiteSpace($appVersion)) { $appVersion = "1.0.0" }

$inputDir = Join-Path $root "target\jpackage-input"
$dest = Join-Path $root "target\dist"
if (Test-Path $inputDir) { Remove-Item $inputDir -Recurse -Force }
if (Test-Path $dest) { Remove-Item $dest -Recurse -Force }
New-Item $inputDir -ItemType Directory | Out-Null
Copy-Item $jar.FullName (Join-Path $inputDir $jar.Name)

$jpackage = Resolve-Jpackage
Write-Host "Empaquetando PointSale.exe con $jpackage ..."

& $jpackage `
    --type app-image `
    --name PointSale `
    --app-version $appVersion `
    --vendor "Point Sale" `
    --description "Punto de venta local con base H2 embebida" `
    --input $inputDir `
    --main-jar $jar.Name `
    --dest $dest `
    --java-options "-Dspring.profiles.active=local" `
    --java-options "-Dfile.encoding=UTF-8" `
    --java-options "-Djava.awt.headless=false" `
    --java-options "-Xms128m" `
    --java-options "-Xmx512m" `
    --add-modules ALL-MODULE-PATH `
    --win-console

if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

$image = Join-Path $dest "PointSale"
$readme = @"
Point Sale — instalación local
================================

1. Copia esta carpeta completa a la computadora del punto de venta.
   PointSale.exe necesita la carpeta runtime y app que están a su lado.
2. Ejecuta PointSale.exe.
3. Se abre el navegador en http://localhost:8080/login
4. Usuario inicial: admin
   Contraseña inicial: secret123

La base de datos es H2 embebida. Los archivos quedan en la carpeta data
de esta misma instalación (ventas, productos, usuarios y tickets).
Para respaldar, copia la carpeta data con la aplicación detenida.

Para detener el punto de venta, cierra la ventana de consola.

La instalación con Docker sigue usando MySQL y no usa esta base H2.
"@
Set-Content -Path (Join-Path $image "LEEME.txt") -Value $readme -Encoding UTF8

Write-Host ""
Write-Host "Listo: $image\PointSale.exe"
Write-Host "Distribuye la carpeta completa PointSale."
