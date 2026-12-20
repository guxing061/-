$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot 'common.ps1')

$context = Get-MySqlContext
$started = Start-MySqlInstance -Context $context
if ($started) {
    Write-Host "MySQL started on 127.0.0.1:$($context.Port)."
}
else {
    Write-Host "MySQL is already running on 127.0.0.1:$($context.Port)."
}
