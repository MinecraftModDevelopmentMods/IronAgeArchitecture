param(
 [Parameter(Mandatory=$true)][string]$Root,
 [Parameter(Mandatory=$true)][string]$DryWorld,
 [Parameter(Mandatory=$true)][string]$SnowWorld,
 [ValidateSet('off','on')][string[]]$Weather=@('off','on'),
 [ValidateSet(1,5,10)][int[]]$Clients=@(1,5,10)
)
$ErrorActionPreference='Stop'
$repo=Split-Path $PSScriptRoot -Parent
$version=((Select-String -LiteralPath "$repo/gradle.properties" -Pattern '^mod_version=').Line -split '=',2)[1]
$jar="$repo/build/libs/iron-age-architecture-$version.jar"
$probe="$repo/build/probe/architecture-probe.jar"
$playerHash=(Get-FileHash -LiteralPath $jar).Hash.ToLowerInvariant()
$probeHash=(Get-FileHash -LiteralPath $probe).Hash.ToLowerInvariant()
if(Test-Path -LiteralPath $Root){throw 'Use a fresh matrix folder; earlier attempts are retained'}
New-Item -ItemType Directory -Path $Root | Out-Null
$rows=[Collections.Generic.List[object]]::new()
function Save-Matrix([bool]$passed,[string]$failure='') {
 [pscustomobject]@{Passed=$passed;Failure=$failure;PlayerSha256=$playerHash;ProbeSha256=$probeHash;Cases=@($rows.ToArray())} |
  ConvertTo-Json -Depth 12 | Set-Content -LiteralPath "$Root/matrix-result.json"
}
foreach($weatherMode in $Weather){foreach($players in $Clients){foreach($layout in @('together','spread')){
 $name="$weatherMode-$players-$layout"
 $caseRoot=Join-Path $Root $name
 try {
  if((Get-FileHash -LiteralPath $jar).Hash.ToLowerInvariant() -ne $playerHash -or (Get-FileHash -LiteralPath $probe).Hash.ToLowerInvariant() -ne $probeHash){throw 'The candidate changed during qualification'}
  Write-Output "Starting $name"
  $parameters=@{Root=$caseRoot;SourceWorld=$(if($weatherMode -eq 'on'){$SnowWorld}else{$DryWorld});Clients=$players;Layout=$layout;Port=25679;PlayerJar=$jar;ProbeJar=$probe}
  # Keep vanilla snowfall, biome changes and thaw timing identical in both arms.
  $parameters.RoofSnow=$true
  $parameters.GcLog=$true
  if($weatherMode -eq 'off'){$parameters.SnowDisabled=$true}
  $output=& "$PSScriptRoot/invoke-multiplayer-probe.ps1" @parameters
  $output | Set-Content -LiteralPath "$caseRoot/runner-output.txt"
  $ownership=& node "$PSScriptRoot/audit-roof-snow.cjs" "$caseRoot/server/world"
  $ownershipCode=$LASTEXITCODE
  $ownership | Set-Content -LiteralPath "$caseRoot/snow-audit.json"
  if($ownershipCode -ne 0){throw 'Saved snow ownership audit failed'}
  $result=Get-Content -LiteralPath "$caseRoot/server-result.json" -Raw | ConvertFrom-Json
  $rows.Add([pscustomobject]@{Name=$name;Passed=$result.passed;PerformancePassed=$result.steadyPerformanceTargetMet;Phases=$result.phases;SnowTransitions=$result.snowTransitions;SnowBytes=$result.snowBytes;MaxSnowWorkMs=$result.maxSnowWorkMs})
  Save-Matrix $false
  Write-Output "Completed $name"
 }catch{
  Save-Matrix $false "$name : $($_.Exception.Message)"
  throw
 }
}}}
Save-Matrix $true
Write-Output 'Completed the roof weather matrix'
