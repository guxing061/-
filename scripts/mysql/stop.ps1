$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot 'common.ps1')

$context = Get-MySqlContext
$stopped = Stop-MySqlInstance -Context $context
if ($stopped) {
    Write-Host 'MySQL stopped.'
}
else {
    Write-Host 'MySQL is not running.'
}
