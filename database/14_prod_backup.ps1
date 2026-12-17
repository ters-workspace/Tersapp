# Tears – 14: full logical backup of Railway Production right before the migrations (reads only).
# Run: railway run --service MySQL -- powershell -NoProfile -File database\14_prod_backup.ps1
# Client: Docker mysql:9.7.4 (same version as the server). Credentials come from the Railway-injected variables and are
# passed to the container through the environment only (never on a command line, never printed).
# Output: %USERPROFILE%\TearsSecure\backups\<timestamp>\ (outside the project and OneDrive, ACL = current user only).
$ErrorActionPreference = 'Stop'
$h = $env:RAILWAY_TCP_PROXY_DOMAIN; $port = $env:RAILWAY_TCP_PROXY_PORT; $db = $env:MYSQLDATABASE
$user = $env:MYSQLUSER; $pw = $env:MYSQLPASSWORD
if (-not ($h -and $port -and $db -and $user -and $pw)) { Write-Host 'STOPPED: Railway variables missing'; exit 1 }
$image = 'mysql:9.7.4'
$root = Join-Path $env:USERPROFILE 'TearsSecure'
$stamp = Get-Date -Format 'yyyyMMdd-HHmmss'
$dir = Join-Path $root "backups\$stamp"
New-Item -ItemType Directory -Force $dir | Out-Null

function Hide([string]$t) { foreach ($v in @($pw, $h)) { if ($v) { $t = $t.Replace($v, '<redacted>') } }; $t }
# docker run with stdout copied byte-for-byte to a file (or captured as UTF-8 text)
function Docker([string[]]$toolArgs, [string]$stdin, [string]$outFile) {
    $psi = New-Object System.Diagnostics.ProcessStartInfo
    $psi.FileName = 'docker'
    $all = @('run', '--rm', '-i', '-e', 'MYSQL_PWD', $image) + $toolArgs
    $psi.Arguments = ($all | ForEach-Object { if ($_ -match '[\s"]') { '"' + $_.Replace('"', '\"') + '"' } else { $_ } }) -join ' '
    $psi.UseShellExecute = $false; $psi.CreateNoWindow = $true
    $psi.RedirectStandardInput = $true; $psi.RedirectStandardOutput = $true; $psi.RedirectStandardError = $true
    $psi.EnvironmentVariables['MYSQL_PWD'] = $pw
    $p = [Diagnostics.Process]::Start($psi)
    $err = $p.StandardError.ReadToEndAsync()
    if ($stdin) { $p.StandardInput.Write($stdin) }
    $p.StandardInput.Close()
    if ($outFile) {
        $fs = [IO.File]::Create($outFile); try { $p.StandardOutput.BaseStream.CopyTo($fs) } finally { $fs.Close() }
        $text = $null
    } else {
        $ms = New-Object IO.MemoryStream; $p.StandardOutput.BaseStream.CopyTo($ms); $text = [Text.Encoding]::UTF8.GetString($ms.ToArray())
    }
    $p.WaitForExit()
    [pscustomobject]@{ Exit = $p.ExitCode; Out = $text; Err = (Hide $err.Result) }
}
$conn = @("--host=$h", "--port=$port", "--user=$user", '--protocol=TCP', '--ssl-mode=REQUIRED', '--default-character-set=utf8mb4')
$mysqlArgs = @('mysql', '--no-defaults') + $conn + @("--database=$db", '--batch', '--skip-column-names', '--connect-timeout=20',
    '--init-command=SET SESSION TRANSACTION READ ONLY')

function Get-Counts {
    $t = Docker $mysqlArgs "SELECT table_name FROM information_schema.tables WHERE table_schema = DATABASE() AND table_type = 'BASE TABLE' ORDER BY table_name;" $null
    if ($t.Exit -ne 0) { throw "table list failed: $($t.Err)" }
    $tables = @($t.Out -split "`r?`n" | Where-Object { $_ -match '^[A-Za-z0-9_]+$' })
    $q = ($tables | ForEach-Object { "SELECT '$_', COUNT(*) FROM ``$_``;" }) -join "`n"
    $c = Docker $mysqlArgs $q $null
    if ($c.Exit -ne 0) { throw "count failed: $($c.Err)" }
    return (($c.Out -split "`r?`n" | Where-Object { $_ -ne '' }) -join "`n")
}

try {
    $obj = Docker $mysqlArgs @"
SELECT 'connections_other_than_this', COUNT(*) FROM information_schema.processlist WHERE id <> CONNECTION_ID() AND user NOT IN ('event_scheduler','system user');
SELECT 'triggers', COUNT(*) FROM information_schema.triggers WHERE trigger_schema = DATABASE();
SELECT 'routines', COUNT(*) FROM information_schema.routines WHERE routine_schema = DATABASE();
SELECT 'events', COUNT(*) FROM information_schema.events WHERE event_schema = DATABASE();
SELECT 'views', COUNT(*) FROM information_schema.views WHERE table_schema = DATABASE();
SELECT 'base_tables', COUNT(*) FROM information_schema.tables WHERE table_schema = DATABASE() AND table_type = 'BASE TABLE';
"@ $null
    if ($obj.Exit -ne 0) { throw "object check failed: $($obj.Err)" }
    Write-Host '--- source objects ---'; Write-Host $obj.Out.Trim()
    $other = [int](($obj.Out -split "`r?`n" | Where-Object { $_ -like 'connections_other_than_this*' }) -split "`t")[1]
    if ($other -ne 0) { throw "STOPPED: $other other client connection(s) are open; nothing was dumped" }

    Write-Host 'Counting rows (before)...'
    $before = Get-Counts

    Write-Host 'Dumping schema + data...'
    $full = Join-Path $dir 'railway-full.sql'
    $d = Docker (@('mysqldump', '--no-defaults') + $conn + @('--single-transaction', '--skip-lock-tables', '--no-tablespaces',
        '--set-gtid-purged=OFF', '--routines', '--events', '--triggers', '--hex-blob', '--quick', $db)) $null $full
    if ($d.Exit -ne 0) { throw "mysqldump failed (exit $($d.Exit)): $($d.Err)" }
    if ($d.Err.Trim()) { Write-Host "mysqldump stderr: $($d.Err.Trim())" }

    $schema = Join-Path $dir 'railway-schema.sql'
    $s = Docker (@('mysqldump', '--no-defaults') + $conn + @('--single-transaction', '--skip-lock-tables', '--no-tablespaces',
        '--set-gtid-purged=OFF', '--routines', '--events', '--triggers', '--no-data', $db)) $null $schema
    if ($s.Exit -ne 0) { throw "schema dump failed (exit $($s.Exit)): $($s.Err)" }

    Write-Host 'Counting rows (after)...'
    $after = Get-Counts

    $text = [IO.File]::ReadAllText($full)
    $creates = ([regex]::Matches($text, '(?m)^CREATE TABLE ')).Count
    $completed = $text -match '-- Dump completed on'
    $text = $null
    $hash = (Get-FileHash $full -Algorithm SHA256).Hash
    $size = (Get-Item $full).Length
    [IO.File]::WriteAllText((Join-Path $dir 'row-counts-before.tsv'), $before)
    [IO.File]::WriteAllText((Join-Path $dir 'row-counts-after.tsv'), $after)
    $meta = @(
        "created: $stamp"
        "source: railway production (schema $db) via TCP proxy, Railway admin user, session READ ONLY for counts"
        "client: $image mysqldump; options: --single-transaction --skip-lock-tables --no-tablespaces --set-gtid-purged=OFF --routines --events --triggers --hex-blob"
        "file: railway-full.sql  size_bytes=$size  sha256=$hash"
        "create_table_statements: $creates"
        "dump_completed_marker: $completed"
        "row_counts_stable_during_dump: $($before -eq $after)"
    ) -join "`n"
    [IO.File]::WriteAllText((Join-Path $dir 'backup-info.txt'), $meta)
    Write-Host '----- BACKUP SUMMARY -----'
    Write-Host $meta
    Write-Host "dir: $dir"
    Write-Host 'BACKUP_DONE'
} catch {
    Write-Host ("BACKUP FAILED: " + (Hide $_.Exception.Message)) -ForegroundColor Red
    exit 1
} finally {
    $pw = $null
}
