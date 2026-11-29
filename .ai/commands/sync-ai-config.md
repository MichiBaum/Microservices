---
name: sync-ai-config
description: Synchronize and verify all relative AI symlinks and shims from .ai/ Single Source of Truth.
---
Synchronize all AI assistant relative symlinks and format shims against `.ai/` (the Single Source of Truth):
- On Windows (PowerShell): execute `.\scripts\sync-ai-config.ps1` from the repository root (pass `-VerifyOnly` to check without modifying).
- On Linux/macOS/WSL: execute `./scripts/sync-ai-config.sh` from the repository root.
Verify that the script exits with code `0` and all links resolve cleanly.
