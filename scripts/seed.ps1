$ErrorActionPreference = "Stop"

$ContainerPg = if ($env:POSTGRES_CONTAINER) { $env:POSTGRES_CONTAINER } else { "gigstub-postgres" }
$DbUser = if ($env:POSTGRES_USER) { $env:POSTGRES_USER } else { "gigstub" }
$DbName = if ($env:POSTGRES_DB) { $env:POSTGRES_DB } else { "gigstub" }

Write-Host "Checking PostgreSQL container ($ContainerPg)..."
for ($i = 0; $i -lt 30; $i++) {
    docker exec $ContainerPg pg_isready -U $DbUser -d $DbName 2>$null | Out-Null
    if ($LASTEXITCODE -eq 0) { break }
    Start-Sleep -Seconds 2
}

$EventCount = (docker exec $ContainerPg psql -U $DbUser -d $DbName -tAc "SELECT COUNT(*) FROM events;" 2>$null).Trim()
Write-Host "Seeded events in database: $EventCount"

if ([int]$EventCount -lt 10) {
    Write-Host "Applying V2__seed_data.sql..."
    Get-Content "backend\src\main\resources\db\migration\V2__seed_data.sql" -Raw | docker exec -i $ContainerPg psql -U $DbUser -d $DbName
}

Write-Host "GigStub database ready."
