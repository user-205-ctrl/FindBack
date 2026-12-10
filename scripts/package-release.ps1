$ErrorActionPreference = 'Stop'
$project = Split-Path -Parent $PSScriptRoot
[xml]$pom = Get-Content -LiteralPath (Join-Path $project 'pom.xml') -Raw
$artifact = $pom.project.artifactId
$version = $pom.project.version
$target = Join-Path $project 'target'
$jar = Join-Path $target "$artifact-$version.jar"
$runtime = Join-Path $target 'lib'
if (-not (Test-Path -LiteralPath $jar -PathType Leaf) -or
    -not (Test-Path -LiteralPath $runtime -PathType Container)) {
    throw 'Run Maven clean verify before creating the release ZIP.'
}
$bundle = Join-Path $target 'release/FindBack'
$libs = Join-Path $bundle 'lib'
New-Item -ItemType Directory -Path $libs -Force | Out-Null
Copy-Item -LiteralPath $jar -Destination (Join-Path $bundle 'FindBack.jar') -Force
Copy-Item -LiteralPath (Join-Path $project 'run.bat') -Destination $bundle -Force
Copy-Item -LiteralPath (Join-Path $project 'docs/release-guide.md') -Destination $bundle -Force
foreach ($name in @("flatlaf-$($pom.project.properties.'flatlaf.version').jar",
                     "sqlite-jdbc-$($pom.project.properties.'sqlite-jdbc.version').jar")) {
    if (-not (Test-Path -LiteralPath (Join-Path $runtime $name) -PathType Leaf)) {
        throw "Missing runtime library: $name"
    }
}
$dependencies = @(Get-ChildItem -LiteralPath $runtime -Filter '*.jar' -File)
foreach ($dependency in $dependencies) {
    Copy-Item -LiteralPath $dependency.FullName -Destination $libs -Force
}
$files = @((Join-Path $bundle 'FindBack.jar'), (Join-Path $bundle 'run.bat'), (Join-Path $bundle 'release-guide.md'))
$files += @($dependencies | ForEach-Object { Join-Path $libs $_.Name })
$zip = Join-Path $target "FindBack-$version-windows.zip"
# Archive the files with their lib/ paths preserved and exclude local data.
$previous = Get-Location
try {
    Set-Location -LiteralPath $bundle
    Add-Type -AssemblyName System.IO.Compression
    Add-Type -AssemblyName System.IO.Compression.FileSystem
    $stream = [IO.File]::Open($zip, [IO.FileMode]::Create)
    try {
        $archive = [IO.Compression.ZipArchive]::new($stream, [IO.Compression.ZipArchiveMode]::Create)
        try {
            foreach ($file in $files) {
                $relative = $file.Substring($bundle.Length + 1).Replace('\','/')
                [IO.Compression.ZipFileExtensions]::CreateEntryFromFile($archive, $file, $relative) | Out-Null
            }
        } finally {
            $archive.Dispose()
        }
    } finally {
        $stream.Dispose()
    }
} finally {
    Set-Location -LiteralPath $previous
}
Write-Output $zip
