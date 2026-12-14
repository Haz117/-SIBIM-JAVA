#Requires -Version 5.1
<#
.SYNOPSIS
    Deja listo el instalador para que cada PC entre solo con usuario y contrasena.

.DESCRIPTION
    Se corre UNA vez, en la PC de administracion, antes de generar el instalador:

      1. Genera la contrasena del rol sibim_app (o conserva la que ya tenia
         packaging\sibim.env) y escribe packaging\sibim.env, que el instalador
         lleva dentro (packaging\build-installer.ps1). git lo ignora.
      2. Copia al portapapeles scripts\sql\rol_app_minimo.sql con esa
         contrasena y abre el SQL Editor de Supabase: pegar y "Run".
      3. Comprueba que sibim_app entra, que solo puede trabajar con datos y
         cuantas areas ya tienen su cuenta.
      4. Si se pide, genera el instalador.

    La contrasena nunca se muestra en pantalla ni se guarda en otro archivo.
    Con ella, una PC recien instalada se conecta sola: solo se escribe el
    usuario y la contrasena de la cuenta del area. Una PC que ya tenga su
    propio %APPDATA%\SIBIM\.env sigue usando ese (como la de administracion).

    Con -Areas hace lo mismo con sibim_areas (scripts\sql\rol_areas.sql), el
    usuario que solo puede lo que hace un area: el instalador, que reciben
    todas las PCs, lleva esa conexion. Antes guarda la de sibim_app en
    packaging\conexion-patrimonio.env, para las PCs de Patrimonio (en SIBIM:
    Configuracion -> Conexion de esta PC; o configurar-sibim.ps1 -Archivo).
    El SQL lleva tambien scripts\sql\storage_fotos.sql (facturas en PDF).

    Con -RenovarPatrimonio cambia la contrasena de sibim_app, la que llevaron
    todos los instaladores hasta la 1.0.53. Solo cuando TODAS las PCs ya
    tengan la version con la conexion de las areas (Configuracion -> Equipos
    por cuenta: ninguna "sin dato todavia"). Deja el archivo nuevo en
    packaging\conexion-patrimonio.env para llevarlo a las PCs de Patrimonio.
.EXAMPLE
    powershell -ExecutionPolicy Bypass -File packaging\preparar-conexion.ps1
    powershell -ExecutionPolicy Bypass -File packaging\preparar-conexion.ps1 -Areas
    powershell -ExecutionPolicy Bypass -File packaging\preparar-conexion.ps1 -RenovarPatrimonio
#>
param([switch]$Areas, [switch]$RenovarPatrimonio)
$ErrorActionPreference = "Stop"

$Root      = Split-Path -Parent $PSScriptRoot
$EnvFile   = "$PSScriptRoot\sibim.env"
$Rol       = if ($Areas) { "sibim_areas" } else { "sibim_app" }
$SqlFile   = if ($Areas) { "$Root\scripts\sql\rol_areas.sql" } else { "$Root\scripts\sql\rol_app_minimo.sql" }
$Patrimonio = "$PSScriptRoot\conexion-patrimonio.env"
$Proyecto  = "zjrzrcfpvkkefsscvzyh"
$DbUrl     = "jdbc:postgresql://aws-0-us-east-1.pooler.supabase.com:5432/postgres"
$DbUser    = "$Rol.$Proyecto"
$SqlEditor = "https://supabase.com/dashboard/project/$Proyecto/sql/new"
$Utf8      = New-Object System.Text.UTF8Encoding($false)

function Leer-Env([string]$ruta) {
    $valores = @{}
    foreach ($linea in [IO.File]::ReadAllLines($ruta, $Utf8)) {
        if ($linea -match '^\s*([A-Z_]+)\s*=\s*(.*)$') { $valores[$Matches[1]] = $Matches[2].Trim() }
    }
    return $valores
}

function Nueva-Clave {
    $alfabeto = "abcdefghijkmnpqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    $bytes = New-Object byte[] 40
    [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
    return -join ($bytes | ForEach-Object { $alfabeto[$_ % $alfabeto.Length] })
}

# Pone el SQL en el portapapeles, abre el SQL Editor y espera a que se ejecute.
function Pegar-En-Supabase([string]$sqlListo, [string]$que) {
    Set-Clipboard -Value $sqlListo
    Write-Host ""
    Write-Host "  El SQL de $que ya esta en el portapapeles." -ForegroundColor Yellow
    Write-Host "  Se abre el SQL Editor de Supabase: pega (Ctrl+V) y da clic en Run."
    Write-Host "  Debe terminar con 'Success. No rows returned'."
    Write-Host "  No copies nada ni tomes capturas de pantalla antes de pegar: reemplazan el portapapeles." -ForegroundColor DarkGray
    Start-Process $SqlEditor
    while ((Read-Host "  Cuando lo hayas ejecutado, presiona Enter (C + Enter = copiarlo otra vez)") -in @("c", "C")) {
        Set-Clipboard -Value $sqlListo
        Write-Host "  Copiado otra vez: pegalo ya en el SQL Editor." -ForegroundColor Yellow
    }
    Set-Clipboard -Value " "   # que la contrasena no se quede en el portapapeles
}

# Entra con el rol y dice que puede hacer. Las consultas van en $Consultas (texto, valor SQL).
function Probar-Conexion([string]$usuario, [string]$clave) {
    # Any SIBIM jar serves: only its PostgreSQL driver is used.
    $Jar = Get-ChildItem "$Root\target" -Filter "sibim-desktop-*.jar" -ErrorAction SilentlyContinue |
        Where-Object { $_.Name -notlike "*original*" } | Sort-Object LastWriteTime -Descending |
        Select-Object -First 1 | ForEach-Object { $_.FullName }
    $JShell = @("$env:JAVA_HOME\bin\jshell.exe", "C:\Program Files\Microsoft\jdk-21.0.11.10-hotspot\bin\jshell.exe") |
        Where-Object { $_ -and (Test-Path $_) } | Select-Object -First 1
    if (-not $JShell) {
        $java = Get-Command java -ErrorAction SilentlyContinue
        if ($java) { $c = Join-Path (Split-Path $java.Source) "jshell.exe"; if (Test-Path $c) { $JShell = $c } }
    }
    if (-not $Jar -or -not $JShell) {
        Write-Host "  [AVISO] No pude comprobar la conexion (falta el jar de SIBIM en target o jshell). Corre 'mvn package' y repite." -ForegroundColor Yellow
        return $null
    }
    Write-Host ""
    Write-Host "  Comprobando la conexion como $usuario..."
    $prueba = Join-Path $env:TEMP "sibim-prueba-conexion.jsh"
    @'
var p = new java.util.Properties();
p.setProperty("user", System.getenv("SIBIM_PRUEBA_USER"));
p.setProperty("password", System.getenv("SIBIM_PRUEBA_PASS"));
p.setProperty("sslmode", "require");
p.setProperty("connectTimeout", "15");
try (var c = java.sql.DriverManager.getConnection(System.getenv("SIBIM_PRUEBA_URL"), p); var st = c.createStatement()) {
    java.util.function.Function<String, String> q = sql -> {
        try (var rs = st.executeQuery(sql)) { rs.next(); return rs.getString(1); }
        catch (Exception e) { return "ERROR " + e.getMessage(); }
    };
    System.out.println("    Entra como:                       " + q.apply("SELECT current_user"));
    System.out.println("    Bienes que ve:                    " + q.apply("SELECT count(*) FROM products"));
    System.out.println("    Puede registrar bienes:           " + q.apply("SELECT has_table_privilege(current_user, 'products', 'INSERT')"));
    System.out.println("    Puede cambiar el area de un bien: " + q.apply("SELECT has_column_privilege(current_user, 'products', 'area', 'UPDATE')"));
    System.out.println("    Puede hacer administradores:      " + q.apply("SELECT has_column_privilege(current_user, 'users', 'role', 'UPDATE')"));
    System.out.println("    Puede borrar tablas/esquema:      " + q.apply("SELECT has_schema_privilege(current_user, 'public', 'CREATE')"));
    System.out.println("    Puede publicar actualizaciones:   " + q.apply("SELECT has_table_privilege(current_user, 'actualizaciones', 'INSERT')"));
    System.out.println("    Cuentas de area creadas:          " + q.apply("SELECT count(*) FROM users WHERE cargo LIKE 'Cuenta compartida del %rea' AND activo"));
    System.out.println("    Areas sin cuenta:                 " + q.apply("SELECT count(*) FROM areas a WHERE NOT EXISTS (SELECT 1 FROM users u WHERE u.area = a.nombre AND u.activo)"));
    System.out.println("    OK");
} catch (Exception e) {
    System.out.println("    NO ENTRA: " + e.getMessage());
}
/exit
'@ | Set-Content -Path $prueba -Encoding ASCII
    try {
        $env:SIBIM_PRUEBA_URL = $DbUrl; $env:SIBIM_PRUEBA_USER = $usuario; $env:SIBIM_PRUEBA_PASS = $clave
        $salida = & $JShell --class-path $Jar $prueba 2>&1 | ForEach-Object { "$_" }
        $salida | ForEach-Object { Write-Host $_ }
        return [bool]($salida | Where-Object { $_ -match '^\s+OK\s*$' })
    } finally {
        Remove-Item Env:SIBIM_PRUEBA_PASS, Env:SIBIM_PRUEBA_USER, Env:SIBIM_PRUEBA_URL -ErrorAction SilentlyContinue
        Remove-Item $prueba -ErrorAction SilentlyContinue
    }
}

Write-Host ""
Write-Host "  SIBIM - conexion para el instalador" -ForegroundColor Cyan
Write-Host "  ===================================" -ForegroundColor Cyan
Write-Host ""

# -- Cambiar la contrasena de Patrimonio (sibim_app) ---------------------------
if ($RenovarPatrimonio) {
    if (-not (Test-Path $Patrimonio)) {
        throw "No existe packaging\conexion-patrimonio.env: primero se corre este script con -Areas."
    }
    $valores = Leer-Env $Patrimonio
    if (-not $valores["DB_USER"] -or -not $valores["DB_USER"].StartsWith("sibim_app")) {
        throw "packaging\conexion-patrimonio.env no es la conexion de Patrimonio (sibim_app)."
    }
    Write-Host "  Cambiar la contrasena de la conexion de Patrimonio (sibim_app)." -ForegroundColor Yellow
    Write-Host "  Esa contrasena va en todos los instaladores hasta la 1.0.53: cambiarla cierra esa puerta."
    Write-Host ""
    Write-Host "  Antes revisa en SIBIM: Configuracion -> Usuarios -> Equipos por cuenta." -ForegroundColor DarkGray
    Write-Host "  - Ninguna computadora debe decir 'sin dato todavia' (las que no se actualizaron" -ForegroundColor DarkGray
    Write-Host "    se quedarian sin conexion y habria que instalarles SIBIM a mano)." -ForegroundColor DarkGray
    Write-Host "  - Las de 'Con la conexion de Patrimonio' quedan como PC de area hasta que entre un" -ForegroundColor DarkGray
    Write-Host "    administrador (con 1.0.61 o mas nueva; una anterior se queda sin conexion)." -ForegroundColor DarkGray
    Write-Host ""
    $seguir = Read-Host "  Continuar? [s/N]"
    if ($seguir -notin @("s", "S")) { Write-Host "  Cancelado. No se cambio nada."; exit 0 }

    $Clave = Nueva-Clave
    Pegar-En-Supabase "ALTER ROLE sibim_app WITH LOGIN PASSWORD '$Clave';" "la contrasena nueva de sibim_app"

    # The file only changes when the new password gets in: an SQL that wasn't run leaves the
    # old one working, and the file with it.
    $entra = Probar-Conexion $valores["DB_USER"] $Clave
    if ($entra -eq $false) {
        Write-Host ""
        Write-Host "  NO entra con la contrasena nueva: se ejecuto el SQL en Supabase?" -ForegroundColor Red
        Write-Host "  packaging\conexion-patrimonio.env NO se cambio. Vuelve a correr este script." -ForegroundColor Red
        exit 1
    }
    $lineas = [IO.File]::ReadAllLines($Patrimonio, $Utf8) | ForEach-Object {
        if ($_ -match '^\s*DB_PASSWORD\s*=') { "DB_PASSWORD=$Clave" } else { $_ }
    }
    [IO.File]::WriteAllLines($Patrimonio, [string[]]$lineas, $Utf8)
    Write-Host ""
    Write-Host "  Escrito packaging\conexion-patrimonio.env con la contrasena nueva." -ForegroundColor Green
    Write-Host "  Ahora, en SIBIM de ESTA PC: Configuracion -> Conexion de esta PC -> Guardarla para las demas," -ForegroundColor Yellow
    Write-Host "  elige packaging\conexion-patrimonio.env y escribe la contrasena de cada administrador." -ForegroundColor Yellow
    Write-Host "  Cada PC de Patrimonio (1.0.61 o mas nueva) la recibe al entrar como administrador." -ForegroundColor Yellow
    exit 0
}

# -- 1. Contrasena del rol ----------------------------------------------------
$anterior = if (Test-Path $EnvFile) { Leer-Env $EnvFile } else { @{} }
if ($anterior["DB_USER"] -and $anterior["DB_USER"] -ne $DbUser) {
    # The installer is changing role. The sibim_app connection it carried is
    # what Patrimonio's PCs keep using: saved once, never overwritten.
    if ($anterior["DB_USER"].StartsWith("sibim_app") -and -not (Test-Path $Patrimonio)) {
        Copy-Item $EnvFile $Patrimonio
        Write-Host "  La conexion de Patrimonio (sibim_app) quedo en packaging\conexion-patrimonio.env." -ForegroundColor Green
        Write-Host "  En SIBIM de esta PC: Configuracion -> Conexion de esta PC -> Guardarla para las demas (sin USB)." -ForegroundColor DarkGray
    }
    $anterior.Remove("DB_PASSWORD")
}
$Clave = $anterior["DB_PASSWORD"]
if ($Clave) {
    Write-Host "  packaging\sibim.env ya tiene una contrasena para $Rol."
    $nueva = Read-Host "  Generar una NUEVA? Las PCs instaladas con la anterior dejarian de conectarse [s/N]"
    if ($nueva -in @("s", "S")) { $Clave = $null }
}
if (-not $Clave) {
    $Clave = Nueva-Clave
    Write-Host "  Contrasena nueva generada (40 caracteres, no se muestra)." -ForegroundColor Green
}

# -- Clave publica (anon) de Supabase, para fotos y la ficha del QR -------------
function Parece-Clave([string]$k) {
    return $k -match '^[A-Za-z0-9_-]{20,}\.[A-Za-z0-9_-]{20,}\.[A-Za-z0-9_-]{20,}$'
}

$Anon = $anterior["SUPABASE_ANON_KEY"]
if ($Anon -and -not (Parece-Clave $Anon)) {
    Write-Host "  La clave publica (anon) guardada no es valida; hay que pegarla de nuevo." -ForegroundColor Yellow
    $Anon = $null
} elseif ($Anon) {
    $otra = Read-Host "  Ya hay clave publica (anon) de Supabase. Cambiarla? [s/N]"
    if ($otra -in @("s", "S")) { $Anon = $null }
}
while (-not $Anon) {
    Write-Host ""
    Write-Host "  Pega la clave publica 'anon' de Supabase (para las fotos de los bienes)."
    Write-Host "  Supabase -> Project Settings -> API Keys -> Legacy -> anon public (empieza con eyJ)" -ForegroundColor DarkGray
    Write-Host "  Pegala con CLIC DERECHO. Enter vacio = sin fotos en linea (se quedan en cada PC)." -ForegroundColor DarkGray
    # The anon key is public (it ships in every installer): shown while pasted,
    # so a paste that didn't take is seen at once.
    $Anon = (Read-Host "  Clave anon") -replace '[\x00-\x20\x7F]', ''
    if (-not $Anon) { break }
    if (-not (Parece-Clave $Anon)) {
        Write-Host "  Eso no parece la clave anon (debe ser larga, con dos puntos, y empezar con eyJ). Otra vez." -ForegroundColor Red
        $Anon = $null
    }
}
if ($Anon) {
    # Una clave secreta (sb_secret_... o un JWT con role service_role) da
    # control total del proyecto a quien abra el instalador.
    $secreta = $Anon.StartsWith("sb_secret_")
    $partes = $Anon.Split(".")
    if (-not $secreta -and $partes.Length -eq 3) {
        $b64 = $partes[1].Replace("-", "+").Replace("_", "/")
        $b64 = $b64.PadRight($b64.Length + (4 - $b64.Length % 4) % 4, "=")
        $payload = [Text.Encoding]::UTF8.GetString([Convert]::FromBase64String($b64))
        $secreta = $payload -match '"role"\s*:\s*"service_role"'
        if ($payload -match '"ref"\s*:\s*"([a-z0-9]+)"' -and $Matches[1] -ne $Proyecto) {
            throw "Esa clave es de otro proyecto de Supabase ($($Matches[1])), no de $Proyecto."
        }
    }
    if ($secreta) { throw "Esa es una clave SECRETA (service_role). Usa la clave publica 'anon'. No se escribio nada." }
}

$lineaAnon = if ($Anon) { "SUPABASE_ANON_KEY=$Anon" } else { "# SUPABASE_ANON_KEY=  (falta: las fotos se quedan en cada PC)" }
$contenido = @"
# SIBIM Desktop - conexion que lleva el instalador (packaging\build-installer.ps1).
# Generado por packaging\preparar-conexion.ps1. Rol de minimo privilegio
# $Rol ($([IO.Path]::GetFileName($SqlFile))). NO subir a git ni compartir.
DB_URL=$DbUrl
DB_USER=$DbUser
DB_PASSWORD=$Clave
DB_SSL_MODE=require
# Las PCs no cambian el esquema; la PC de administracion aplica las migraciones.
DB_MIGRATE=false

# Supabase Storage (fotos de bienes y ficha del QR)
SUPABASE_URL=https://$Proyecto.supabase.co
$lineaAnon
"@
[IO.File]::WriteAllText($EnvFile, $contenido, $Utf8)
Write-Host "  Escrito packaging\sibim.env" -ForegroundColor Green

# -- 2. Crear o actualizar el rol en Supabase ----------------------------------
$sql = [IO.File]::ReadAllText($SqlFile, $Utf8)
$marca = "clave TEXT := 'CAMBIA-ESTA-CONTRASENA';"
if (-not $sql.Contains($marca)) { throw "No encontre la linea de la contrasena en $([IO.Path]::GetFileName($SqlFile))" }
$sqlListo = $sql.Replace($marca, "clave TEXT := '$Clave';")
if ($Areas) {
    # 11-dic-2026: the same paste fixes Storage, which refused the facturas in PDF (1.0.50).
    $sqlListo += "`n`n" + [IO.File]::ReadAllText("$Root\scripts\sql\storage_fotos.sql", $Utf8)
}
Pegar-En-Supabase $sqlListo "el rol $Rol"

# -- 3. Comprobar la conexion con el rol ---------------------------------------
$entra = Probar-Conexion $DbUser $Clave
Write-Host ""
if ($Areas) {
    Write-Host "  Esperado: entra como sibim_areas, registrar bienes = t (las secretarias, desde 1.0.48)," -ForegroundColor DarkGray
    Write-Host "  cambiar el area = f, hacer administradores = f, borrar tablas = f, publicar = f." -ForegroundColor DarkGray
} else {
    Write-Host "  Esperado: entra como sibim_app, registrar bienes = t, borrar tablas = f, publicar = f." -ForegroundColor DarkGray
}
Write-Host "  Si 'Areas sin cuenta' no es 0: entra como administrador -> Configuracion -> Usuarios ->" -ForegroundColor DarkGray
Write-Host "  'Cuentas por area' (crea las que falten y genera el PDF con las contrasenas)." -ForegroundColor DarkGray
if ($entra -ne $true) {
    # An installer whose password doesn't get in would leave every PC that installs it without connection.
    Write-Host ""
    Write-Host "  No se pudo comprobar que entra: se ejecuto el SQL en Supabase?" -ForegroundColor Red
    Write-Host "  El instalador NO se genera. Corre este script otra vez (responde N a 'Generar una NUEVA')." -ForegroundColor Red
    exit 1
}

# -- 4. Instalador -------------------------------------------------------------
Write-Host ""
$generar = Read-Host "  Generar el instalador ahora? [S/n]"
if ($generar -notin @("n", "N")) {
    & "$PSScriptRoot\build-installer.ps1" -Type exe -SkipTests
}
