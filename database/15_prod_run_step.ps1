# Tears – 15: run ONE migration step on Railway Production (approved by the owner 2026-12-17).
# Run: railway run --service MySQL -- powershell -NoProfile -File database\15_prod_run_step.ps1 -Step <file.sql> -OutDir <dir> [-ReadOnly] [-Guard 02c|02d|04d3|09c]
#
# - Client: Docker mysql:9.7.4, same flags as the rehearsal (--table --show-warnings), stops at the first error (no --force).
# - Before the step: refuses to run if any other client connection is open (the backend must stay stopped).
# - -ReadOnly: the session is READ ONLY (prechecks / diagnostics).
# - -Guard: for the manual-COMMIT files. The file runs in one session; then the guard compares the result with the
#   values proven on the production copy. Only if ALL match does COMMIT run. Otherwise a deliberate error stops the
#   client before COMMIT, the session ends and InnoDB rolls the transaction back.
# Credentials come from Railway variables, are passed through the environment only, and are never printed.
param([Parameter(Mandatory)][string]$Step, [Parameter(Mandatory)][string]$OutDir, [switch]$ReadOnly, [string]$Guard = '', [string]$Label = '')
$ErrorActionPreference = 'Stop'
$h = $env:RAILWAY_TCP_PROXY_DOMAIN; $port = $env:RAILWAY_TCP_PROXY_PORT; $db = $env:MYSQLDATABASE
$user = $env:MYSQLUSER; $pw = $env:MYSQLPASSWORD
if (-not ($h -and $port -and $db -and $user -and $pw)) { Write-Host 'STOPPED: Railway variables missing'; exit 1 }
$image = 'mysql:9.7.4'
$dbDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$src = if ([IO.Path]::IsPathRooted($Step)) { $Step } else { Join-Path $dbDir $Step }
if (-not (Test-Path -LiteralPath $src)) { Write-Host "STOPPED: missing $src"; exit 1 }
New-Item -ItemType Directory -Force $OutDir | Out-Null
$name = if ($Label) { $Label } else { [IO.Path]::GetFileName($src) }

$abort = @"
SET @g := IF(@ok <=> 1, 'SELECT ''GUARD_OK'' AS guard', 'SELECT * FROM ``guard_failed__rollback``');
PREPARE g_stmt FROM @g; EXECUTE g_stmt; DEALLOCATE PREPARE g_stmt;
COMMIT;
SELECT 'COMMITTED' AS result;
"@
$guards = @{
    '02c' = @"
SET @ok := ((SELECT COUNT(*) FROM request_approval) = 25
        AND (SELECT SUM(report_id IS NOT NULL) FROM request_approval) = 15
        AND (SELECT SUM(report_id IS NULL) FROM request_approval) = 10
        AND (SELECT COUNT(*) FROM request_approval a JOIN request_report r ON r.id = a.report_id WHERE r.request_id <> a.request_id) = 0);
SELECT @ok AS guard_02c_linked15_null10;
"@
    '02d' = @"
SET @n_ok := (SELECT COUNT(*) FROM tmp_02d_ok);
SET @ok := (@n_ok = 2
        AND (SELECT COUNT(*) FROM request_approval WHERE (id, report_id) IN ((8, 42), (24, 64))) = 2
        AND (SELECT SUM(report_id IS NOT NULL) FROM request_approval) = 17
        AND (SELECT SUM(report_id IS NULL) FROM request_approval) = 8
        AND (SELECT COUNT(*) FROM request_approval a JOIN request_report r ON r.id = a.report_id WHERE r.request_id <> a.request_id) = 0);
SELECT @n_ok AS links_with_ok_1, @ok AS guard_02d_linked2_null8;
"@
    '04d3' = @"
SET @ok := ((SELECT COUNT(*) FROM payment_intent_part) = 4
        AND (SELECT COUNT(*) FROM payment_intent_part
             WHERE (request_id, report_id, part_id, settled_part_id, line_amount, status, legacy_source) IN
                   ((7, 42, 9, 9, 512, 'PAID', 'LEGACY_INTENT'), (75, 49, 206, 206, 400, 'PAID', 'LEGACY_WALLET'),
                    (124, 64, 240, 240, 69, 'PAID', 'LEGACY_WALLET'), (124, 64, 241, 241, 92, 'PAID', 'LEGACY_WALLET'))
               AND ((request_id = 7 AND payment_intent_id = 96 AND wallet_transaction_id IS NULL)
                 OR (request_id = 75 AND wallet_transaction_id = 51 AND payment_intent_id IS NULL)
                 OR (request_id = 124 AND wallet_transaction_id = 52 AND payment_intent_id IS NULL))) = 4
        AND (SELECT COUNT(*) FROM request_part WHERE (id, request_id, quantity, final_price, labor_cost) IN
                   ((8, 7, 1, 300, 25), (9, 7, 1, 500, 12), (206, 75, 2, 100, 200), (240, 124, 3, 20, 9), (241, 124, 4, 20, 12))) = 5
        AND (SELECT COUNT(*) FROM request_part WHERE id IN (250, 251) AND request_id = 124 AND quantity = 1
               AND final_price IS NULL AND labor_cost = 15) = 2);
SELECT @ok AS guard_04d3_same_as_rehearsal;
"@
    '09c' = @"
SET @deleted := (SELECT COUNT(*) FROM tmp_09c_drop);
SET @no_backup := (SELECT COUNT(*) FROM tmp_09c_drop t LEFT JOIN user_device_dedupe_backup_09c b ON b.id = t.id WHERE b.id IS NULL);
SET @dups := (SELECT COUNT(*) FROM (SELECT fcm_token FROM user_device GROUP BY fcm_token HAVING COUNT(*) > 1) x);
SET @ok := (@deleted = 4 AND @no_backup = 0 AND @dups = 0
        AND (SELECT COUNT(*) FROM user_device_dedupe_backup_09c) = 4
        AND (SELECT COUNT(*) FROM user_device_dedupe_backup_09c WHERE id IN (47, 54, 61, 74)) = 4
        AND (SELECT COUNT(*) FROM user_device WHERE id IN (48, 55, 62, 75)) = 4
        AND (SELECT COUNT(*) FROM user_device WHERE id IN (47, 54, 61, 74)) = 0
        AND (SELECT COUNT(*) FROM user_device) = 70);
SELECT @deleted AS rows_deleted, @no_backup AS deleted_without_backup, @dups AS duplicated_tokens_left, @ok AS guard_09c;
"@
}
if ($Guard -and -not $guards.ContainsKey($Guard)) { Write-Host "STOPPED: unknown guard $Guard"; exit 1 }

function Hide([string]$t) { foreach ($v in @($pw, $h)) { if ($v) { $t = $t.Replace($v, '<redacted>') } }; $t }
function Mysql([string[]]$extra, [string]$stdin) {
    $psi = New-Object System.Diagnostics.ProcessStartInfo
    $psi.FileName = 'docker'
    $all = @('run', '--rm', '-i', '-e', 'MYSQL_PWD', $image, 'mysql', '--no-defaults', "--host=$h", "--port=$port", "--user=$user",
             '--protocol=TCP', '--ssl-mode=REQUIRED', '--default-character-set=utf8mb4', '--connect-timeout=20', "--database=$db") + $extra
    $psi.Arguments = ($all | ForEach-Object { if ($_ -match '[\s"]') { '"' + $_.Replace('"', '\"') + '"' } else { $_ } }) -join ' '
    $psi.UseShellExecute = $false; $psi.CreateNoWindow = $true
    $psi.RedirectStandardInput = $true; $psi.RedirectStandardOutput = $true; $psi.RedirectStandardError = $true
    $psi.EnvironmentVariables['MYSQL_PWD'] = $pw
    $p = [Diagnostics.Process]::Start($psi)
    $o = $p.StandardOutput.ReadToEndAsync(); $e = $p.StandardError.ReadToEndAsync()
    $bytes = [Text.Encoding]::UTF8.GetBytes($stdin)
    $p.StandardInput.BaseStream.Write($bytes, 0, $bytes.Length); $p.StandardInput.Close()
    $p.WaitForExit()
    [pscustomobject]@{ Exit = $p.ExitCode; Out = (Hide $o.Result); Err = (Hide $e.Result) }
}

try {
    $c = Mysql @('--batch', '--skip-column-names') "SELECT COUNT(*) FROM information_schema.processlist WHERE id <> CONNECTION_ID() AND user NOT IN ('event_scheduler', 'system user');"
    if ($c.Exit -ne 0) { throw "connection check failed: $($c.Err)" }
    $others = [int]($c.Out.Trim())
    if ($others -ne 0) { Write-Host "STOPPED: $others other connection(s) open; step $name NOT run"; exit 3 }

    $sql = [IO.File]::ReadAllText($src, [Text.Encoding]::UTF8)
    if ($Guard) { $sql = $sql + "`n" + $guards[$Guard] + "`n" + $abort }
    $extra = @('--table', '--show-warnings')
    if ($ReadOnly) { $extra += '--init-command=SET SESSION TRANSACTION READ ONLY' }
    $t0 = Get-Date
    $r = Mysql $extra $sql
    $t1 = Get-Date
    $text = ($r.Out + $(if ($r.Err) { "`n" + $r.Err } else { '' })).TrimEnd() + "`nEXIT=$($r.Exit)"
    $file = Join-Path $OutDir ($name + '.out')
    [IO.File]::WriteAllText($file, $text, (New-Object Text.UTF8Encoding $false))
    $errs = @($text -split "`r?`n" | Where-Object { $_ -match '^ERROR' })
    $warn = @($text -split "`r?`n" | Where-Object { $_ -match '^Warning \(Code' }).Count
    $line = "{0}`t{1:HH:mm:ss}`t{2:HH:mm:ss}`t{3:N1}s`texit={4}`terrors={5}`twarnings={6}`t{7}" -f $name, $t0, $t1, ($t1 - $t0).TotalSeconds, $r.Exit, $errs.Count, $warn, ($errs -join ' | ')
    Add-Content -Path (Join-Path $OutDir 'LOG.tsv') -Value $line -Encoding UTF8
    Write-Host $line
    if ($Guard) { Write-Host ($(if ($text -match 'COMMITTED') { "GUARD ${Guard}: COMMITTED" } else { "GUARD ${Guard}: NOT COMMITTED (rolled back)" })) }
    exit $r.Exit
} catch {
    Write-Host ("STEP FAILED: " + (Hide $_.Exception.Message)); exit 1
} finally { $pw = $null }
