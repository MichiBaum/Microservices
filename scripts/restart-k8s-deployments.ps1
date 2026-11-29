<#
.SYNOPSIS
  Restart Kubernetes microservices deployments in the "microservices" namespace.

.DESCRIPTION
  Triggers a rollout restart for deployments in the "microservices" namespace.
  Restarts all deployments by default, or a selected subset when -Partial or -Services is specified.

.PARAMETER Partial
  When set, opens an interactive selector so the executor can choose which services to restart.

.PARAMETER Services
  Optional list of specific services to restart (or pre-select when combined with -Partial).

.EXAMPLE
  .\scripts\restart-k8s-deployments.ps1

.EXAMPLE
  .\scripts\restart-k8s-deployments.ps1 -Partial

.EXAMPLE
  .\scripts\restart-k8s-deployments.ps1 -Services chess-service,gateway-service
#>
[CmdletBinding(SupportsShouldProcess)]
param(
  [Parameter(HelpMessage = "Interactively select which microservices to restart")]
  [switch]$Partial,

  [Parameter(HelpMessage = "Specific microservices to restart")]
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

$targetServices = @(Resolve-TargetK8sServices -Partial:$Partial -Services $Services -ActionLabel 'restart')

if ($targetServices.Count -eq 0) {
  Write-Warning "No microservices selected. Skipping rollout restarts."
  return
}

$restartedCount = 0
foreach ($svc in $targetServices) {
  if ($PSCmdlet.ShouldProcess("deployment/$svc (namespace: microservices)", "Rollout restart")) {
    Write-Host "Restarting $svc..."
    kubectl rollout restart "deployment/$svc" -n microservices
    if ($LASTEXITCODE -ne 0) {
      throw "kubectl rollout restart failed for '$svc' with exit code $LASTEXITCODE."
    }
    $restartedCount++
  }
}

if ($WhatIfPreference) {
  Write-Host "WhatIf: $($targetServices.Count)/$($K8sMicroservices.Count) deployment(s) targeted for rollout restart."
} else {
  Write-Host "Triggered rollout restart for $restartedCount/$($K8sMicroservices.Count) deployment(s)."
}