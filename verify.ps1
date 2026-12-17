param([string]$PaperHome = (Join-Path $PSScriptRoot '../PaperGeyserSurvival'),
      [string]$Jdk = $env:JAVA_HOME)
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.IO.Compression.FileSystem
$paper = [IO.Compression.ZipFile]::OpenRead((Resolve-Path (Join-Path $PaperHome 'paper.jar')).Path)
try {
    $reader = [IO.StreamReader]::new($paper.GetEntry('META-INF/libraries.list').Open())
    $libraries = foreach ($line in $reader.ReadToEnd().Split("`n")) {
        if ($line.Trim()) {
            $relative = $line.Trim().Split("`t")[-1]
            $path = Join-Path $PaperHome "libraries/$relative"
            if (Test-Path -LiteralPath $path) { (Resolve-Path -LiteralPath $path).Path }
        }
    }
} finally { $paper.Dispose() }
if (!($libraries -match 'paper-api-26\.3\.build\.\d+-stable\.jar')) { throw 'Expected a Paper 26.3 stable build' }
$java = Join-Path $Jdk 'bin/java.exe'
$envBefore = $env:CM_VERIFY_LIBS
try {
    $env:CM_VERIFY_LIBS = $libraries -join ';'
    & $java -XX:-UsePerfData -ea (Join-Path $PSScriptRoot 'Verify.java') $PSScriptRoot
    if ($LASTEXITCODE) { throw 'verification failed' }
} finally { $env:CM_VERIFY_LIBS = $envBefore }
