param(
    [Parameter(Mandatory = $true)]
    [string] $OutputDirectory
)

$ErrorActionPreference = 'Stop'
$classPath = Join-Path $PSScriptRoot 'build/install/benchmarks/lib/*'
$java = if ($env:JAVA_HOME) { Join-Path $env:JAVA_HOME 'bin/java' } else { 'java' }
$outputPath = New-Item -ItemType Directory -Path $OutputDirectory

function Measure-Scenarios {
    param([string] $Name, [string] $Filter, [string[]] $Options)

    $resultFile = Join-Path $outputPath.FullName "$Name.json"
    $jvmOptions = '-Xms1g -Xmx1g -XX:+UseG1GC'
    $resultOptions = @('-t', '1', '-prof', 'gc', '-foe', 'true', '-rf', 'json', '-rff', $resultFile)
    & $java -cp $classPath org.openjdk.jmh.Main $Filter @Options @resultOptions -jvmArgs $jvmOptions
    if ($LASTEXITCODE -ne 0) {
        throw "JMH failed for $Name (exit code $LASTEXITCODE)."
    }
}

$nominalOptions = @('-f', '2', '-wi', '3', '-i', '3', '-w', '500ms', '-r', '500ms')
$scaleOptions = @('-f', '1', '-wi', '2', '-i', '2', '-w', '250ms', '-r', '250ms')

Measure-Scenarios 'nominal' 'Benchmarks\.' ($nominalOptions + @(
    '-p', 'entities=1000', '-p', 'statistics=20', '-p', 'profile=homogeneous'
))

foreach ($scenario in @(
    @{ Entities = 100; Statistics = 10 },
    @{ Entities = 10000; Statistics = 20 },
    @{ Entities = 100000; Statistics = 64 }
)) {
    Measure-Scenarios "scale-$($scenario.Entities)" 'ReadBenchmarks\.(directValue|listByUuid|statisticByUuid)$' (
        $scaleOptions + @(
            '-p', "entities=$($scenario.Entities)", '-p', "statistics=$($scenario.Statistics)",
            '-p', 'profile=heterogeneous', '-p', 'order=random'
        )
    )
}
