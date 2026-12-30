param([ValidateSet('start','stop','status','test')][string]$Action='status')
$ErrorActionPreference='Stop'
Push-Location (Join-Path $PSScriptRoot '../..')
try {
    & wsl.exe -d Ubuntu -- python3 -B infra/rabbitmq/lab.py $Action
    if ($LASTEXITCODE -ne 0) { throw "RabbitMQ $Action failed" }
    if ($Action -eq 'start') {
        # Keep WSL alive until this container exits. No scheduled task or Windows service.
        $existing = Get-CimInstance Win32_Process -Filter "Name='wsl.exe'" |
            Where-Object { $_.CommandLine -like '*docker wait drivehub-lab-rabbit-1*' }
        if (!$existing) {
            Start-Process -FilePath wsl.exe -ArgumentList '-d Ubuntu -- docker wait drivehub-lab-rabbit-1' -WindowStyle Hidden
        }
    }
} finally {
    Pop-Location
}
