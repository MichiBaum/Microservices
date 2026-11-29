<#
.SYNOPSIS
  Update Kubernetes deployment images for microservices to a specified version.

.DESCRIPTION
  Sets the container image tag for deployments in the "microservices" namespace
  to docker.io/70131370/<service>:<version>. Updates all deployments by default,
  or a selected subset when -Partial or -Services is specified.

.PARAMETER Version
  Version tag to set, e.g. 1.1.0.

.PARAMETER Partial
  When set, opens an interactive selector so the executor can choose which services to update.

.PARAMETER Services
  Optional list of specific services to update (or pre-select when combined with -Partial).

.EXAMPLE
  .\scripts\update-k8s-images.ps1 -Version 1.1.0
  .\scripts\update-k8s-images.ps1 1.1.0

.EXAMPLE
  .\scripts\update-k8s-images.ps1 -Version 1.1.0 -Partial

.EXAMPLE
  .\scripts\update-k8s-images.ps1 -Version 1.1.0 -Services chess-service,gateway-service
#>
[CmdletBinding(SupportsShouldProcess)]
param(
  [Parameter(Mandatory = $true, Position = 0, HelpMessage = "Version tag to set, e.g. 1.1.0")]
  [ValidateNotNullOrEmpty()]
  [string]$Version,

  [Parameter(HelpMessage = "Interactively select which microservices to update")]
  [switch]$Partial,

  [Parameter(HelpMessage = "Specific microservices to update")]
  [ValidateSet(
    'authentication-service',
    'usermanagement-service',
    'registry-service',
    'admin-service',
    'chess-service',
    'fitness-service',
    'music-service',
    'vpn-service',
    'gateway-service',
    'website-service'
  )]
  [string[]]$Services
)

$ErrorActionPreference = 'Stop'

. (Join-Path $PSScriptRoot 'k8s-common.ps1')

$targetServices = @(Resolve-TargetK8sServices -Partial:$Partial -Services $Services -ActionLabel "update to version $Version")

if ($targetServices.Count -eq 0) {
  Write-Warning "No microservices selected. Skipping image updates."
  return
}

$updatedCount = 0
foreach ($svc in $targetServices) {
  $imageRef = "docker.io/70131370/${svc}:${Version}"
  if ($PSCmdlet.ShouldProcess("deployment/$svc (namespace: microservices)", "Set image to $imageRef")) {
    Write-Host "Updating $svc to version $Version..."
    kubectl set image "deployment/$svc" -n microservices "$svc=$imageRef"
    if ($LASTEXITCODE -ne 0) {
      throw "kubectl set image failed for '$svc' with exit code $LASTEXITCODE."
    }
    $updatedCount++
  }
}

if ($WhatIfPreference) {
  Write-Host "WhatIf: $($targetServices.Count)/$($K8sMicroservices.Count) deployment(s) targeted for version $Version."
} else {
  Write-Host "Updated $updatedCount/$($K8sMicroservices.Count) deployment(s) to version $Version."
}