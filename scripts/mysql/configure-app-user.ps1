$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot 'common.ps1')

$context = Get-MySqlContext
if (-not (Test-MySqlPidFile -Context $context)) {
    throw 'MySQL is not running. Run scripts/mysql/start.ps1 first.'
}
$user = $context.AppUser.Replace("'", "''")
$password = $context.AppPassword.Replace("'", "''")
$database = $context.Database.Replace('`', '``')
$hosts = @('127.0.0.1', 'localhost')

$statements = @()
foreach ($accountHost in $hosts) {
    $statements += "CREATE USER IF NOT EXISTS '$user'@'$accountHost' IDENTIFIED BY '$password';"
    $statements += "ALTER USER '$user'@'$accountHost' IDENTIFIED BY '$password';"
    $statements += "GRANT SELECT, INSERT, UPDATE, DELETE, EXECUTE ON ``$database``.* TO '$user'@'$accountHost';"
}
$sql = $statements -join ' '

$previousPassword = $env:MYSQL_PWD
try {
    $env:MYSQL_PWD = $context.RootPassword
    $mysqlArgs = @(
        '--protocol=TCP',
        '--host=127.0.0.1',
        "--port=$($context.Port)",
        '--user=root',
        '--default-character-set=utf8mb4',
        "--execute=$sql"
    )
    & $context.MysqlExe @mysqlArgs
    if ($LASTEXITCODE -ne 0) {
        throw 'Failed to configure the application database user.'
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

Write-Host "Application user '$($context.AppUser)' is ready for database '$($context.Database)'."
