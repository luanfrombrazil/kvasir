# Gera o instalador do Kvasir para Windows: target\dist\Kvasir-<versão>.exe.
#
#   powershell -ExecutionPolicy Bypass -File packaging\windows\empacotar.ps1 [-Version 1.0]
#
# Sem -Version, usa a do pom.xml. Numa pré-versão (0.1-alpha) o jpackage e o Inno Setup recebem
# só os números, que é o que o Windows aceita; o app e o nome do instalador levam a versão
# inteira. Precisa do JDK 25 (jpackage), do Maven e do Inno Setup (iscc.exe no PATH ou na pasta
# padrão). O Tectonic e o Git não vão dentro: o instalador oferece os dois em caixinhas no fim.
param(
    [string]$Version = ""
)

$ErrorActionPreference = "Stop"
$root = Split-Path -Parent (Split-Path -Parent $PSScriptRoot)
Set-Location $root

[xml]$pom = Get-Content (Join-Path $root "pom.xml")
if ($Version -eq "") {
    $Version = $pom.project.version -replace "-SNAPSHOT", ""
}
$Number = $Version -replace "-.*$", ""
$artifact = "$($pom.project.artifactId)-$($pom.project.version).jar"

& mvn -q clean package -DskipTests
if ($LASTEXITCODE -ne 0) {
    throw "mvn package falhou"
}

$libs = Join-Path $root "target\libs"
Copy-Item (Join-Path $root "target\$artifact") $libs
$dist = Join-Path $root "target\dist"

& jpackage "@packaging\jpackage.args" `
    --type app-image `
    --app-version $Number `
    --java-options "-Dkvasir.version=$Version" `
    --input $libs `
    --main-jar $artifact `
    --icon (Join-Path $root "packaging\icon\kvasir.ico") `
    --dest $dist
if ($LASTEXITCODE -ne 0) {
    throw "jpackage falhou"
}

$iscc = Get-Command iscc.exe -ErrorAction SilentlyContinue
if ($iscc) {
    $iscc = $iscc.Source
} else {
    $iscc = @("${env:ProgramFiles(x86)}\Inno Setup 6\ISCC.exe", "$env:ProgramFiles\Inno Setup 6\ISCC.exe",
              "${env:ProgramFiles(x86)}\Inno Setup 7\ISCC.exe", "$env:ProgramFiles\Inno Setup 7\ISCC.exe",
              "$env:LOCALAPPDATA\Programs\Inno Setup 6\ISCC.exe") |
        Where-Object { Test-Path $_ } | Select-Object -First 1
}
if (-not $iscc) {
    throw "Inno Setup não encontrado. Instale de https://jrsoftware.org/isdl.php ou com: winget install JRSoftware.InnoSetup"
}

& $iscc "/DAppVersion=$Number" "/DAppFullVersion=$Version" "/DAppImage=$dist\Kvasir" "/DOutputDir=$dist" (Join-Path $PSScriptRoot "kvasir.iss")
if ($LASTEXITCODE -ne 0) {
    throw "Inno Setup falhou"
}
Write-Host "Instalador: $dist\Kvasir-$Version.exe"
