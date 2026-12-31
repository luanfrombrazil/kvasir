# Baixa e instala o Tectonic ou o Git, pelas caixinhas do fim do instalador do Kvasir.
#
#   extras.ps1 -Program tectonic -AppDir <pasta do Kvasir>
#   extras.ps1 -Program git [-AllUsers]
#
# Pega sempre a versão mais nova publicada no GitHub de cada um que traz o arquivo do Windows.
param(
    [Parameter(Mandatory)][ValidateSet("tectonic", "git")][string]$Program,
    [string]$AppDir = "",
    [switch]$AllUsers
)

$ErrorActionPreference = "Stop"
$ProgressPreference = "SilentlyContinue"
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12

# A mais nova que traz o arquivo: o Tectonic publica também uma versão de cada parte dele, sem
# arquivos, e qualquer uma delas pode ser a "latest" do GitHub.
function Get-LatestAsset([string]$Repository, [string]$Pattern) {
    $releases = Invoke-RestMethod -Headers @{ "User-Agent" = "Kvasir-installer" } `
        "https://api.github.com/repos/$Repository/releases?per_page=100"
    foreach ($release in $releases) {
        if ($release.draft -or $release.prerelease) {
            continue
        }
        $asset = $release.assets | Where-Object { $_.name -match $Pattern } | Select-Object -First 1
        if ($asset) {
            return $asset
        }
    }
    throw "Nenhum arquivo de $Repository combina com $Pattern"
}

function Save-Asset($Asset) {
    $file = Join-Path $env:TEMP $Asset.name
    Write-Host "Baixando $($Asset.name)..."
    Invoke-WebRequest -UseBasicParsing -Headers @{ "User-Agent" = "Kvasir-installer" } `
        -Uri $Asset.browser_download_url -OutFile $file
    return $file
}

try {
    switch ($Program) {
        "tectonic" {
            # Fica em <Kvasir>\tools\tectonic, onde o app já o procura.
            $asset = Get-LatestAsset "tectonic-typesetting/tectonic" "x86_64-pc-windows-msvc\.zip$"
            $zip = Save-Asset $asset
            $target = Join-Path $AppDir "tools\tectonic"
            New-Item -ItemType Directory -Force $target | Out-Null
            Expand-Archive -Path $zip -DestinationPath $target -Force
            Remove-Item $zip
            Write-Host "Tectonic instalado em $target"
        }
        "git" {
            $asset = Get-LatestAsset "git-for-windows/git" "^Git-[\d.]+-64-bit\.exe$"
            $setup = Save-Asset $asset
            $arguments = @("/SILENT", "/NORESTART", "/SUPPRESSMSGBOXES")
            $arguments += $(if ($AllUsers) { "/ALLUSERS" } else { "/CURRENTUSER" })
            $process = Start-Process -FilePath $setup -ArgumentList $arguments -Wait -PassThru
            Remove-Item $setup
            if ($process.ExitCode -ne 0) {
                throw "O instalador do Git terminou com o código $($process.ExitCode)"
            }
            Write-Host "Git instalado"
        }
    }
} catch {
    Write-Host ""
    Write-Host "Não deu para instalar o ${Program}: $($_.Exception.Message)" -ForegroundColor Red
    Write-Host "Dá para instalar depois, à mão. Aperte Enter para fechar."
    Read-Host | Out-Null
    exit 1
}
