Set-StrictMode -Version Latest

function Read-DotEnvFile {
    param([Parameter(Mandatory = $true)][string]$Path)

    $values = @{}
    if (-not (Test-Path -LiteralPath $Path)) {
        return $values
    }

    foreach ($line in (Get-Content -LiteralPath $Path -Encoding UTF8)) {
        $trimmed = $line.Trim()
        if ([string]::IsNullOrWhiteSpace($trimmed) -or $trimmed.StartsWith('#')) {
            continue
        }
        $separator = $trimmed.IndexOf('=')
        if ($separator -lt 1) {
            continue
        }
        $key = $trimmed.Substring(0, $separator).Trim()
        $value = $trimmed.Substring($separator + 1).Trim()
        if ($value.Length -ge 2) {
            $first = $value.Substring(0, 1)
            $last = $value.Substring($value.Length - 1, 1)
            if (($first -eq '"' -and $last -eq '"') -or ($first -eq "'" -and $last -eq "'")) {
                $value = $value.Substring(1, $value.Length - 2)
            }
        }
        $values[$key] = $value
    }

    return $values
}

function Get-MySqlContext {
    $projectRoot = (Resolve-Path -LiteralPath (Join-Path $PSScriptRoot '..\..')).Path
    $envFile = Join-Path $projectRoot '.env'
    $values = Read-DotEnvFile -Path $envFile
    $defaults = @{
        MYSQL_PORT          = '3307'
        MYSQL_ROOT_PASSWORD = 'change-me-root-password'
        MYSQL_APP_USER      = 'shop_app'
        MYSQL_APP_PASSWORD  = 'change-me-app-password'
        MYSQL_DATABASE      = 'shopping_system'
        MYSQL_DIST_DIR      = '.tools/mysql-8.0.45-winx64'
    }
    foreach ($name in $defaults.Keys) {
        if (-not $values.ContainsKey($name)) {
            $values[$name] = $defaults[$name]
        }
    }

    $distDir = [string]$values['MYSQL_DIST_DIR']
    if (-not [System.IO.Path]::IsPathRooted($distDir)) {
        $distDir = Join-Path $projectRoot $distDir
    }
    $varRoot = Join-Path $projectRoot 'var\mysql'
    $runDir = Join-Path $varRoot 'run'
    $logDir = Join-Path $varRoot 'log'
    $dataDir = Join-Path $varRoot 'data'
    $flywayDir = Join-Path $projectRoot '.tools\flyway-11.8.2'
    $migrationsDir = Join-Path $projectRoot 'db\migrations'

    return [pscustomobject]@{
        ProjectRoot      = $projectRoot
        EnvFile          = $envFile
        Port             = [int]$values['MYSQL_PORT']
        Database         = [string]$values['MYSQL_DATABASE']
        RootPassword     = [string]$values['MYSQL_ROOT_PASSWORD']
        AppUser          = [string]$values['MYSQL_APP_USER']
        AppPassword      = [string]$values['MYSQL_APP_PASSWORD']
        DistDir          = $distDir
        MysqldExe        = Join-Path $distDir 'bin\mysqld.exe'
        MysqlExe         = Join-Path $distDir 'bin\mysql.exe'
        MysqlAdminExe    = Join-Path $distDir 'bin\mysqladmin.exe'
        VarRoot          = $varRoot
        DataDir          = $dataDir
        RunDir           = $runDir
        LogDir           = $logDir
        IniFile          = Join-Path $varRoot 'my.ini'
        PidFile          = Join-Path $runDir 'mysqld.pid'
        ErrorLog         = Join-Path $logDir 'mysqld.err'
        FlywayDir        = $flywayDir
        FlywayCmd        = Join-Path $flywayDir 'flyway.cmd'
        MigrationsDir    = $migrationsDir
    }
}

function Test-TcpEndpoint {
    param(
        [Parameter(Mandatory = $true)][string]$Address,
        [Parameter(Mandatory = $true)][int]$Port,
        [int]$TimeoutMilliseconds = 1000
    )

    $client = New-Object System.Net.Sockets.TcpClient
    try {
        $async = $client.BeginConnect($Address, $Port, $null, $null)
        if (-not $async.AsyncWaitHandle.WaitOne($TimeoutMilliseconds)) {
            return $false
        }
        $client.EndConnect($async)
        return $true
    }
    catch {
        return $false
    }
    finally {
        $client.Close()
    }
}

function Test-MySqlPidFile {
    param([Parameter(Mandatory = $true)]$Context)

    if (-not (Test-Path -LiteralPath $Context.PidFile)) {
        return $false
    }
    $pidText = (Get-Content -LiteralPath $Context.PidFile -Raw -ErrorAction SilentlyContinue).Trim()
    if ($pidText -notmatch '^\d+$') {
        return $false
    }
    $serverProcess = Get-Process -Id ([int]$pidText) -ErrorAction SilentlyContinue
    if ($null -eq $serverProcess) {
        return $false
    }
    return ($serverProcess.ProcessName -eq 'mysqld')
}

function Start-MySqlInstance {
    param(
        [Parameter(Mandatory = $true)]$Context,
        [int]$TimeoutSeconds = 60
    )

    if (Test-MySqlPidFile -Context $Context) {
        return $false
    }
    if (-not (Test-Path -LiteralPath $Context.MysqldExe)) {
        throw "MySQL binaries not found at $($Context.DistDir). Extract MySQL 8.0.45 there first."
    }
    if (-not (Test-Path -LiteralPath $Context.IniFile)) {
        throw "MySQL is not initialized. Run scripts/mysql/init.ps1 first."
    }
    if (Test-TcpEndpoint -Address '127.0.0.1' -Port $Context.Port) {
        throw "Port $($Context.Port) is already in use by another process."
    }

    New-Item -ItemType Directory -Force -Path $Context.RunDir, $Context.LogDir | Out-Null
    $iniArgument = '--defaults-file="' + $Context.IniFile + '"'
    Start-Process -FilePath $Context.MysqldExe -ArgumentList $iniArgument -WorkingDirectory $Context.DistDir -WindowStyle Hidden | Out-Null

    $deadline = (Get-Date).AddSeconds($TimeoutSeconds)
    while ((Get-Date) -lt $deadline) {
        if ((Test-TcpEndpoint -Address '127.0.0.1' -Port $Context.Port) -and (Test-MySqlPidFile -Context $Context)) {
            return $true
        }
        Start-Sleep -Milliseconds 500
    }

    if (Test-Path -LiteralPath $Context.ErrorLog) {
        Write-Host '--- last lines of mysqld.err ---'
        Get-Content -LiteralPath $Context.ErrorLog -Tail 30
    }
    throw "MySQL did not become ready on port $($Context.Port) within $TimeoutSeconds seconds."
}

function Stop-MySqlInstance {
    param(
        [Parameter(Mandatory = $true)]$Context,
        [int]$TimeoutSeconds = 30
    )

    if (-not (Test-MySqlPidFile -Context $Context)) {
        return $false
    }

    $previousPassword = $env:MYSQL_PWD
    try {
        $env:MYSQL_PWD = $Context.RootPassword
        $shutdownArgs = @(
            '--protocol=TCP',
            '--host=127.0.0.1',
            "--port=$($Context.Port)",
            '--user=root',
            'shutdown'
        )
        & $Context.MysqlAdminExe @shutdownArgs | Out-Null
        if ($LASTEXITCODE -ne 0) {
            throw 'mysqladmin shutdown failed. Check the root password in .env.'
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

    $deadline = (Get-Date).AddSeconds($TimeoutSeconds)
    while ((Get-Date) -lt $deadline) {
        if (-not (Test-MySqlPidFile -Context $Context)) {
            return $true
        }
        Start-Sleep -Milliseconds 500
    }
    throw "MySQL did not stop within $TimeoutSeconds seconds."
}
