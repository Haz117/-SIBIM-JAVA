#Requires -Version 5.1
<#
.SYNOPSIS
    Builds a self-contained Windows app-image (or installer) for SIBIM Desktop.
    Works both locally and in GitHub Actions CI/CD.

.PARAMETER Type
    jpackage output type: app-image (default), exe, or msi.
    exe/msi require WiX Toolset 3.x — install with: choco install wixtoolset

.PARAMETER Version
    App version string. Defaults to the version in pom.xml.
    In CI the release workflow sets this from the git tag (e.g. 1.2.3).

.PARAMETER ZipOutput
    When set, zips the app-image folder after creation (useful for CD artifact upload).

.PARAMETER SkipTests
    Skip running tests before packaging (default: false).

.EXAMPLE
    .\build-installer.ps1                              # portable app-image, local
    .\build-installer.ps1 -Type exe                   # .exe installer (needs WiX 3.x)
    .\build-installer.ps1 -Type exe -SkipTests        # skip tests for quick iteration
    .\build-installer.ps1 -ZipOutput                  # app-image + zip for distribution
    .\build-installer.ps1 -Version 1.2.0 -ZipOutput   # version override (used by CI)
#>
param(
    [ValidateSet("app-image", "exe", "msi")]
    [string]$Type      = "app-image",
    [string]$Version   = "",
    [switch]$ZipOutput,
    [switch]$SkipTests
)

$ErrorActionPreference = "Stop"

$Root   = Split-Path -Parent $PSScriptRoot
$Target = "$Root\target"
$Out    = "$PSScriptRoot\dist"
$Icon   = "$Root\src\main\resources\img\icon.ico"

# ── Locate Maven ──────────────────────────────────────────────────────────────
$LocalMvn = "$Root\maven-dist\apache-maven-3.9.9\bin\mvn.cmd"
if (Test-Path $LocalMvn) {
    $Maven = $LocalMvn
} else {
    $mvnOnPath = Get-Command mvn -ErrorAction SilentlyContinue
    if ($mvnOnPath) { $Maven = $mvnOnPath.Source }
    else { throw "Maven not found. Install Maven or make sure maven-dist/ exists." }
}
Write-Host "Using Maven: $Maven"

# ── Locate jpackage ───────────────────────────────────────────────────────────
$JpackagePath = $null

if ($env:JAVA_HOME -and (Test-Path "$env:JAVA_HOME\bin\jpackage.exe")) {
    $JpackagePath = "$env:JAVA_HOME\bin\jpackage.exe"
} else {
    $Candidates = @(
        "C:\Program Files\Microsoft\jdk-21.0.11.10-hotspot",
        "C:\Program Files\Eclipse Adoptium\jdk-21*",
        "C:\Program Files\Java\jdk-21*"
    ) | ForEach-Object { Resolve-Path $_ -ErrorAction SilentlyContinue } |
        Where-Object { Test-Path "$_\bin\jpackage.exe" } |
        Select-Object -First 1

    if ($Candidates) {
        $JpackagePath = "$Candidates\bin\jpackage.exe"
    } else {
        $javaExe = Get-Command java -ErrorAction SilentlyContinue
        if ($javaExe) {
            $candidate = Join-Path (Split-Path (Split-Path $javaExe.Source)) "jpackage.exe"
            if (Test-Path $candidate) { $JpackagePath = $candidate }
        }
    }
}

if (-not $JpackagePath) { throw "jpackage.exe not found. Install JDK 21+." }
Write-Host "Using jpackage: $JpackagePath"

# ── Verify WiX when needed ────────────────────────────────────────────────────
if ($Type -ne "app-image") {
    # Portable WiX unzipped into tools\wix314 (git-ignored) — no admin needed:
    # https://github.com/wixtoolset/wix3/releases/download/wix3141rtm/wix314-binaries.zip
    $LocalWix = "$Root\tools\wix314"
    if (Test-Path "$LocalWix\candle.exe") { $env:PATH = "$LocalWix;$env:PATH" }
    $candle = Get-Command candle.exe -ErrorAction SilentlyContinue
    if (-not $candle) {
        Write-Host ""
        Write-Host "[ERROR] WiX Toolset 3.x not found on PATH." -ForegroundColor Red
        Write-Host "        jpackage --type $Type requires WiX 3.x (candle.exe / light.exe)." -ForegroundColor Red
        Write-Host ""
        Write-Host "  Install options:" -ForegroundColor Yellow
        Write-Host "    1. choco install wixtoolset         (recommended if you have Chocolatey)" -ForegroundColor Yellow
        Write-Host "    2. Download WiX 3.14 from https://github.com/wixtoolset/wix3/releases" -ForegroundColor Yellow
        Write-Host ""
        Write-Host "  After installing, open a new terminal so PATH is refreshed, then re-run." -ForegroundColor Yellow
        Write-Host ""

        $installNow = Read-Host "Install WiX now via Chocolatey? [y/N]"
        if ($installNow -eq 'y' -or $installNow -eq 'Y') {
            if (-not (Get-Command choco -ErrorAction SilentlyContinue)) {
                throw "Chocolatey not found. Install it from https://chocolatey.org/install then re-run."
            }
            Write-Host "Installing WiX Toolset via Chocolatey..."
            choco install wixtoolset --yes --no-progress
            if ($LASTEXITCODE -ne 0) { throw "WiX installation failed." }
            # Refresh PATH in current session
            $env:PATH = [System.Environment]::GetEnvironmentVariable("PATH", "Machine") + ";" + $env:PATH
            Write-Host "WiX installed." -ForegroundColor Green
        } else {
            throw "WiX Toolset required for -Type $Type. Aborting."
        }
    } else {
        Write-Host "Using WiX: $($candle.Source)"
    }
}

# ── Resolve version ───────────────────────────────────────────────────────────
if (-not $Version) {
    [xml]$pom = Get-Content "$Root\pom.xml" -Encoding UTF8
    $Version = $pom.project.version
    Write-Host "Version from pom.xml: $Version"
} else {
    Write-Host "Version (override): $Version"
}

$steps = if ($SkipTests) { 2 } else { 3 }
$step  = 1

# ── Run tests ─────────────────────────────────────────────────────────────────
if (-not $SkipTests) {
    Write-Host "`n[$step/$steps] Running tests..."
    & $Maven -f "$Root\pom.xml" --no-transfer-progress test -q
    if ($LASTEXITCODE -ne 0) { throw "Tests failed (exit $LASTEXITCODE). Fix failures or pass -SkipTests." }
    Write-Host "Tests passed." -ForegroundColor Green
    $step++
}

# ── Build fat JAR ─────────────────────────────────────────────────────────────
Write-Host "`n[$step/$steps] Building fat JAR..."
& $Maven -f "$Root\pom.xml" --no-transfer-progress clean package -DskipTests -q
if ($LASTEXITCODE -ne 0) { throw "Maven build failed (exit $LASTEXITCODE)" }
$step++

$Jar = Get-ChildItem $Target -Filter "sibim-desktop-*.jar" |
       Where-Object { $_.Name -notlike "*original*" -and $_.Name -notlike "*shaded*" } |
       Sort-Object LastWriteTime -Descending |
       Select-Object -First 1

if (-not $Jar) { throw "Fat JAR not found in $Target" }
Write-Host "Fat JAR: $($Jar.Name)  ($([math]::Round($Jar.Length/1MB, 1)) MB)"

# jpackage copies EVERYTHING in --input into the app and puts every jar there
# on the classpath. Pointing it at target/ shipped test-classes, surefire
# reports, jacoco.exec and three copies of the fat JAR. Stage only the one jar.
$Stage = "$Target\jpackage-input"
if (Test-Path $Stage) { Remove-Item -Recurse -Force $Stage }
New-Item -ItemType Directory -Force -Path $Stage | Out-Null
Copy-Item $Jar.FullName $Stage

# Connection settings the installed app uses when the PC has no
# %APPDATA%\SIBIM\.env of its own — so installing is just running the .exe.
# packaging\sibim.env is git-ignored (it holds the sibim_app password: a
# least-privilege DB user, see scripts\sql\rol_app_minimo.sql).
$BundledEnv = "$PSScriptRoot\sibim.env"
if (Test-Path $BundledEnv) {
    Copy-Item $BundledEnv "$Stage\sibim.env"
    Write-Host "Including connection settings: packaging\sibim.env"
} else {
    Write-Host "[WARN] packaging\sibim.env not found: the installed app will open OFFLINE until each PC is configured." -ForegroundColor Yellow
}

# ── Run jpackage ──────────────────────────────────────────────────────────────
Write-Host "`n[$step/$steps] Creating $Type → $Out"
New-Item -ItemType Directory -Force -Path $Out | Out-Null
# jpackage refuses to overwrite a previous app-image.
if (Test-Path "$Out\SIBIM Desktop") { Remove-Item -Recurse -Force "$Out\SIBIM Desktop" }

$jargs = @(
    "--type",        $Type,
    "--name",        "SIBIM Desktop",
    "--app-version", $Version,
    "--vendor",      "H. Ayuntamiento Municipal",
    "--description", "Sistema Integral de Bienes Municipales",
    "--input",       $Stage,
    "--main-jar",    $Jar.Name,
    "--main-class",  "com.sibim.Main",
    "--dest",        $Out,
    "--java-options", "-Xmx512m",
    "--java-options", "-Dfile.encoding=UTF-8",
    # jpackage expands $APPDIR to the installed app folder (where sibim.env lands).
    "--java-options", '-Dsibim.config.dir=$APPDIR'
)

if (Test-Path $Icon) { $jargs += "--icon", $Icon }

if ($Type -ne "app-image") {
    # In Spanish and with SIBIM's look (4-dic-2026; it came in English with WiX's red CD).
    # packaging\instalador has the Spanish texts (MsiInstallerStrings_es.wxl: jpackage hands its
    # culture to WiX first) and the two pictures: banner.bmp (493x58, over each step) and
    # bienvenida.bmp (493x312, the first and last step). The pictures go in through main.wxs:
    # the JDK's own, taken from its jmod so it stays the one of this JDK, with two WixVariable;
    # and WixUI_ErrorProgressText, WiX's progress and error texts in Spanish (without it Windows
    # put its own under «Instalando SIBIM», «Archivo: [1], Directorio: [9]», brackets and all).
    $Recursos = "$Target\jpackage-recursos"
    if (Test-Path $Recursos) { Remove-Item -Recurse -Force $Recursos }
    New-Item -ItemType Directory -Force -Path $Recursos | Out-Null
    Copy-Item "$PSScriptRoot\instalador\*" $Recursos
    $JdkHome = Split-Path (Split-Path $JpackagePath)
    $Jmod    = "$JdkHome\jmods\jdk.jpackage.jmod"
    if (-not (Test-Path $Jmod)) { throw "No se encuentra ${Jmod}; hace falta para el main.wxs del instalador." }
    $Extraido = "$Target\jpackage-jmod"
    if (Test-Path $Extraido) { Remove-Item -Recurse -Force $Extraido }
    & "$JdkHome\bin\jmod.exe" extract --dir $Extraido $Jmod
    if ($LASTEXITCODE -ne 0) { throw "jmod extract failed (exit $LASTEXITCODE)" }
    $MainWxs = Get-Content "$Extraido\classes\jdk\jpackage\internal\resources\main.wxs" -Raw -Encoding UTF8
    $Ancla   = '<UIRef Id="JpUI"/>'
    if (-not $MainWxs.Contains($Ancla)) { throw "El main.wxs de este JDK ya no trae ${Ancla}; revisar packaging\instalador." }
    $Dibujos = "<WixVariable Id=`"WixUIBannerBmp`" Value=`"$Recursos\banner.bmp`"/>`r`n    " +
               "<WixVariable Id=`"WixUIDialogBmp`" Value=`"$Recursos\bienvenida.bmp`"/>`r`n    " +
               "<UIRef Id=`"WixUI_ErrorProgressText`"/>`r`n    "
    $MainWxs = $MainWxs.Replace($Ancla, $Dibujos + $Ancla).Replace('<?define JpProductLanguage=1033 ?>', '<?define JpProductLanguage=2058 ?>')
    [System.IO.File]::WriteAllText("$Recursos\main.wxs", $MainWxs, (New-Object System.Text.UTF8Encoding $false))
    Remove-Item -Recurse -Force $Extraido
    $jargs += "--resource-dir", $Recursos


    # Fixed upgrade code: installing a newer version replaces the old one
    # instead of adding a second "SIBIM Desktop" to Programs and Features.
    # Per-user: installs under %LOCALAPPDATA% without administrator rights, so
    # municipal staff (usually not Windows admins) can take the updates SIBIM
    # offers at startup (Configuración > Publicar actualización).
    $jargs += "--win-per-user-install"
    $jargs += "--win-menu", "--win-shortcut", "--win-dir-chooser",
              "--win-menu-group", "SIBIM",
              "--win-upgrade-uuid", "6f1c2a52-7d0e-4b8a-9f3e-5b1d2c4e8a71"
}

& $JpackagePath @jargs
if ($LASTEXITCODE -ne 0) { throw "jpackage failed (exit $LASTEXITCODE)" }

# ── Optional zip ──────────────────────────────────────────────────────────────
if ($ZipOutput -or $Type -eq "app-image") {
    $AppFolder = "$Out\SIBIM Desktop"
    $ZipFile   = "$Out\SIBIM-Desktop-$Version-win64-portable.zip"
    if (Test-Path $AppFolder) {
        if (Test-Path $ZipFile) { Remove-Item $ZipFile -Force }
        Compress-Archive -Path $AppFolder -DestinationPath $ZipFile -CompressionLevel Optimal
        $sizeMb = [math]::Round((Get-Item $ZipFile).Length / 1MB, 1)
        Write-Host "Portable zip: $ZipFile  ($sizeMb MB)"
    }
} else {
    # Rename exe to consistent artifact name (no spaces). Exactly this version's:
    # an installer of another version left in dist was once renamed and signed as this one.
    $exeFile = Get-ChildItem $Out -Filter "SIBIM Desktop-$Version.exe" | Select-Object -First 1
    if (-not $exeFile) { throw "jpackage did not leave 'SIBIM Desktop-$Version.exe' in $Out" }
    if ($exeFile) {
        $cleanName = "$Out\SIBIM-Desktop-$Version-win64-setup.exe"
        if (Test-Path $cleanName) { Remove-Item $cleanName -Force }
        Rename-Item $exeFile.FullName $cleanName
        $sizeMb = [math]::Round((Get-Item $cleanName).Length / 1MB, 1)
        Write-Host "Installer: $cleanName  ($sizeMb MB)"
    }
}

# ── Signature for SIBIM's update channel ──────────────────────────────────────
# Configuración > Publicar actualización only accepts an installer with the
# <installer>.firma that TI's key produces here, and the PCs only install those
# (see FirmaActualizaciones). The key lives in %APPDATA%\SIBIM on this PC only.
if ($Type -ne "app-image") {
    $Instalador = Get-ChildItem $Out -Filter "SIBIM-Desktop-$Version-win64-setup.exe" | Select-Object -First 1
    if (-not $Instalador) { $Instalador = Get-ChildItem $Out -Filter "*$Version*.msi" | Select-Object -First 1 }
    if ($Instalador) {
        $JavaExe = Join-Path (Split-Path $JpackagePath) "java.exe"
        & $JavaExe -cp $Jar.FullName com.sibim.service.FirmaActualizaciones firmar $Instalador.FullName $Version
        if ($LASTEXITCODE -eq 2) {
            Write-Host "[WARN] Installer NOT signed (no key on this PC): it can be installed by hand, but not published through SIBIM." -ForegroundColor Yellow
        } elseif ($LASTEXITCODE -ne 0) {
            throw "Signing failed (exit $LASTEXITCODE): see the message above."
        }
    }
}

Write-Host ""
Write-Host "Done. Output: $Out" -ForegroundColor Green
