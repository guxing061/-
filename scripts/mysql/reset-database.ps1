param(
    [switch]$Force
)

$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot 'common.ps1')

$context = Get-MySqlContext
if (-not (Test-MySqlPidFile -Context $context)) {
    throw 'MySQL is not running. Run scripts/mysql/start.ps1 first.'
}
if (-not $Force) {
    Write-Host "This will DROP database '$($context.Database)', reload the original baseline, and apply all migrations."
    $answer = Read-Host 'Type YES to continue'
    if ($answer -ne 'YES') {
        Write-Host 'Cancelled.'
        return
    }
}

& (Join-Path $PSScriptRoot 'load-baseline.ps1') -Force
& (Join-Path $PSScriptRoot 'migrate.ps1')
Write-Host 'Database reset to baseline plus all migrations.'
