#!/usr/bin/env bash
set -euo pipefail

ENCRYPTED_ONLY=false
if [ "${1:-}" = "--encrypted-only" ]; then
    ENCRYPTED_ONLY=true
    shift
fi

AGENT_SOCK="${SSH_AUTH_SOCK:-${HOME}/.ssh/agent.sock}"
export SSH_AUTH_SOCK="${AGENT_SOCK}"

# Ensure ssh-agent is running on SSH_AUTH_SOCK
agent_status=0
ssh-add -l >/dev/null 2>&1 || agent_status=$?
if [ "${agent_status}" -eq 2 ]; then
    rm -f "${SSH_AUTH_SOCK}"
    mkdir -p "$(dirname "${SSH_AUTH_SOCK}")"
    chmod 0700 "$(dirname "${SSH_AUTH_SOCK}")"
    ssh-agent -a "${SSH_AUTH_SOCK}" >/dev/null
fi

declare -a candidate_keys=()

if [ "$#" -gt 0 ]; then
    if [ "$1" = "--all" ]; then
        while IFS= read -r -d '' f; do
            candidate_keys+=("$f")
        done < <(find "${HOME}/.ssh" -maxdepth 2 -type f ! -name "*.pub" ! -name "known_hosts*" ! -name "config" ! -name "authorized_keys*" -print0 2>/dev/null | sort -z)
    else
        for k in "$@"; do
            case "$k" in
                "~/"*) candidate_keys+=("${HOME}/${k#"~/"}") ;;
                /*)    candidate_keys+=("$k") ;;
                *)
                    if [ -f "$k" ]; then
                        candidate_keys+=("$k")
                    else
                        candidate_keys+=("${HOME}/.ssh/$k")
                    fi
                    ;;
            esac
        done
    fi
elif [ -n "${SSH_KEYS:-}" ]; then
    IFS=', ' read -r -a raw_keys <<< "${SSH_KEYS}"
    for k in "${raw_keys[@]}"; do
        [ -z "$k" ] && continue
        case "$k" in
            "~/"*) candidate_keys+=("${HOME}/${k#"~/"}") ;;
            /*)    candidate_keys+=("$k") ;;
            *)     candidate_keys+=("${HOME}/.ssh/$k") ;;
        esac
    done
else
    if [ -d "/workspace/ansible/inventory" ]; then
        while IFS= read -r raw_path; do
            [ -z "${raw_path}" ] && continue
            clean_path="${raw_path%\"}"
            clean_path="${clean_path#\"}"
            clean_path="${clean_path%\'}"
            clean_path="${clean_path#\'}"
            case "${clean_path}" in
                "~/"*) candidate_keys+=("${HOME}/${clean_path#"~/"}") ;;
                *)     candidate_keys+=("${clean_path}") ;;
            esac
        done < <((grep -RhoE 'ansible_ssh_private_key_file:[[:space:]]*[^[:space:]#]+' /workspace/ansible/inventory 2>/dev/null || true) | sed -E 's/^ansible_ssh_private_key_file:[[:space:]]*//' | sort -u)
    fi

    if [ "${#candidate_keys[@]}" -eq 0 ]; then
        for default_key in "${HOME}/.ssh/id_ed25519" "${HOME}/.ssh/id_ecdsa" "${HOME}/.ssh/id_rsa"; do
            [ -f "${default_key}" ] && candidate_keys+=("${default_key}")
        done
    fi
fi

loaded_keys="$(ssh-add -l 2>/dev/null || true)"
declare -a keys_to_add=()
declare -A seen_keys=()

for key_path in "${candidate_keys[@]}"; do
    [ -f "${key_path}" ] || continue
    [ -n "${seen_keys[${key_path}]:-}" ] && continue
    seen_keys["${key_path}"]=1

    if ! head -n 1 "${key_path}" 2>/dev/null | grep -qE '^-----BEGIN .*PRIVATE KEY-----[[:space:]]*$'; then
        continue
    fi

    if [ -f "${key_path}.pub" ]; then
        fp="$(ssh-keygen -lf "${key_path}.pub" 2>/dev/null | awk '{print $2}')"
        if [ -n "${fp}" ] && printf '%s\n' "${loaded_keys}" | grep -qF "${fp}"; then
            continue
        fi
    fi

    if [ "${ENCRYPTED_ONLY}" = "true" ]; then
        if ssh-keygen -y -P "" -f "${key_path}" >/dev/null 2>&1; then
            continue
        fi
    fi

    keys_to_add+=("${key_path}")
done

if [ "${#keys_to_add[@]}" -eq 0 ]; then
    exit 0
fi

exec ssh-add "${keys_to_add[@]}"
