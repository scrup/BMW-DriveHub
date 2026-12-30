#!/usr/bin/env pwsh
# Script de test pour vérifier que le reclamation-service fonctionne correctement

param(
    [string]$BaseUrl = "http://localhost:3005",
    [switch]$Verbose
)

$ErrorActionPreference = "Stop"

Write-Host "`n╔═══════════════════════════════════════════════════════════╗" -ForegroundColor Cyan
Write-Host "║     TEST RECLAMATION-SERVICE                               ║" -ForegroundColor Cyan
Write-Host "╚═══════════════════════════════════════════════════════════╝`n" -ForegroundColor Cyan

$allPassed = $true

function Test-Endpoint {
    param(
        [string]$Name,
        [string]$Url,
        [string]$Method = "GET",
        [int]$ExpectedStatus = 200
    )
    
    Write-Host "Testing $Name... " -NoNewline
    
    try {
        $response = Invoke-WebRequest -Uri $Url -Method $Method -UseBasicParsing -TimeoutSec 5
        
        if ($response.StatusCode -eq $ExpectedStatus) {
            Write-Host "✓ OK" -ForegroundColor Green
            if ($Verbose) {
                Write-Host "  Status: $($response.StatusCode)" -ForegroundColor Gray
                Write-Host "  Content-Type: $($response.Headers['Content-Type'])" -ForegroundColor Gray
            }
            return $true
        } else {
            Write-Host "✗ FAIL (Status: $($response.StatusCode), Expected: $ExpectedStatus)" -ForegroundColor Red
            return $false
        }
    } catch {
        Write-Host "✗ FAIL" -ForegroundColor Red
        Write-Host "  Error: $($_.Exception.Message)" -ForegroundColor Red
        return $false
    }
}

# Test 1: Health Check
Write-Host "`n[1/4] Health Check" -ForegroundColor Yellow
$test1 = Test-Endpoint -Name "GET /health" -Url "$BaseUrl/health"
$allPassed = $allPassed -and $test1

# Test 2: API Documentation
Write-Host "`n[2/4] API Documentation" -ForegroundColor Yellow
$test2 = Test-Endpoint -Name "GET /api-docs" -Url "$BaseUrl/api-docs/"
$allPassed = $allPassed -and $test2

# Test 3: Réclamations Endpoint (should return 401 without auth)
Write-Host "`n[3/4] Réclamations Endpoint (sans auth)" -ForegroundColor Yellow
Write-Host "Testing GET /api/reclamations... " -NoNewline
try {
    $response = Invoke-WebRequest -Uri "$BaseUrl/api/reclamations" -UseBasicParsing -TimeoutSec 5
    Write-Host "✗ FAIL (Expected 401, got $($response.StatusCode))" -ForegroundColor Red
    $test3 = $false
} catch {
    if ($_.Exception.Response.StatusCode -eq 401) {
        Write-Host "✓ OK (401 Unauthorized as expected)" -ForegroundColor Green
        $test3 = $true
    } else {
        Write-Host "✗ FAIL (Unexpected error: $($_.Exception.Message))" -ForegroundColor Red
        $test3 = $false
    }
}
$allPassed = $allPassed -and $test3

# Test 4: Docker Containers
Write-Host "`n[4/4] Docker Containers" -ForegroundColor Yellow
Write-Host "Checking containers... " -NoNewline
$containers = docker ps --filter "name=reclamation" --format "{{.Names}}" 2>$null
if ($containers) {
    Write-Host "✓ OK" -ForegroundColor Green
    if ($Verbose) {
        foreach ($container in $containers) {
            Write-Host "  - $container" -ForegroundColor Gray
        }
    }
    $test4 = $true
} else {
    Write-Host "⚠ WARNING (No containers running)" -ForegroundColor Yellow
    $test4 = $false
}

# Résumé
Write-Host "`n╔═══════════════════════════════════════════════════════════╗" -ForegroundColor Cyan
Write-Host "║     RÉSUMÉ DES TESTS                                       ║" -ForegroundColor Cyan
Write-Host "╚═══════════════════════════════════════════════════════════╝`n" -ForegroundColor Cyan

Write-Host "Health Check:         " -NoNewline
Write-Host $(if ($test1) { "✓ PASS" } else { "✗ FAIL" }) -ForegroundColor $(if ($test1) { "Green" } else { "Red" })

Write-Host "API Documentation:    " -NoNewline
Write-Host $(if ($test2) { "✓ PASS" } else { "✗ FAIL" }) -ForegroundColor $(if ($test2) { "Green" } else { "Red" })

Write-Host "Authentication:       " -NoNewline
Write-Host $(if ($test3) { "✓ PASS" } else { "✗ FAIL" }) -ForegroundColor $(if ($test3) { "Green" } else { "Red" })

Write-Host "Docker Containers:    " -NoNewline
Write-Host $(if ($test4) { "✓ PASS" } else { "⚠ WARN" }) -ForegroundColor $(if ($test4) { "Green" } else { "Yellow" })

Write-Host ""
if ($allPassed) {
    Write-Host "✅ Tous les tests essentiels sont passés!" -ForegroundColor Green
    exit 0
} else {
    Write-Host "⚠️  Certains tests ont échoué. Voir les détails ci-dessus." -ForegroundColor Yellow
    exit 1
}
