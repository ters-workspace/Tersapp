# =====================================================================
# Tears - read-only inspection of the Railway MySQL 8 database.
# Runs database/10_railway_inspection_readonly.sql and saves the result for review.
#
# REQUIRED DATABASE USER: a user with ONLY the SELECT privilege (SHOW VIEW / USAGE are
# tolerated). The script reads SHOW GRANTS and stops if the user has any other privilege,
# GRANT OPTION, or a role whose privileges cannot be seen - unless -AllowWriteCapableUser
# is given (not recommended; the session stays READ ONLY). Example, run by an admin
# yourself, never by this script:
#     CREATE USER 'tears_inspect'@'%' IDENTIFIED BY '<strong password>';
#     GRANT SELECT ON `<railway database>`.* TO 'tears_inspect'@'%';
#
# Independent read-only layers:
#   1. Static guard (before any prompt or connection): every statement must be SELECT,
#      START TRANSACTION READ ONLY or ROLLBACK (preflight: also SHOW GRANTS and
#      SHOW SESSION STATUS LIKE '...'). Block comments (incl. /*! */ and /*+ */), backslashes
#      (mysql client commands), double quotes, backticks, user variables, non-ASCII code,
#      mysql client command words and every write / DDL / locking keyword are rejected.
#   2. Privileges: SHOW GRANTS must show SELECT / SHOW VIEW / USAGE only.
#   3. Session: --init-command=SET SESSION TRANSACTION READ ONLY (verified: it must read 1),
#      plus START TRANSACTION READ ONLY ... ROLLBACK inside the SQL file.
#
# Connection: --ssl-mode=REQUIRED (verified via Ssl_cipher), --no-defaults (no option
# files), --skip-reconnect, --local-infile=0.
# Secrets: host, port, user, database and password are typed at the prompts and kept in
# memory only. The password reaches mysql.exe only through that child process's
# environment (MYSQL_PWD). The report is scrubbed of host, user, database and password.
#
# Output: local-config\railway-inspection-output.txt (git-ignored).
# Exit codes: 0 = success, 1 = inspection failed, 2 = static checks failed (no connection made).
#
# Run from the project folder:
#   powershell -ExecutionPolicy Bypass -File database\10_run_railway_inspection.ps1
# =====================================================================
param(
    [string]$SqlFile = (Join-Path $PSScriptRoot '10_railway_inspection_readonly.sql'),
    [string]$MySqlExe = 'C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe',
    [switch]$StaticCheckOnly,
    [switch]$AllowWriteCapableUser
)

$ErrorActionPreference = 'Stop'
Set-StrictMode -Version 2
$utf8NoBom = New-Object System.Text.UTF8Encoding $false

$ExpectedSections = @('server', 'tables', 'columns', 'indexes', 'foreign_keys', 'triggers',
                      'migration_log', 'precheck09', 'pricing_status_values', 'end')

$PreflightSql = @'
SELECT '#RO', @@session.transaction_read_only;
SHOW SESSION STATUS LIKE 'Ssl_cipher';
SELECT '#GRANTS';
SHOW GRANTS;
SELECT '#COLUMNS';
SELECT CONCAT(table_name, '.', column_name) FROM information_schema.columns
 WHERE table_schema = DATABASE()
   AND table_name IN ('request_status_history', 'car_service_request')
   AND column_name = 'pricing_status';
SELECT '#END';
'@

# =====================================================================
# Static guard
# =====================================================================
function ConvertTo-SqlCode([string]$text) {
    # Returns executable SQL only, following MySQL lexing rules:
    #   '#' and '-- ' (two dashes + whitespace/control char) start line comments;
    #   '--x' is NOT a comment in MySQL, so it is kept as code;
    #   '...' literals are replaced by LIT ('' is the only escape allowed).
    # Rejected outright: any /* */ comment (MySQL executes /*! ... */ and /*+ ... */),
    # backslashes (literal escapes and mysql client commands such as \! or \.),
    # double quotes and backticks (ANSI_QUOTES / escaping ambiguity), non-ASCII code.
    $sb = New-Object System.Text.StringBuilder
    $i = 0; $n = $text.Length
    while ($i -lt $n) {
        $c = $text[$i]
        $c1 = if ($i + 1 -lt $n) { $text[$i + 1] } else { [char]0 }
        $c2 = if ($i + 2 -lt $n) { $text[$i + 2] } else { [char]0 }
        if ($c -eq '/' -and $c1 -eq '*') { throw 'block comments /* */ are not allowed (MySQL runs /*! */ and /*+ */ content)' }
        if ($c -eq '#' -or ($c -eq '-' -and $c1 -eq '-' -and ($i + 2 -ge $n -or [int]$c2 -le 32))) {
            while ($i -lt $n -and $text[$i] -ne "`n") { $i++ }
            continue
        }
        if ($c -eq "'") {
            $i++
            $closed = $false
            while ($i -lt $n) {
                if ($text[$i] -eq '\') { throw 'backslash inside a string literal is not allowed' }
                if ($text[$i] -eq "'") {
                    if ($i + 1 -lt $n -and $text[$i + 1] -eq "'") { $i += 2; continue }
                    $closed = $true; break
                }
                $i++
            }
            if (-not $closed) { throw 'unterminated string literal' }
            [void]$sb.Append(' LIT ')
            $i++
            continue
        }
        if ($c -eq '\') { throw 'backslash is not allowed (mysql client commands)' }
        if ($c -eq '"' -or $c -eq '`') { throw 'double quotes and backticks are not allowed' }
        if ([int]$c -gt 126 -or ([int]$c -lt 32 -and "`r`n`t" -notmatch [regex]::Escape([string]$c))) {
            throw ('character U+{0:X4} is not allowed outside comments and literals' -f [int]$c)
        }
        [void]$sb.Append($c)
        $i++
    }
    return $sb.ToString()
}

function Assert-ReadOnlySql([string]$text, [switch]$Preflight) {
    $code = ConvertTo-SqlCode $text
    if ($code -match '@') {
        if (($code -replace '@@[A-Za-z_.]+', '') -match '@') { throw 'user variables (@x) are not allowed' }
    }
    if ($code -match ':=') { throw 'assignments (:=) are not allowed' }

    $sqlWords = 'INSERT|UPDATE|DELETE|REPLACE|MERGE|CREATE|ALTER|DROP|TRUNCATE|RENAME|GRANT|REVOKE|CALL|HANDLER|PREPARE|EXECUTE|DEALLOCATE|SET|LOAD|IMPORT|INSTALL|UNINSTALL|SHUTDOWN|RESTART|KILL|FLUSH|RESET|PURGE|OPTIMIZE|ANALYZE|REPAIR|CHECKSUM|CHECK|CACHE|LOCK|UNLOCK|INTO|OUTFILE|DUMPFILE|NOWAIT|SKIP|LOCKED|COMMIT|SAVEPOINT|RELEASE|XA|DO|USE|BEGIN|START|BINLOG|CHANGE|CLONE|HELP|SIGNAL|RESIGNAL|GET|DECLARE|TABLE|VALUES|WITH|EXPLAIN|DESCRIBE|SHOW'
    $funcs = 'SLEEP|BENCHMARK|GET_LOCK|RELEASE_LOCK|RELEASE_ALL_LOCKS|IS_FREE_LOCK|IS_USED_LOCK|LOAD_FILE|SOURCE_POS_WAIT|MASTER_POS_WAIT|WAIT_FOR_EXECUTED_GTID_SET|WAIT_UNTIL_SQL_THREAD_AFTER_GTIDS|NEXTVAL|SETVAL|UUID_SHORT|RAND'
    $clientWords = 'SOURCE|SYSTEM|TEE|NOTEE|PAGER|NOPAGER|DELIMITER|CONNECT|PROMPT|EDIT|REHASH|NOWARNING|WARNINGS|CHARSET|RESETCONNECTION|QUERY_ATTRIBUTES|SSL_SESSION_DATA_PRINT|QUIT|EXIT|EGO|GO|PRINT|CLEAR|STATUS'
    $forbidden = "\b($sqlWords|$clientWords)\b|\b($funcs)\s*\(|\bFOR\s+(UPDATE|SHARE)\b"

    $statements = @($code -split ';' | ForEach-Object { ($_ -replace '\s+', ' ').Trim() } | Where-Object { $_ -ne '' })
    if ($statements.Count -eq 0) { throw 'no statements found' }
    foreach ($st in $statements) {
        $short = $st.Substring(0, [Math]::Min(80, $st.Length))
        if ($st -match '^START TRANSACTION READ ONLY$' -or $st -match '^ROLLBACK$') {
            if ($Preflight) { throw "not allowed in preflight: $short" }
            continue
        }
        if ($Preflight -and ($st -match '^SHOW GRANTS$' -or $st -match '^SHOW SESSION STATUS LIKE LIT$')) { continue }
        if ($st -notmatch '^SELECT\b') { throw "statement not allowed: $short" }
        if ($st -match $forbidden) { throw "forbidden keyword '$($Matches[0])' in: $short" }
    }
    return $statements.Count
}

function Get-OptionalBlocks([string]$sql) {
    $starts = ([regex]::Matches($sql, '(?m)^-- @if-column\b')).Count
    $ends = ([regex]::Matches($sql, '(?m)^-- @end-if\b')).Count
    $blocks = [regex]::Matches($sql, '(?ms)^-- @if-column ([a-z0-9_]+\.[a-z0-9_]+)[ \t]*\r?\n(.*?)^-- @end-if[ \t]*\r?$')
    if ($starts -ne $ends -or $blocks.Count -ne $starts) { throw 'malformed @if-column / @end-if blocks' }
    foreach ($b in $blocks) {
        if ($b.Groups[2].Value -match '(?m)^-- @if-column') { throw 'nested @if-column blocks are not allowed' }
    }
    return $blocks
}

function Resolve-OptionalBlocks([string]$sql, [string[]]$existingColumns) {
    # Keeps a block only if its column exists; otherwise replaces it by a #SKIPPED marker.
    $skipped = New-Object System.Collections.Generic.List[string]
    $out = $sql
    foreach ($b in @(Get-OptionalBlocks $sql)) {
        $col = $b.Groups[1].Value
        if ($existingColumns -contains $col) {
            $replacement = $b.Groups[2].Value
        } else {
            $replacement = "SELECT '#SKIPPED' AS marker, '$col not found' AS reason;`n"
            $skipped.Add($col)
        }
        $out = $out.Replace($b.Value, $replacement)
    }
    if ($out -match '(?m)^-- @(if-column|end-if)') { throw 'optional block markers left after resolution' }
    return [pscustomobject]@{ Sql = $out; Skipped = @($skipped) }
}

function Test-StaticInputs([string]$sqlText) {
    # Everything that can be checked without a connection.
    [void](Assert-ReadOnlySql $sqlText)
    [void](Assert-ReadOnlySql $PreflightSql -Preflight)
    $code = ConvertTo-SqlCode $sqlText
    $stmts = @($code -split ';' | ForEach-Object { ($_ -replace '\s+', ' ').Trim() } | Where-Object { $_ -ne '' })
    if (@($stmts | Where-Object { $_ -eq 'START TRANSACTION READ ONLY' }).Count -ne 1 -or
        @($stmts | Where-Object { $_ -eq 'ROLLBACK' }).Count -ne 1) {
        throw 'the SQL file must contain exactly one START TRANSACTION READ ONLY and one ROLLBACK'
    }
    $sections = @([regex]::Matches($sqlText, "(?m)^SELECT '#SECTION ([a-z0-9_]+)' AS s;") | ForEach-Object { $_.Groups[1].Value })
    if (($sections -join ',') -ne ($ExpectedSections -join ',')) { throw 'section markers missing or out of order' }
    if ($sqlText -notmatch "(?m)^SELECT '#READ_ONLY' AS marker, @@session\.transaction_read_only") { throw '#READ_ONLY marker missing' }
    $blocks = @(Get-OptionalBlocks $sqlText)
    $cols = @($blocks | ForEach-Object { $_.Groups[1].Value })
    # both outcomes of the optional blocks must still pass the guard
    [void](Assert-ReadOnlySql (Resolve-OptionalBlocks $sqlText @()).Sql)
    [void](Assert-ReadOnlySql (Resolve-OptionalBlocks $sqlText $cols).Sql)
    return $blocks.Count
}

# =====================================================================
# mysql.exe runner
# =====================================================================
function Invoke-MySql([string]$sql, [hashtable]$conn, [string]$password, [switch]$NoHeaders) {
    $argList = @(
        '--no-defaults',
        "--host=$($conn.Host)", "--port=$($conn.Port)", "--user=$($conn.User)", "--database=$($conn.Db)",
        '--protocol=TCP', '--ssl-mode=REQUIRED', '--connect-timeout=20', '--skip-reconnect',
        '--local-infile=0', '--batch', '--no-auto-rehash', '--safe-updates', '--no-beep',
        '--default-character-set=utf8mb4',
        '"--init-command=SET SESSION TRANSACTION READ ONLY"'
    )
    if ($NoHeaders) { $argList += '--skip-column-names' }

    $psi = New-Object System.Diagnostics.ProcessStartInfo
    $psi.FileName = $MySqlExe
    $psi.Arguments = ($argList -join ' ')
    $psi.UseShellExecute = $false
    $psi.CreateNoWindow = $true
    $psi.RedirectStandardInput = $true
    $psi.RedirectStandardOutput = $true
    $psi.RedirectStandardError = $true
    $psi.StandardOutputEncoding = $utf8NoBom
    $psi.StandardErrorEncoding = $utf8NoBom
    $psi.EnvironmentVariables['MYSQL_PWD'] = $password   # this child process only

    $p = [System.Diagnostics.Process]::Start($psi)
    try {
        $outTask = $p.StandardOutput.ReadToEndAsync()
        $errTask = $p.StandardError.ReadToEndAsync()
        $bytes = $utf8NoBom.GetBytes($sql)
        try {
            $p.StandardInput.BaseStream.Write($bytes, 0, $bytes.Length)
            $p.StandardInput.BaseStream.Flush()
        } catch { }   # mysql can exit early (e.g. connection refused); stderr and exit code say why
        try { $p.StandardInput.Close() } catch { }
        $p.WaitForExit()
        return [pscustomobject]@{ ExitCode = $p.ExitCode; Out = $outTask.Result; Err = $errTask.Result }
    } finally {
        [void]$psi.EnvironmentVariables.Remove('MYSQL_PWD')
        $p.Dispose()
    }
}

function Split-Stderr([string]$err) {
    # mysql "[Warning]" lines are reported but not fatal; anything else on stderr is a failure.
    $lines = @($err -split "`r?`n" | Where-Object { $_.Trim() -ne '' })
    return [pscustomobject]@{
        Warnings = @($lines | Where-Object { $_ -match '^mysql: \[Warning\]' })
        Errors   = @($lines | Where-Object { $_ -notmatch '^mysql: \[Warning\]' })
    }
}

function Test-GrantsReadOnly([string[]]$grantLines) {
    # Returns the list of problems; empty = SELECT-only.
    $ok = @('SELECT', 'SHOW VIEW', 'USAGE')
    $bad = New-Object System.Collections.Generic.List[string]
    $grants = @($grantLines | Where-Object { $_ -match '^GRANT ' })
    if ($grants.Count -eq 0) { $bad.Add('NO GRANTS RETURNED') }
    foreach ($g in $grants) {
        if ($g -match '^GRANT (.+?) ON (.+?) TO ') {
            foreach ($priv in ($Matches[1] -split ',(?![^(]*\))')) {
                $name = ($priv.Trim() -replace '\s*\(.*\)$', '').ToUpperInvariant()
                if ($ok -notcontains $name) { $bad.Add($name) }
            }
            if ($g -match 'WITH GRANT OPTION') { $bad.Add('GRANT OPTION') }
        } else {
            $bad.Add('ROLE GRANT (privileges cannot be verified)')
        }
    }
    return @($bad | Sort-Object -Unique)
}

# =====================================================================
# 1) Static checks - before any prompt or connection
# =====================================================================
try {
    if (-not (Test-Path -LiteralPath $SqlFile)) { throw "SQL file not found: $SqlFile" }
    $sqlText = [System.IO.File]::ReadAllText($SqlFile, $utf8NoBom)
    $blockCount = Test-StaticInputs $sqlText
} catch {
    Write-Host "STATIC CHECKS FAILED (no connection made): $($_.Exception.Message)" -ForegroundColor Red
    exit 2
}
Write-Host "Static checks passed ($blockCount optional blocks)."
if ($StaticCheckOnly) { exit 0 }
if (-not (Test-Path -LiteralPath $MySqlExe)) {
    Write-Host "mysql.exe not found at $MySqlExe (no connection made)" -ForegroundColor Red
    exit 2
}

# =====================================================================
# 2) Connection details (memory only)
# =====================================================================
$conn = @{
    Host = (Read-Host 'Railway MySQL host (public TCP proxy host)').Trim()
    Port = (Read-Host 'Port').Trim()
    User = (Read-Host 'User (SELECT-only user)').Trim()
    Db   = (Read-Host 'Database name').Trim()
}
if ($conn.Host -notmatch '^[A-Za-z0-9.\-]+$')  { Write-Host 'Invalid host'; exit 2 }
if ($conn.Port -notmatch '^\d{1,5}$')         { Write-Host 'Invalid port'; exit 2 }
if ($conn.User -notmatch '^[A-Za-z0-9_.\-]+$') { Write-Host 'Invalid user name'; exit 2 }
if ($conn.Db   -notmatch '^[A-Za-z0-9_\-]+$')  { Write-Host 'Invalid database name'; exit 2 }
$secure = Read-Host 'Password' -AsSecureString

$outDir  = Join-Path (Split-Path -Parent $PSScriptRoot) 'local-config'
$outFile = Join-Path $outDir 'railway-inspection-output.txt'
New-Item -ItemType Directory -Force $outDir | Out-Null

$report   = New-Object System.Collections.Generic.List[string]
$failures = New-Object System.Collections.Generic.List[string]
$warnings = New-Object System.Collections.Generic.List[string]
$mainOut = ''; $mainErr = ''; $mainExit = 'not run'
$password = $null
$bstr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
try {
    $password = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($bstr)

    function Hide-Secrets([string]$text) {
        if ($null -eq $text) { return '' }
        if ($password -and $password.Length -ge 4) { $text = $text.Replace($password, '<redacted>') }
        foreach ($v in @($conn.Host, $conn.User, $conn.Db)) { if ($v) { $text = $text.Replace($v, '<redacted>') } }
        return $text
    }

    try {
        # -------------------------------------------------------------
        # 3) Preflight: TLS, READ ONLY session, privileges, optional columns
        # -------------------------------------------------------------
        $pre = Invoke-MySql $PreflightSql $conn $password -NoHeaders
        $preStd = Split-Stderr $pre.Err
        foreach ($w in $preStd.Warnings) { $warnings.Add("preflight: $w") }
        if ($pre.ExitCode -ne 0) { $failures.Add("preflight: mysql exit code $($pre.ExitCode)") }
        foreach ($e in $preStd.Errors) { $failures.Add("preflight: $e") }

        $existingColumns = @()
        if ($failures.Count -eq 0) {
            $lines = @($pre.Out -split "`r?`n")
            $iGrants = [Array]::IndexOf($lines, '#GRANTS'); $iCols = [Array]::IndexOf($lines, '#COLUMNS'); $iEnd = [Array]::IndexOf($lines, '#END')
            if ($iGrants -lt 0 -or $iCols -lt $iGrants -or $iEnd -lt $iCols) {
                $failures.Add('preflight: unexpected output (markers missing)')
            } else {
                $head = @(); if ($iGrants -gt 0) { $head = $lines[0..($iGrants - 1)] }
                if ($head -notcontains "#RO`t1") { $failures.Add('preflight: session is not READ ONLY') }
                $ssl = @($head | Where-Object { $_ -match '^Ssl_cipher\t' })
                $cipher = if ($ssl.Count -gt 0) { ($ssl[0] -replace '^Ssl_cipher\t', '').Trim() } else { '' }
                if ($cipher -eq '') { $failures.Add('preflight: connection is not encrypted (Ssl_cipher empty)') }
                else { $report.Add("tls_cipher: $cipher") }

                $grantLines = @(); if ($iCols - $iGrants -gt 1) { $grantLines = $lines[($iGrants + 1)..($iCols - 1)] }
                $bad = @(Test-GrantsReadOnly $grantLines)
                if ($bad.Count -eq 0) { $report.Add('privileges: SELECT-only user (OK)') }
                elseif ($AllowWriteCapableUser) { $warnings.Add("user is not SELECT-only ($($bad -join ', ')); continuing because -AllowWriteCapableUser was given (session is READ ONLY)") }
                else { $failures.Add("privileges: user is not SELECT-only ($($bad -join ', ')). Use a SELECT-only user.") }

                if ($iEnd - $iCols -gt 1) {
                    $existingColumns = @($lines[($iCols + 1)..($iEnd - 1)] | Where-Object { $_ -match '^[a-z0-9_]+\.[a-z0-9_]+$' })
                }
            }
        }

        # -------------------------------------------------------------
        # 4) Main inspection, only after a clean preflight; re-checked before running
        # -------------------------------------------------------------
        if ($failures.Count -eq 0) {
            $resolved = Resolve-OptionalBlocks $sqlText $existingColumns
            foreach ($s in $resolved.Skipped) { $report.Add("skipped: $s not found") }
            [void](Assert-ReadOnlySql $resolved.Sql)

            $main = Invoke-MySql $resolved.Sql $conn $password
            $mainExit = $main.ExitCode; $mainOut = $main.Out; $mainErr = $main.Err
            $mainStd = Split-Stderr $main.Err
            foreach ($w in $mainStd.Warnings) { $warnings.Add("inspection: $w") }
            if ($main.ExitCode -ne 0) { $failures.Add("inspection: mysql exit code $($main.ExitCode)") }
            foreach ($e in $mainStd.Errors) { $failures.Add("inspection: $e") }

            $mLines = @($main.Out -split "`r?`n")
            if ($mLines -notcontains "#READ_ONLY`t1") { $failures.Add('inspection: session was not READ ONLY') }
            $found = @($mLines | Where-Object { $_ -match '^#SECTION [a-z0-9_]+$' } | ForEach-Object { $_.Substring(9) })
            if (($found -join ',') -ne ($ExpectedSections -join ',')) {
                $failures.Add("inspection: section markers incomplete or out of order (got: $($found -join ','))")
            }
            if (@($mLines | Where-Object { $_ -match '^ERROR\b' }).Count -gt 0) { $failures.Add('inspection: ERROR lines in output') }
        }
    } catch {
        $failures.Add("script error: $($_.Exception.Message)")
    }

    # -----------------------------------------------------------------
    # 5) Report (secrets and connection details scrubbed)
    # -----------------------------------------------------------------
    $status = if ($failures.Count -eq 0) { 'SUCCESS' } else { 'FAILED' }
    $sb = New-Object System.Text.StringBuilder
    [void]$sb.AppendLine('# Tears Railway inspection')
    [void]$sb.AppendLine("status: $status")
    [void]$sb.AppendLine("generated: $((Get-Date).ToString('yyyy-MM-dd HH:mm:ss zzz'))")
    [void]$sb.AppendLine("mysql_exit_code: $mainExit")
    foreach ($r in $report)   { [void]$sb.AppendLine("info: $r") }
    foreach ($w in $warnings) { [void]$sb.AppendLine("warning: $w") }
    foreach ($f in $failures) { [void]$sb.AppendLine("failure: $f") }
    [void]$sb.AppendLine('#BEGIN_OUTPUT')
    [void]$sb.Append($mainOut)
    [void]$sb.AppendLine('#END_OUTPUT')
    if ($mainErr.Trim() -ne '') {
        [void]$sb.AppendLine('#BEGIN_STDERR')
        [void]$sb.Append($mainErr)
        [void]$sb.AppendLine('#END_STDERR')
    }
    [System.IO.File]::WriteAllText($outFile, (Hide-Secrets $sb.ToString()), $utf8NoBom)

    if ($status -eq 'SUCCESS') {
        Write-Host "Inspection SUCCESS. Output: $outFile"
        $exitCode = 0
    } else {
        Write-Host "Inspection FAILED. See: $outFile" -ForegroundColor Red
        foreach ($f in $failures) { Write-Host ('  - ' + (Hide-Secrets $f)) -ForegroundColor Red }
        $exitCode = 1
    }
}
finally {
    $password = $null
    [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($bstr)
}
exit $exitCode
