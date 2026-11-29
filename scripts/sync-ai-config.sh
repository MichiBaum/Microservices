#!/usr/bin/env bash
# Synchronizes relative symlinks and thin shims from the .ai/ Single Source of Truth (Linux/macOS/WSL).
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PROJECT_ROOT="$(cd "${SCRIPT_DIR}/.." && pwd)"
cd "${PROJECT_ROOT}"

if [ -d ".git" ]; then
  git config core.symlinks true
fi

link_rel() {
  local link_path="$1"
  local target_path="$2"
  mkdir -p "$(dirname "${link_path}")"
  rm -rf "${link_path}"
  ln -s "${target_path}" "${link_path}"
  echo "[LINKED] ${link_path} -> ${target_path}"
}

# 1. Universal / Root files
link_rel "AGENTS.md" ".ai/AGENTS.md"
link_rel "CLAUDE.md" ".ai/AGENTS.md"
link_rel "GEMINI.md" ".ai/AGENTS.md"
link_rel ".cursorrules" ".ai/AGENTS.md"
link_rel ".aiignore" ".ai/.aiignore"
link_rel ".geminiignore" ".ai/.aiignore"
link_rel ".cursorignore" ".ai/.aiignore"

# 2. JetBrains Junie (.junie/)
link_rel ".junie/AGENTS.md" "../.ai/AGENTS.md"
link_rel ".junie/agents" "../.ai/agents"
link_rel ".junie/commands" "../.ai/commands"
link_rel ".junie/skills" "../.ai/skills"

# 3. Claude Code (.claude/)
link_rel ".claude/agents" "../.ai/agents"
link_rel ".claude/commands" "../.ai/commands"
link_rel ".claude/skills" "../.ai/skills"

# 4. Gemini CLI (.gemini/)
link_rel ".gemini/agents" "../.ai/agents"
link_rel ".gemini/skills" "../.ai/skills"

# 5. Google Antigravity & Open Agent Standard (.agents/ and legacy .agent/)
link_rel ".agents/agents" "../.ai/agents"
link_rel ".agents/workflows" "../.ai/commands"
link_rel ".agents/skills" "../.ai/skills"
link_rel ".agent/AGENTS.md" "../.ai/AGENTS.md"
link_rel ".agent/agents" "../.ai/agents"
link_rel ".agent/workflows" "../.ai/commands"
link_rel ".agent/skills" "../.ai/skills"

# 6. Cursor IDE (.cursor/)
link_rel ".cursor/agents" "../.ai/agents"
link_rel ".cursor/commands" "../.ai/commands"
link_rel ".cursor/skills" "../.ai/skills"

# 7. GitHub Copilot (.github/)
link_rel ".github/copilot-instructions.md" "../.ai/AGENTS.md"
link_rel ".github/skills" "../.ai/skills"

mkdir -p ".github/agents" ".github/prompts" ".gemini/commands"
find ".github/agents" -maxdepth 1 -mindepth 1 -exec rm -rf {} +
find ".github/prompts" -maxdepth 1 -mindepth 1 -exec rm -rf {} +
find ".gemini/commands" -maxdepth 1 -mindepth 1 -exec rm -rf {} +

for agent_md in .ai/agents/*.md; do
  base="$(basename "${agent_md}" .md)"
  link_rel ".github/agents/${base}.agent.md" "../../.ai/agents/${base}.md"
done

for cmd_md in .ai/commands/*.md; do
  base="$(basename "${cmd_md}" .md)"
  link_rel ".github/prompts/${base}.prompt.md" "../../.ai/commands/${base}.md"

  desc="$(awk '/^---$/{f=!f; next} f && /^description:/{sub(/^description:[[:space:]]*/, ""); gsub(/^["'\'']|["'\'']$/, ""); print; exit}' "${cmd_md}")"
  if [ -z "${desc}" ]; then
    desc="Run ${base} workflow command."
  fi
  desc="${desc//\\/\\\\}"
  desc="${desc//\"/\\\"}"

  cat > ".gemini/commands/${base}.toml" <<EOF
# Auto-generated shim -> Single Source of Truth: .ai/commands/${base}.md
description = "${desc}"
prompt = """
@{.ai/commands/${base}.md}

{{args}}
"""
EOF
  echo "[SHIMMED] .gemini/commands/${base}.toml -> .ai/commands/${base}.md"
done

# 8. OpenCode CLI (.opencode/)
link_rel ".opencode/agents" "../.ai/agents"
link_rel ".opencode/commands" "../.ai/commands"
link_rel ".opencode/skills" "../.ai/skills"

echo "AI Configuration Sync Complete."
