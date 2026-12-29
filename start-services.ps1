#!/usr/bin/env pwsh
# Script de démarrage global pour Frontend + Reclamation Service

param(
    [switch]$Stop,
    [switch]$Restart,
    [switch]$Logs
)

$ErrorActionPreference = "Stop"

function Write-Header {
    param([string]$Text)
    Write-Host "`n╔══════════════════════════════════════════════════════════════╗" -ForegroundColor Cyan
    Write-Host "║  $Text" -ForegroundColor Cyan
    Write-Host "╚══════════════════════════════════════════════════════════════╝`n" -ForegroundColor Cyan
}

function Test-Service {
    param(
        [string]$Name,
        [string]$Url,
        [int]$Timeout = 3
    )
    
    try {
        $response = Invoke-WebRequest -Uri $Url -UseBasicParsing -TimeoutSec $Timeout -ErrorAction Stop
        Write-Host "   ✅ $Name : OPÉRATIONNEL" -ForegroundColor Green
        return $true
    } catch {
        Write-Host "   ⏳ $Name : En cours de démarrage..." -ForegroundColor Yellow
        return $false
    }
}

# Arrêt des services
if ($Stop) {
    Write-Header "ARRÊT DES SERVICES"
    
    Write-Host "Arrêt du backend..." -ForegroundColor Yellow
    Push-Location services/reclamation-service
    docker compose -f docker-compose.full.yml down
    Pop-Location
    
    Write-Host "`n✅ Services arrêtés!" -ForegroundColor Green
    Write-Host "Note: Fermer manuellement la fenêtre PowerShell du frontend si elle est ouverte.`n" -ForegroundColor Gray
    exit 0
}

# Logs des services
if ($Logs) {
    Write-Header "LOGS DES SERVICES"
    
    Push-Location services/reclamation-service
    docker compose -f docker-compose.full.yml logs -f
    Pop-Location
    
    exit 0
}

# Redémarrage
if ($Restart) {
    Write-Header "REDÉMARRAGE DES SERVICES"
    
    Write-Host "Arrêt du backend..." -ForegroundColor Yellow
    Push-Location services/reclamation-service
    docker compose -f docker-compose.full.yml down
    Pop-Location
    
    Start-Sleep -Seconds 2
}

# Démarrage normal
Write-Header "DÉMARRAGE - FRONTEND + RECLAMATION SERVICE"

# 1. Démarrer le backend (reclamation-service)
Write-Host "1️⃣  Démarrage du Reclamation Service (Backend)..." -ForegroundColor Cyan
Write-Host "   📦 MongoDB + Express API" -ForegroundColor Gray
Write-Host "   📍 Port: 3005`n" -ForegroundColor Gray

Push-Location services/reclamation-service
docker compose -f docker-compose.full.yml up -d --build
Pop-Location

Write-Host "   ✓ Conteneurs Docker lancés`n" -ForegroundColor Green

# 2. Démarrer le frontend
Write-Host "2️⃣  Démarrage du Frontend (React + Vite)..." -ForegroundColor Cyan
Write-Host "   ⚛️  React + TypeScript" -ForegroundColor Gray
Write-Host "   📍 Port: 3000`n" -ForegroundColor Gray

Push-Location front
Start-Process powershell -ArgumentList "-NoExit", "-Command", "npm run dev" -WindowStyle Normal
Pop-Location

Write-Host "   ✓ Frontend lancé dans une nouvelle fenêtre`n" -ForegroundColor Green

# 3. Attendre le démarrage
Write-Host "3️⃣  Vérification des services..." -ForegroundColor Cyan
Write-Host "   ⏳ Attente du démarrage (20 secondes)...`n" -ForegroundColor Gray

Start-Sleep -Seconds 20

# 4. Test des services
Write-Header "VÉRIFICATION DES SERVICES"

$backendOK = Test-Service -Name "Backend (3005)" -Url "http://localhost:3005/health"
$frontendOK = Test-Service -Name "Frontend (3000)" -Url "http://localhost:3000"

Write-Host ""

# 5. Afficher les conteneurs Docker
Write-Host "🐳 Conteneurs Docker:" -ForegroundColor Cyan
docker ps --filter "name=reclamation" --format "   • {{.Names}}: {{.Status}}"

# 6. Résumé
Write-Header "RÉSUMÉ"

if ($backendOK -and $frontendOK) {
    Write-Host "✅ Tous les services sont opérationnels!`n" -ForegroundColor Green
} elseif ($backendOK -or $frontendOK) {
    Write-Host "⚠️  Services en cours de démarrage..." -ForegroundColor Yellow
    Write-Host "   Attendre 30-60 secondes supplémentaires`n" -ForegroundColor Gray
} else {
    Write-Host "⏳ Démarrage en cours..." -ForegroundColor Yellow
    Write-Host "   Vérifier dans 1-2 minutes`n" -ForegroundColor Gray
}

Write-Host "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━" -ForegroundColor Gray
Write-Host "📱 URLS D'ACCÈS" -ForegroundColor Cyan
Write-Host "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━" -ForegroundColor Gray
Write-Host ""
Write-Host "  🌐 Frontend BMW DriveHub" -ForegroundColor White
Write-Host "     http://localhost:3000" -ForegroundColor Cyan
Write-Host ""
Write-Host "  🔧 API Réclamations" -ForegroundColor White
Write-Host "     http://localhost:3005/api/reclamations" -ForegroundColor Cyan
Write-Host ""
Write-Host "  📚 Documentation Swagger" -ForegroundColor White
Write-Host "     http://localhost:3005/api-docs" -ForegroundColor Cyan
Write-Host ""
Write-Host "  ❤️  Health Check" -ForegroundColor White
Write-Host "     http://localhost:3005/health" -ForegroundColor Cyan
Write-Host ""

Write-Host "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━" -ForegroundColor Gray
Write-Host "💡 COMMANDES UTILES" -ForegroundColor Cyan
Write-Host "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━" -ForegroundColor Gray
Write-Host ""
Write-Host "  Arrêter les services:" -ForegroundColor White
Write-Host "    .\start-services.ps1 -Stop" -ForegroundColor Gray
Write-Host ""
Write-Host "  Redémarrer les services:" -ForegroundColor White
Write-Host "    .\start-services.ps1 -Restart" -ForegroundColor Gray
Write-Host ""
Write-Host "  Voir les logs:" -ForegroundColor White
Write-Host "    .\start-services.ps1 -Logs" -ForegroundColor Gray
Write-Host ""
Write-Host "  Logs Docker en temps réel:" -ForegroundColor White
Write-Host "    cd services/reclamation-service" -ForegroundColor Gray
Write-Host "    docker compose -f docker-compose.full.yml logs -f" -ForegroundColor Gray
Write-Host ""
