# Gera o SecondBrain para Windows (fase 12).
#
#   powershell -ExecutionPolicy Bypass -File packaging\empacotar.ps1
#
# Sempre sai target\dist\SecondBrain (a pasta do programa, com o SecondBrain.exe) e
# target\dist\SecondBrain-<versão>.zip. Com o WiX Toolset instalado sai também o instalador
# target\dist\SecondBrain-<versão>.exe, com atalho no menu Iniciar e na área de trabalho.
# O Tectonic vai junto, em tools\tectonic, onde o app já o procura.
param(
    [string]$Tectonic = "",
    [switch]$SkipTests
)

$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
Set-Location $root

[xml]$pom = Get-Content (Join-Path $root "pom.xml")
$version = $pom.project.version -replace "-SNAPSHOT", ""
$artifact = "$($pom.project.artifactId)-$($pom.project.version).jar"

if ($Tectonic -eq "") {
    $Tectonic = Join-Path $root "tools\tectonic\tectonic.exe"
}
if (-not (Test-Path $Tectonic)) {
    throw "Tectonic não encontrado em $Tectonic. Baixe o tectonic.exe para tools\tectonic ou passe -Tectonic <caminho>."
}

$mvnArgs = @("-q", "clean", "package")
if ($SkipTests) {
    $mvnArgs += "-DskipTests"
}
& mvn @mvnArgs
if ($LASTEXITCODE -ne 0) {
    throw "mvn package falhou"
}

$libs = Join-Path $root "target\libs"
Copy-Item (Join-Path $root "target\$artifact") $libs
$dist = Join-Path $root "target\dist"
if (Test-Path $dist) {
    Remove-Item -Recurse -Force $dist
}

$common = @(
    "--name", "SecondBrain",
    "--app-version", $version,
    "--description", "SecondBrain",
    "--dest", $dist
)

& jpackage @common `
    --type app-image `
    --input $libs `
    --main-jar $artifact `
    --main-class io.github.luanfrombrazil.secondbrain.app.Launcher `
    --icon (Join-Path $PSScriptRoot "secondbrain.ico") `
    --add-modules "java.se,jdk.unsupported,jdk.crypto.ec,jdk.localedata,jdk.charsets,jdk.zipfs,jdk.accessibility,jdk.jsobject,jdk.httpserver" `
    --jlink-options "--strip-debug --no-header-files --no-man-pages" `
    --java-options "--enable-native-access=ALL-UNNAMED" `
    --java-options "--add-opens=java.base/java.nio=ALL-UNNAMED" `
    --java-options "--add-opens=java.base/jdk.internal.ref=ALL-UNNAMED" `
    --java-options "-Xmx2g"
if ($LASTEXITCODE -ne 0) {
    throw "jpackage (app-image) falhou"
}

$image = Join-Path $dist "SecondBrain"
$tools = New-Item -ItemType Directory -Force (Join-Path $image "tools\tectonic")
Copy-Item $Tectonic (Join-Path $tools "tectonic.exe")

Compress-Archive -Path $image -DestinationPath (Join-Path $dist "SecondBrain-$version.zip") -Force

$wix = (Get-Command wix.exe -ErrorAction SilentlyContinue) -or (Get-Command candle.exe -ErrorAction SilentlyContinue)
if ($wix) {
    & jpackage @common `
        --type exe `
        --app-image $image `
        --win-menu `
        --win-menu-group "SecondBrain" `
        --win-shortcut `
        --win-dir-chooser `
        --win-per-user-install `
        --win-upgrade-uuid "6f1c2b7e-3d1a-4f5e-9a3b-2c7d8e9f0a14"
    if ($LASTEXITCODE -ne 0) {
        throw "jpackage (exe) falhou"
    }
    Write-Host "Instalador: $dist\SecondBrain-$version.exe"
} else {
    Write-Host "Sem o WiX Toolset: saiu só a pasta e o zip. Para o instalador .exe, instale o WiX e rode de novo."
}
Write-Host "Programa: $image\SecondBrain.exe"
