param(
    [switch]$Restart,
    [string]$BindAddress = "192.168.0.151",
    [int]$Port = 8084,
    [string]$EurekaServerUrl = "http://192.168.0.152:8761/eureka/",
    [string]$EurekaInstanceIp = "192.168.0.151",
    [string]$EurekaInstanceHostname = "192.168.0.151",
    [string]$MongoContainer = "mongodb-maintenance",
    [string]$MongoDatabase = "maintenance_db",
    [string]$MongoAuthSource = "admin",
    [string]$AuthMode = "proxy"
)

$ErrorActionPreference = "Stop"
$ServiceDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$Mvnw = Join-Path $ServiceDir "..\vehicle-service\mvnw.cmd"

if (-not (Test-Path $Mvnw)) {
    throw "Maven wrapper introuvable : $Mvnw"
}

# Charge optionnellement les cles d'un fichier .env.local ignore par Git (sans jamais les afficher)
$EnvLocal = Join-Path $ServiceDir ".env.local"
if (Test-Path $EnvLocal) {
    Get-Content $EnvLocal | ForEach-Object {
        $line = $_.Trim()
        if ($line -and -not $line.StartsWith("#")) {
            $idx = $line.IndexOf("=")
            if ($idx -gt 0) {
                $key = $line.Substring(0, $idx).Trim()
                $val = $line.Substring($idx + 1).Trim()
                if (-not [Environment]::GetEnvironmentVariable($key, "Process")) {
                    [Environment]::SetEnvironmentVariable($key, $val, "Process")
                }
            }
        }
    }
}

# 1. Configuration reseau, Eureka et mode auth
$env:SERVER_ADDRESS = $BindAddress
$env:SERVER_PORT = "$Port"
$env:MAINTENANCE_AUTH_MODE = $AuthMode
$env:EUREKA_SERVER_URL = $EurekaServerUrl
$env:EUREKA_INSTANCE_IP = $EurekaInstanceIp
$env:EUREKA_INSTANCE_HOSTNAME = $EurekaInstanceHostname

# 2. Resolution securisee de MONGODB_URI en memoire uniquement (sans afficher le mot de passe)
if ([string]::IsNullOrWhiteSpace($env:MONGODB_URI) -or $env:MONGODB_URI -notmatch '^mongodb(\+srv)?://[^/@\s]+:[^/@\s]+@') {
    if (-not [string]::IsNullOrWhiteSpace($env:MONGODB_URI)) {
        Write-Host "[WARN] MONGODB_URI existant sans identifiants ignore."
        Remove-Item Env:MONGODB_URI -ErrorAction SilentlyContinue
    }
    try {
        $mongoUser = (wsl docker exec $MongoContainer printenv MONGO_INITDB_ROOT_USERNAME 2>$null | Select-Object -First 1)
        $mongoPass = (wsl docker exec $MongoContainer printenv MONGO_INITDB_ROOT_PASSWORD 2>$null | Select-Object -First 1)
        if (-not [string]::IsNullOrWhiteSpace($mongoUser) -and -not [string]::IsNullOrWhiteSpace($mongoPass)) {
            $u = [Uri]::EscapeDataString($mongoUser.Trim())
            $p = [Uri]::EscapeDataString($mongoPass.Trim())
            $env:MONGODB_URI = "mongodb://${u}:${p}@localhost:27017/${MongoDatabase}?authSource=${MongoAuthSource}"
            Write-Host "[OK] MONGODB_URI charge en memoire depuis le conteneur $MongoContainer (base=$MongoDatabase, authSource=$MongoAuthSource)."
        }
    } catch {
        # Fallback interactif ci-dessous
    }
}

if ([string]::IsNullOrWhiteSpace($env:MONGODB_URI)) {
    $secMongo = Read-Host "Colle MONGODB_URI (ex: mongodb://user:pass@localhost:27017/maintenance_db?authSource=admin)" -AsSecureString
    $env:MONGODB_URI = [System.Net.NetworkCredential]::new("", $secMongo).Password
}

if ([string]::IsNullOrWhiteSpace($env:MONGODB_URI)) {
    throw "MONGODB_URI est requis pour se connecter a MongoDB authentifie."
}

# 3. Verification / saisie securisee de MAINTENANCE_PROXY_SECRET en mode proxy (sans jamais l'afficher)
if ($env:MAINTENANCE_AUTH_MODE -eq "proxy") {
    if ([string]::IsNullOrWhiteSpace($env:MAINTENANCE_PROXY_SECRET)) {
        $secProxy = Read-Host "Colle MAINTENANCE_PROXY_SECRET (meme valeur que la Gateway de Saif)" -AsSecureString
        $env:MAINTENANCE_PROXY_SECRET = [System.Net.NetworkCredential]::new("", $secProxy).Password
    }
    if ([string]::IsNullOrWhiteSpace($env:MAINTENANCE_PROXY_SECRET) -or $env:MAINTENANCE_PROXY_SECRET.Length -lt 32) {
        throw "MAINTENANCE_PROXY_SECRET est absent ou inferieur a 32 caracteres."
    }
    Write-Host "[OK] MAINTENANCE_PROXY_SECRET charge (longueur=$($env:MAINTENANCE_PROXY_SECRET.Length))."
}

# 4. Verifier le port cible
$listening = Get-NetTCPConnection -LocalPort $Port -State Listen -ErrorAction SilentlyContinue |
    Select-Object -ExpandProperty OwningProcess -Unique
if ($listening) {
    if ($Restart) {
        foreach ($procId in $listening) {
            Write-Host "[INFO] Arret du processus existant PID=$procId sur le port $Port..."
            Stop-Process -Id $procId -Force -ErrorAction SilentlyContinue
        }
        Start-Sleep -Seconds 2
    } else {
        throw "Le port $Port est deja utilise par le(s) PID $($listening -join ', '). Relance avec -Restart pour arreter l'ancienne instance."
    }
}

Write-Host "[INFO] Demarrage de maintenance-service sur ${BindAddress}:${Port} (mode=$($env:MAINTENANCE_AUTH_MODE), Eureka=$EurekaServerUrl)"
Push-Location $ServiceDir
try {
    & $Mvnw spring-boot:run
} finally {
    Pop-Location
}
