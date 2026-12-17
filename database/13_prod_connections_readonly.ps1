# Tears – 13: who is connected to Railway Production right now (read only).
# Run: railway run --service MySQL -- powershell -NoProfile -File database\13_prod_connections_readonly.ps1
# Uses the Railway-injected admin variables; never prints them. Client: Docker mysql:9.7.4 (matches the server).
$ErrorActionPreference = 'Stop'
$h = $env:RAILWAY_TCP_PROXY_DOMAIN; $port = $env:RAILWAY_TCP_PROXY_PORT; $db = $env:MYSQLDATABASE
$user = $env:MYSQLUSER; $pw = $env:MYSQLPASSWORD
if (-not ($h -and $port -and $db -and $user -and $pw)) { Write-Host 'STOPPED: Railway variables missing'; exit 1 }
$sql = @"
SELECT VERSION() AS server_version, @@read_only AS read_only, NOW() AS server_now;
SELECT user, SUBSTRING_INDEX(host, ':', 1) AS client_host, db, command, COUNT(*) AS connections, MAX(time) AS max_idle_s
FROM information_schema.processlist WHERE id <> CONNECTION_ID()
GROUP BY user, SUBSTRING_INDEX(host, ':', 1), db, command ORDER BY connections DESC;
SELECT MAX(created_at) AS last_request_created FROM $db.car_service_request;
SELECT MAX(updated_at) AS last_device_update FROM $db.user_device;
"@
$env:MYSQL_PWD = $pw
try {
    $out = $sql | docker run --rm -i -e MYSQL_PWD mysql:9.7.4 mysql --no-defaults "--host=$h" "--port=$port" "--user=$user" --protocol=TCP --ssl-mode=REQUIRED --table "--database=$db" --connect-timeout=20 `
        "--init-command=SET SESSION TRANSACTION READ ONLY" 2>&1
    foreach ($l in $out) { "$l".Replace($pw, '<redacted>').Replace($h, '<proxy-host>') }
} finally { Remove-Item Env:MYSQL_PWD -ErrorAction SilentlyContinue; $pw = $null }
