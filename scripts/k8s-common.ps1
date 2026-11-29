<#
.SYNOPSIS
  Shared service definitions and interactive selection helpers for Kubernetes deployment scripts.
#>

$K8sMicroservices = @(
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
)

function Select-K8sServicesByNumber {
  [CmdletBinding()]
  param(
    [Parameter()]
    [string[]]$AvailableServices = $K8sMicroservices,

    [Parameter()]
    [string[]]$PreselectedServices = @(),

    [Parameter()]
    [string]$ActionLabel = 'process'
  )

  Write-Host ""
  Write-Host "Select microservices to ${ActionLabel}:" -ForegroundColor Cyan
  for ($i = 0; $i -lt $AvailableServices.Count; $i++) {
    $svc = $AvailableServices[$i]
    $marker = if ($PreselectedServices -contains $svc) { '*' } else { ' ' }
    Write-Host ("  [{0,2}]{1} {2}" -f ($i + 1), $marker, $svc)
  }
  Write-Host ""

  while ($true) {
    $prompt = if ($PreselectedServices.Count -gt 0) {
      "Enter numbers/ranges (e.g. 1,4,7-9), 'all', press Enter to confirm (*), or 'q' to cancel"
    } else {
      "Enter numbers/ranges (e.g. 1,4,7-9), 'all', or press Enter to cancel"
    }
    $rawInput = Read-Host -Prompt $prompt

    if ($null -eq $rawInput) {
      if ($PreselectedServices.Count -gt 0) {
        return @($AvailableServices | Where-Object { $PreselectedServices -contains $_ })
      }
      return @()
    }

    $trimmed = $rawInput.Trim()
    if ($trimmed -match '^(q|quit|esc|cancel)$') {
      return @()
    }

    if ([string]::IsNullOrWhiteSpace($trimmed)) {
      if ($PreselectedServices.Count -gt 0) {
        return @($AvailableServices | Where-Object { $PreselectedServices -contains $_ })
      }
      return @()
    }

    if ($trimmed -match '^(all|\*)$') {
      return @($AvailableServices)
    }

    $chosenSet = [System.Collections.Generic.HashSet[string]]::new([System.StringComparer]::OrdinalIgnoreCase)
    $tokens = $trimmed -split '[,\s]+' | Where-Object { $_ -ne '' }
    $hasInvalidToken = $false

    foreach ($token in $tokens) {
      if ($token -match '^(\d+)-(\d+)$') {
        $startIdx = [int]$Matches[1]
        $endIdx = [int]$Matches[2]
        if ($startIdx -lt 1 -or $endIdx -gt $AvailableServices.Count -or $startIdx -gt $endIdx) {
          Write-Host "Invalid range '$token'. Valid service numbers are 1-$($AvailableServices.Count)." -ForegroundColor Yellow
          $hasInvalidToken = $true
          break
        }
        for ($n = $startIdx; $n -le $endIdx; $n++) {
          $null = $chosenSet.Add($AvailableServices[$n - 1])
        }
      } elseif ($token -match '^(\d+)$') {
        $idx = [int]$Matches[1]
        if ($idx -lt 1 -or $idx -gt $AvailableServices.Count) {
          Write-Host "Invalid number '$token'. Valid service numbers are 1-$($AvailableServices.Count)." -ForegroundColor Yellow
          $hasInvalidToken = $true
          break
        }
        $null = $chosenSet.Add($AvailableServices[$idx - 1])
      } elseif ($AvailableServices -contains $token) {
        $null = $chosenSet.Add($token)
      } else {
        Write-Host "Unrecognized entry '$token'. Enter numbers (1-$($AvailableServices.Count)), ranges (e.g. 2-5), or 'all'." -ForegroundColor Yellow
        $hasInvalidToken = $true
        break
      }
    }

    if (-not $hasInvalidToken) {
      return @($AvailableServices | Where-Object { $chosenSet.Contains($_) })
    }

    if ([Console]::IsInputRedirected) {
      throw "Invalid service selection input: '$trimmed'."
    }
  }
}

function Select-K8sServicesInteractively {
  [CmdletBinding()]
  param(
    [Parameter()]
    [string[]]$AvailableServices = $K8sMicroservices,

    [Parameter()]
    [string[]]$PreselectedServices = @(),

    [Parameter()]
    [string]$ActionLabel = 'process'
  )

  $canUseRawConsole = $false
  if ([Environment]::UserInteractive -and -not [Console]::IsInputRedirected -and -not [Console]::IsOutputRedirected) {
    try {
      $null = [Console]::CursorTop
      $winWidth = [Console]::WindowWidth
      $bufHeight = [Console]::BufferHeight
      if ($Host.Name -ne 'Windows PowerShell ISE Host' -and $winWidth -ge 20 -and $bufHeight -gt ($AvailableServices.Count + 2)) {
        $canUseRawConsole = $true
      }
    } catch {
      $canUseRawConsole = $false
    }
  }

  if (-not $canUseRawConsole) {
    return @(Select-K8sServicesByNumber -AvailableServices $AvailableServices -PreselectedServices $PreselectedServices -ActionLabel $ActionLabel)
  }

  $count = $AvailableServices.Count
  $selected = New-Object bool[] $count
  for ($i = 0; $i -lt $count; $i++) {
    if ($PreselectedServices -contains $AvailableServices[$i]) {
      $selected[$i] = $true
    }
  }

  Write-Host ""
  Write-Host "Select microservices to $ActionLabel" -ForegroundColor Cyan
  Write-Host "  [Up/Down] Move   [Space] Toggle   [A] Toggle All   [Enter] Confirm   [Esc/Q] Cancel" -ForegroundColor DarkGray

  for ($i = 0; $i -lt ($count + 1); $i++) {
    Write-Host ""
  }

  $menuTop = [Console]::CursorTop - ($count + 1)
  if ($menuTop -lt 0) {
    return @(Select-K8sServicesByNumber -AvailableServices $AvailableServices -PreselectedServices $PreselectedServices -ActionLabel $ActionLabel)
  }

  $cursor = 0
  $cancelled = $false
  $prevCursorVisible = $true
  $cursorVisibilityChanged = $false

  try {
    try {
      $prevCursorVisible = [Console]::CursorVisible
      [Console]::CursorVisible = $false
      $cursorVisibilityChanged = $true
    } catch {
      $cursorVisibilityChanged = $false
    }

    while ($true) {
      $width = [Math]::Max(20, [Console]::WindowWidth - 1)
      $checkedCount = 0

      for ($i = 0; $i -lt $count; $i++) {
        if ($selected[$i]) {
          $checkedCount++
        }
        $pointer = if ($i -eq $cursor) { '>' } else { ' ' }
        $checkbox = if ($selected[$i]) { '[x]' } else { '[ ]' }
        $line = " $pointer $checkbox $($AvailableServices[$i])"
        if ($line.Length -gt $width) {
          $line = $line.Substring(0, $width)
        } else {
          $line = $line.PadRight($width)
        }

        [Console]::SetCursorPosition(0, $menuTop + $i)
        if ($i -eq $cursor) {
          Write-Host $line -NoNewline -ForegroundColor Cyan
        } elseif ($selected[$i]) {
          Write-Host $line -NoNewline -ForegroundColor Green
        } else {
          Write-Host $line -NoNewline
        }
      }

      $footer = "   Selected: $checkedCount/$count"
      if ($footer.Length -gt $width) {
        $footer = $footer.Substring(0, $width)
      } else {
        $footer = $footer.PadRight($width)
      }
      [Console]::SetCursorPosition(0, $menuTop + $count)
      Write-Host $footer -NoNewline -ForegroundColor DarkGray

      $keyInfo = [Console]::ReadKey($true)
      switch ($keyInfo.Key) {
        'UpArrow' {
          $cursor = ($cursor - 1 + $count) % $count
        }
        'K' {
          $cursor = ($cursor - 1 + $count) % $count
        }
        'DownArrow' {
          $cursor = ($cursor + 1) % $count
        }
        'J' {
          $cursor = ($cursor + 1) % $count
        }
        'Spacebar' {
          $selected[$cursor] = -not $selected[$cursor]
        }
        'A' {
          $shouldSelectAll = ($checkedCount -lt $count)
          for ($i = 0; $i -lt $count; $i++) {
            $selected[$i] = $shouldSelectAll
          }
        }
        'Enter' {
          break
        }
        'Escape' {
          $cancelled = $true
          break
        }
        'Q' {
          $cancelled = $true
          break
        }
      }

      if ($keyInfo.Key -eq 'Enter' -or $cancelled) {
        break
      }
    }
  } finally {
    try {
      [Console]::SetCursorPosition(0, $menuTop + $count + 1)
      Write-Host ""
    } catch {}

    if ($cursorVisibilityChanged) {
      try {
        [Console]::CursorVisible = $prevCursorVisible
      } catch {}
    }
  }

  if ($cancelled) {
    return @()
  }

  $result = for ($i = 0; $i -lt $count; $i++) {
    if ($selected[$i]) {
      $AvailableServices[$i]
    }
  }
  return @($result)
}

function Resolve-TargetK8sServices {
  [CmdletBinding()]
  param(
    [Parameter()]
    [switch]$Partial,

    [Parameter()]
    [string[]]$Services,

    [Parameter()]
    [string[]]$AvailableServices = $K8sMicroservices,

    [Parameter()]
    [string]$ActionLabel = 'process'
  )

  $normalizedServices = @()
  if ($null -ne $Services -and $Services.Count -gt 0) {
    $requestedSet = [System.Collections.Generic.HashSet[string]]::new([System.StringComparer]::OrdinalIgnoreCase)
    foreach ($svc in $Services) {
      if (-not [string]::IsNullOrWhiteSpace($svc)) {
        $null = $requestedSet.Add($svc.Trim())
      }
    }
    $normalizedServices = @($AvailableServices | Where-Object { $requestedSet.Contains($_) })
  }

  if ($Partial) {
    return @(Select-K8sServicesInteractively -AvailableServices $AvailableServices -PreselectedServices $normalizedServices -ActionLabel $ActionLabel)
  }

  if ($normalizedServices.Count -gt 0) {
    return @($normalizedServices)
  }

  return @($AvailableServices)
}
