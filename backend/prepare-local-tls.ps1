param([string]$EnvFile = '.env.containers')
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
Set-Location $root
if (!(Test-Path -LiteralPath $EnvFile)) { throw 'Copy .env.containers.example to .env.containers and set the values first.' }
$line = Get-Content -LiteralPath $EnvFile | Where-Object { $_ -match '^LOCAL_TLS_PASSWORD=' } | Select-Object -First 1
if (!$line) { throw 'LOCAL_TLS_PASSWORD is missing.' }
$env:LOCAL_TLS_PASSWORD = $line.Substring('LOCAL_TLS_PASSWORD='.Length).Trim()
if ($env:LOCAL_TLS_PASSWORD.Length -lt 12 -or $env:LOCAL_TLS_PASSWORD.StartsWith('replace-')) { throw 'Set a local TLS password of at least 12 characters.' }
$directory = Join-Path $root '.local-tls'
if (Test-Path -LiteralPath $directory) { throw '.local-tls already exists; preserve or remove it manually before generating new certificates.' }
New-Item -ItemType Directory -Path $directory | Out-Null
$keytool = Join-Path $env:JAVA_HOME 'bin/keytool.exe'
if (!(Test-Path -LiteralPath $keytool)) { throw 'Set JAVA_HOME to the Java 17 JDK.' }
$cacerts = Join-Path $env:JAVA_HOME 'lib/security/cacerts'
$ErrorActionPreference = 'Continue'
& $keytool -importkeystore -srckeystore $cacerts -srcstorepass changeit -destkeystore "$directory/truststore.p12" -deststoretype PKCS12 -deststorepass:env LOCAL_TLS_PASSWORD -noprompt 2>&1 | Out-Null
if ($LASTEXITCODE -ne 0) { throw 'Could not create local truststore.' }
foreach ($service in @('auth','profile','scheduling','insurance','appointment')) {
    & $keytool -genkeypair -alias $service -keyalg RSA -keysize 2048 -storetype PKCS12 -keystore "$directory/$service.p12" -storepass:env LOCAL_TLS_PASSWORD -keypass:env LOCAL_TLS_PASSWORD -dname "CN=$service" -ext "SAN=dns:$service" -validity 365 -noprompt 2>&1 | Out-Null
    if ($LASTEXITCODE -ne 0) { throw "Could not create $service certificate." }
    & $keytool -exportcert -rfc -alias $service -keystore "$directory/$service.p12" -storepass:env LOCAL_TLS_PASSWORD -file "$directory/$service.pem" 2>&1 | Out-Null
    if ($LASTEXITCODE -ne 0) { throw "Could not export $service certificate." }
    & $keytool -importcert -noprompt -alias "medirdv-$service" -file "$directory/$service.pem" -keystore "$directory/truststore.p12" -storepass:env LOCAL_TLS_PASSWORD 2>&1 | Out-Null
    if ($LASTEXITCODE -ne 0) { throw "Could not trust $service certificate." }
}
$ErrorActionPreference = 'Stop'
Write-Output 'Local TLS certificates created. Keep .local-tls and .env.containers private.'
