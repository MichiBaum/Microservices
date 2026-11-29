<#
.SYNOPSIS
  Synchronizes and verifies relative symlinks and thin shims from the .ai/ Single Source of Truth.

.DESCRIPTION
  Maintains the .ai/ Single Source of Truth + Symlink/Shim Architecture across:
  - Root universal files (AGENTS.md, CLAUDE.md, GEMINI.md, .cursorrules, .aiignore, .geminiignore, .cursorignore)
  - JetBrains Junie (.junie/)
  - Claude Code (.claude/)
  - Gemini CLI (.gemini/ including .toml command shims)
  - Google Antigravity & Open Agent Standard (.agents/ and legacy .agent/)
  - Cursor IDE (.cursor/)
  - GitHub Copilot (.github/ including *.agent.md and *.prompt.md relative symlinks)
  - OpenCode CLI (.opencode/)

.EXAMPLE
  .\scripts\sync-ai-config.ps1
  .\scripts\sync-ai-config.ps1 -VerifyOnly
#>
[CmdletBinding()]
param (
  [string]$ProjectRoot,
  [switch]$VerifyOnly
)

$ErrorActionPreference = 'Stop'

if (-not $ProjectRoot) {
  if ($PSScriptRoot) {
    $ProjectRoot = Split-Path -Path $PSScriptRoot -Parent
  } else {
    $ProjectRoot = (Get-Location).Path
  }
}
$ProjectRoot = [System.IO.Path]::GetFullPath($ProjectRoot).TrimEnd('\', '/')
$AiDir = Join-Path $ProjectRoot '.ai'

if (-not (Test-Path -LiteralPath $AiDir)) {
  throw "Canonical .ai directory not found at: $AiDir"
}

$isWindowsHost = ($env:OS -eq 'Windows_NT')
$utf8NoBom = [System.Text.UTF8Encoding]::new($false)

# Ensure Git tracks native symlinks in this repository
if (-not $VerifyOnly -and (Test-Path -LiteralPath (Join-Path $ProjectRoot '.git'))) {
  git -C $ProjectRoot 'config' 'core.symlinks' 'true'
}

$script:createdCount = 0
$script:unchangedCount = 0
$script:errorCount = 0

function Remove-ExistingPathSafely {
  param(
    [Parameter(Mandatory = $true)][string]$Path
  )
  $item = Get-Item -LiteralPath $Path -Force -ErrorAction SilentlyContinue
  if ($null -eq $item) { return }

  $isDir = ($item.Attributes -band [System.IO.FileAttributes]::Directory) -ne 0
  $isReparse = ($item.Attributes -band [System.IO.FileAttributes]::ReparsePoint) -ne 0

  if ($isDir -and $isReparse) {
    [System.IO.Directory]::Delete($Path)
  } elseif ($isDir) {
    Remove-Item -LiteralPath $Path -Recurse -Force
  } else {
    [System.IO.File]::Delete($Path)
  }
}

function Set-RelativeSymlink {
  param(
    [Parameter(Mandatory = $true)][string]$RelativeLinkPath,
    [Parameter(Mandatory = $true)][string]$RelativeTarget,
    [Parameter(Mandatory = $true)][bool]$IsDirectory
  )

  $fullLinkPath = Join-Path $ProjectRoot ($RelativeLinkPath -replace '/', [System.IO.Path]::DirectorySeparatorChar)
  $parentDir = Split-Path -Path $fullLinkPath -Parent
  $expectedNormalized = ($RelativeTarget -replace '\\', '/')
  $expectedResolved = [System.IO.Path]::GetFullPath((Join-Path $parentDir ($RelativeTarget -replace '/', [System.IO.Path]::DirectorySeparatorChar))).TrimEnd('\', '/')

  if (-not (Test-Path -LiteralPath $expectedResolved)) {
    Write-Error "Target does not exist for $RelativeLinkPath -> $RelativeTarget (resolved: $expectedResolved)"
    $script:errorCount++
    return
  }

  $existing = Get-Item -LiteralPath $fullLinkPath -Force -ErrorAction SilentlyContinue
  if ($null -ne $existing -and $existing.LinkType -eq 'SymbolicLink') {
    $rawTarget = if ($existing.Target -is [array]) { $existing.Target[0] } else { [string]$existing.Target }
    $actualNormalized = ($rawTarget -replace '\\', '/')
    if ($actualNormalized -ceq $expectedNormalized) {
      $script:unchangedCount++
      return
    }
  }

  if ($VerifyOnly) {
    Write-Warning "[MISMATCH] $RelativeLinkPath is not a symlink to $RelativeTarget"
    $script:errorCount++
    return
  }

  if (-not (Test-Path -LiteralPath $parentDir)) {
    New-Item -ItemType Directory -Force -Path $parentDir | Out-Null
  }

  if ($null -ne $existing) {
    Remove-ExistingPathSafely -Path $fullLinkPath
  }

  if ($isWindowsHost) {
    $winTarget = $RelativeTarget -replace '/', '\'
    $mklinkFlag = if ($IsDirectory) { '/D ' } else { '' }
    $output = cmd /c "mklink $mklinkFlag""$fullLinkPath"" ""$winTarget"""
    if ($LASTEXITCODE -ne 0) {
      throw "Failed to create symlink '$RelativeLinkPath' -> '$winTarget' (ensure Windows Developer Mode is enabled): $output"
    }
  } else {
    $unixTarget = $RelativeTarget -replace '\\', '/'
    ln -sfn $unixTarget $fullLinkPath
    if ($LASTEXITCODE -ne 0) {
      throw "Failed to create symlink '$RelativeLinkPath' -> '$unixTarget'"
    }
  }

  $script:createdCount++
  Write-Output "[LINKED] $RelativeLinkPath -> $RelativeTarget"
}

function Get-FrontmatterDescription {
  param([Parameter(Mandatory = $true)][string]$MarkdownPath)
  $lines = [System.IO.File]::ReadAllLines($MarkdownPath, $utf8NoBom)
  if ($lines.Count -lt 3 -or $lines[0].Trim() -ne '---') {
    return "Run $([System.IO.Path]::GetFileNameWithoutExtension($MarkdownPath)) workflow command."
  }
  for ($i = 1; $i -lt $lines.Count; $i++) {
    $line = $lines[$i].Trim()
    if ($line -eq '---') { break }
    if ($line -match '^description:\s*(.+)$') {
      return $Matches[1].Trim().Trim('"', "'")
    }
  }
  return "Run $([System.IO.Path]::GetFileNameWithoutExtension($MarkdownPath)) workflow command."
}

# 1. Static Relative Symlinks (Root, Junie, Claude, Gemini, Antigravity, Cursor, Copilot, OpenCode)
$staticLinks = @(
  # Universal / Root files
  @{ Link = 'AGENTS.md';                    Target = '.ai/AGENTS.md';      IsDir = $false }
  @{ Link = 'CLAUDE.md';                    Target = '.ai/AGENTS.md';      IsDir = $false }
  @{ Link = 'GEMINI.md';                    Target = '.ai/AGENTS.md';      IsDir = $false }
  @{ Link = '.cursorrules';                 Target = '.ai/AGENTS.md';      IsDir = $false }
  @{ Link = '.aiignore';                    Target = '.ai/.aiignore';      IsDir = $false }
  @{ Link = '.geminiignore';                Target = '.ai/.aiignore';      IsDir = $false }
  @{ Link = '.cursorignore';                Target = '.ai/.aiignore';      IsDir = $false }

  # JetBrains Junie (.junie/)
  @{ Link = '.junie/AGENTS.md';             Target = '../.ai/AGENTS.md';   IsDir = $false }
  @{ Link = '.junie/agents';                Target = '../.ai/agents';      IsDir = $true  }
  @{ Link = '.junie/commands';              Target = '../.ai/commands';    IsDir = $true  }
  @{ Link = '.junie/skills';                Target = '../.ai/skills';      IsDir = $true  }

  # Claude Code (.claude/)
  @{ Link = '.claude/agents';               Target = '../.ai/agents';      IsDir = $true  }
  @{ Link = '.claude/commands';             Target = '../.ai/commands';    IsDir = $true  }
  @{ Link = '.claude/skills';               Target = '../.ai/skills';      IsDir = $true  }

  # Gemini CLI (.gemini/)
  @{ Link = '.gemini/agents';               Target = '../.ai/agents';      IsDir = $true  }
  @{ Link = '.gemini/skills';               Target = '../.ai/skills';      IsDir = $true  }

  # Google Antigravity & Open Agent Standard (.agents/ and legacy .agent/)
  @{ Link = '.agents/agents';               Target = '../.ai/agents';      IsDir = $true  }
  @{ Link = '.agents/workflows';            Target = '../.ai/commands';    IsDir = $true  }
  @{ Link = '.agents/skills';               Target = '../.ai/skills';      IsDir = $true  }
  @{ Link = '.agent/AGENTS.md';             Target = '../.ai/AGENTS.md';   IsDir = $false }
  @{ Link = '.agent/agents';                Target = '../.ai/agents';      IsDir = $true  }
  @{ Link = '.agent/workflows';             Target = '../.ai/commands';    IsDir = $true  }
  @{ Link = '.agent/skills';                Target = '../.ai/skills';      IsDir = $true  }

  # Cursor IDE (.cursor/)
  @{ Link = '.cursor/agents';               Target = '../.ai/agents';      IsDir = $true  }
  @{ Link = '.cursor/commands';             Target = '../.ai/commands';    IsDir = $true  }
  @{ Link = '.cursor/skills';               Target = '../.ai/skills';      IsDir = $true  }

  # GitHub Copilot (.github/)
  @{ Link = '.github/copilot-instructions.md'; Target = '../.ai/AGENTS.md'; IsDir = $false }
  @{ Link = '.github/skills';               Target = '../.ai/skills';      IsDir = $true  }

  # OpenCode CLI (.opencode/)
  @{ Link = '.opencode/agents';             Target = '../.ai/agents';      IsDir = $true  }
  @{ Link = '.opencode/commands';           Target = '../.ai/commands';    IsDir = $true  }
  @{ Link = '.opencode/skills';             Target = '../.ai/skills';      IsDir = $true  }
)

foreach ($entry in $staticLinks) {
  Set-RelativeSymlink -RelativeLinkPath $entry.Link -RelativeTarget $entry.Target -IsDirectory $entry.IsDir
}

# 2. GitHub Copilot Per-Agent Relative Symlinks (.github/agents/<name>.agent.md -> ../../.ai/agents/<name>.md)
$copilotAgentsDir = Join-Path $ProjectRoot '.github\agents'
if (-not $VerifyOnly -and -not (Test-Path -LiteralPath $copilotAgentsDir)) {
  New-Item -ItemType Directory -Force -Path $copilotAgentsDir | Out-Null
}
$canonicalAgents = Get-ChildItem -LiteralPath (Join-Path $AiDir 'agents') -Filter '*.md' -File
$expectedCopilotAgents = [System.Collections.Generic.HashSet[string]]::new([System.StringComparer]::OrdinalIgnoreCase)
foreach ($agentFile in $canonicalAgents) {
  $baseName = [System.IO.Path]::GetFileNameWithoutExtension($agentFile.Name)
  $copilotAgentName = "$baseName.agent.md"
  [void]$expectedCopilotAgents.Add($copilotAgentName)
  Set-RelativeSymlink -RelativeLinkPath ".github/agents/$copilotAgentName" -RelativeTarget "../../.ai/agents/$($agentFile.Name)" -IsDirectory $false
}
if ((Test-Path -LiteralPath $copilotAgentsDir) -and -not $VerifyOnly) {
  Get-ChildItem -LiteralPath $copilotAgentsDir -Force | Where-Object { -not $expectedCopilotAgents.Contains($_.Name) } | ForEach-Object {
    Remove-ExistingPathSafely -Path $_.FullName
    Write-Output "[PRUNED] .github/agents/$($_.Name)"
  }
}

# 3. GitHub Copilot Per-Command Prompt Relative Symlinks (.github/prompts/<name>.prompt.md -> ../../.ai/commands/<name>.md)
$copilotPromptsDir = Join-Path $ProjectRoot '.github\prompts'
if (-not $VerifyOnly -and -not (Test-Path -LiteralPath $copilotPromptsDir)) {
  New-Item -ItemType Directory -Force -Path $copilotPromptsDir | Out-Null
}
$canonicalCommands = Get-ChildItem -LiteralPath (Join-Path $AiDir 'commands') -Filter '*.md' -File
$expectedCopilotPrompts = [System.Collections.Generic.HashSet[string]]::new([System.StringComparer]::OrdinalIgnoreCase)
foreach ($cmdFile in $canonicalCommands) {
  $baseName = [System.IO.Path]::GetFileNameWithoutExtension($cmdFile.Name)
  $copilotPromptName = "$baseName.prompt.md"
  [void]$expectedCopilotPrompts.Add($copilotPromptName)
  Set-RelativeSymlink -RelativeLinkPath ".github/prompts/$copilotPromptName" -RelativeTarget "../../.ai/commands/$($cmdFile.Name)" -IsDirectory $false
}
if ((Test-Path -LiteralPath $copilotPromptsDir) -and -not $VerifyOnly) {
  Get-ChildItem -LiteralPath $copilotPromptsDir -Force | Where-Object { -not $expectedCopilotPrompts.Contains($_.Name) } | ForEach-Object {
    Remove-ExistingPathSafely -Path $_.FullName
    Write-Output "[PRUNED] .github/prompts/$($_.Name)"
  }
}

# 4. Gemini CLI Custom Command TOML Shims (.gemini/commands/<name>.toml -> @{.ai/commands/<name>.md})
$geminiCommandsDir = Join-Path $ProjectRoot '.gemini\commands'
if (-not $VerifyOnly -and -not (Test-Path -LiteralPath $geminiCommandsDir)) {
  New-Item -ItemType Directory -Force -Path $geminiCommandsDir | Out-Null
}
$expectedGeminiTomls = [System.Collections.Generic.HashSet[string]]::new([System.StringComparer]::OrdinalIgnoreCase)
foreach ($cmdFile in $canonicalCommands) {
  $baseName = [System.IO.Path]::GetFileNameWithoutExtension($cmdFile.Name)
  $tomlName = "$baseName.toml"
  [void]$expectedGeminiTomls.Add($tomlName)
  $tomlFullPath = Join-Path $geminiCommandsDir $tomlName
  $desc = (Get-FrontmatterDescription -MarkdownPath $cmdFile.FullName) -replace '\\', '\\\\' -replace '"', '\"'
  $expectedToml = @(
    "# Auto-generated shim -> Single Source of Truth: .ai/commands/$($cmdFile.Name)"
    "description = ""$desc"""
    'prompt = """'
    "@{.ai/commands/$($cmdFile.Name)}"
    ''
    '{{args}}'
    '"""'
    ''
  ) -join "`n"

  $currentToml = if (Test-Path -LiteralPath $tomlFullPath) { [System.IO.File]::ReadAllText($tomlFullPath, $utf8NoBom) } else { $null }
  if ($currentToml -ceq $expectedToml) {
    $script:unchangedCount++
  } elseif ($VerifyOnly) {
    Write-Warning "[MISMATCH] .gemini/commands/$tomlName is missing or out of sync"
    $script:errorCount++
  } else {
    [System.IO.File]::WriteAllText($tomlFullPath, $expectedToml, $utf8NoBom)
    $script:createdCount++
    Write-Output "[SHIMMED] .gemini/commands/$tomlName -> .ai/commands/$($cmdFile.Name)"
  }
}
if ((Test-Path -LiteralPath $geminiCommandsDir) -and -not $VerifyOnly) {
  Get-ChildItem -LiteralPath $geminiCommandsDir -Force | Where-Object { -not $expectedGeminiTomls.Contains($_.Name) } | ForEach-Object {
    Remove-ExistingPathSafely -Path $_.FullName
    Write-Output "[PRUNED] .gemini/commands/$($_.Name)"
  }
}

Write-Output "`nAI Configuration Sync Summary: Updated=$script:createdCount, UpToDate=$script:unchangedCount, Errors=$script:errorCount"
if ($script:errorCount -gt 0) {
  exit 1
}
