param(
    [switch]$Force
)

$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot 'common.ps1')

$context = Get-MySqlContext
$baselineDirectory = Join-Path $context.ProjectRoot 'db\baseline'
$baselineFile = Join-Path $baselineDirectory 'shop_db.sql'
if (-not (Test-Path -LiteralPath $baselineFile)) {
    throw "Baseline file not found: $baselineFile"
}
if (-not (Test-MySqlPidFile -Context $context)) {
    throw 'MySQL is not running. Run scripts/mysql/start.ps1 first.'
}
if ($context.Database -ne 'shopping_system') {
    throw "The original baseline creates a fixed database named 'shopping_system'. Set MYSQL_DATABASE=shopping_system in .env."
}
if (-not $Force) {
    Write-Host "This will DROP database '$($context.Database)' and reload db/baseline/shop_db.sql."
    $answer = Read-Host 'Type YES to continue'
    if ($answer -ne 'YES') {
        Write-Host 'Cancelled.'
        return
    }
}

$previousPassword = $env:MYSQL_PWD
try {
    $env:MYSQL_PWD = $context.RootPassword
    Push-Location -LiteralPath $baselineDirectory
    try {
        $mysqlArgs = @(
            '--protocol=TCP',
            '--host=127.0.0.1',
            "--port=$($context.Port)",
            '--user=root',
            '--default-character-set=utf8mb4',
            '--execute=source shop_db.sql'
        )
        & $context.MysqlExe @mysqlArgs
        if ($LASTEXITCODE -ne 0) {
            throw 'Loading db/baseline/shop_db.sql failed.'
        }
    }
    finally {
        Pop-Location
    }
}
finally {
    if ($null -eq $previousPassword) {
        Remove-Item Env:MYSQL_PWD -ErrorAction SilentlyContinue
    }
    else {
        $env:MYSQL_PWD = $previousPassword
    }
}

Write-Host 'Baseline loaded.'
