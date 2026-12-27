#!/usr/bin/env bash
# Loads passphrase-protected SSH private keys into the container-local ssh-agent
# ($SSH_AUTH_SOCK), auto-discovering configured keys from ANSIBLE_CONFIG, Ansible
# inventories, and optional k0sctl.yaml manifests while skipping already-loaded keys.
set -euo pipefail

ENCRYPTED_ONLY=false
if [[ "${1:-}" == "--encrypted-only" ]]; then
    ENCRYPTED_ONLY=true
    shift
fi

AGENT_SOCK="${SSH_AUTH_SOCK:-${HOME}/.ssh/agent.sock}"
export SSH_AUTH_SOCK="${AGENT_SOCK}"

# Ensure ssh-agent is running on SSH_AUTH_SOCK
agent_status=0
ssh-add -l >/dev/null 2>&1 || agent_status=$?
if [[ "${agent_status}" -eq 2 ]]; then
    rm -f "${SSH_AUTH_SOCK}"
    mkdir -p "$(dirname "${SSH_AUTH_SOCK}")"
    chmod 0700 "$(dirname "${SSH_AUTH_SOCK}")"
    ssh-agent -a "${SSH_AUTH_SOCK}" >/dev/null
fi

normalize_key_path() {
    local raw="$1"
    raw="${raw%\"}"
    raw="${raw#\"}"
    raw="${raw%\'}"
    raw="${raw#\'}"
    [[ -z "${raw}" ]] && return 0
    case "${raw}" in
        "~/"*) printf '%s\n' "${HOME}/${raw#"~/"}" ;;
        /*)    printf '%s\n' "${raw}" ;;
        *)
            if [[ -f "${raw}" ]]; then
                printf '%s\n' "${raw}"
            else
                printf '%s\n' "${HOME}/.ssh/${raw}"
            fi
            ;;
    esac
}

declare -a candidate_keys=()

if [[ "$#" -gt 0 ]]; then
    if [[ "$1" == "--all" ]]; then
        while IFS= read -r -d '' f; do
            candidate_keys+=("$f")
        done < <(find "${HOME}/.ssh" -maxdepth 2 -type f ! -name "*.pub" ! -name "known_hosts*" ! -name "config" ! -name "authorized_keys*" ! -name "*.sock" -print0 2>/dev/null | sort -z)
    else
        for k in "$@"; do
            resolved="$(normalize_key_path "$k")"
            [[ -n "${resolved}" ]] && candidate_keys+=("${resolved}")
        done
    fi
elif [[ -n "${SSH_KEYS:-}" ]]; then
    IFS=', ' read -r -a raw_keys <<< "${SSH_KEYS}"
    for k in "${raw_keys[@]}"; do
        resolved="$(normalize_key_path "$k")"
        [[ -n "${resolved}" ]] && candidate_keys+=("${resolved}")
    done
else
    # 1. Discover private_key_file from ansible.cfg
    ansible_cfg="${ANSIBLE_CONFIG:-}"
    if [[ -z "${ansible_cfg}" || ! -f "${ansible_cfg}" ]]; then
        for fallback_cfg in "./ansible/ansible.cfg" "./ansible.cfg" "/workspace/iac/ansible/ansible.cfg" "/workspace/iac/ansible.cfg"; do
            if [[ -f "${fallback_cfg}" ]]; then
                ansible_cfg="${fallback_cfg}"
                break
            fi
        done
    fi

    if [[ -n "${ansible_cfg}" && -f "${ansible_cfg}" ]]; then
        while IFS= read -r cfg_key; do
            resolved="$(normalize_key_path "${cfg_key}")"
            [[ -n "${resolved}" ]] && candidate_keys+=("${resolved}")
        done < <(awk -F'=' '/^[[:space:]]*private_key_file[[:space:]]*=/ {
            val = $2
            sub(/[[:space:]]*[#;].*$/, "", val)
            gsub(/^[[:space:]]+|[[:space:]]+$/, "", val)
            if (val != "") print val
        }' "${ansible_cfg}")
    fi

    # 2. Discover ansible_ssh_private_key_file from Ansible inventories
    declare -a inv_dirs=()
    if [[ -n "${ansible_cfg}" && -f "${ansible_cfg}" ]]; then
        inv_dirs+=("$(dirname "${ansible_cfg}")/inventory")
    fi
    inv_dirs+=("./ansible/inventory" "./inventory" "/workspace/iac/ansible/inventory" "/workspace/iac/inventory")

    for inv_dir in "${inv_dirs[@]}"; do
        [[ -d "${inv_dir}" ]] || continue
        while IFS= read -r raw_path; do
            resolved="$(normalize_key_path "${raw_path}")"
            [[ -n "${resolved}" ]] && candidate_keys+=("${resolved}")
        done < <((grep -RhoE 'ansible_ssh_private_key_file:[[:space:]]*[^[:space:]#]+' "${inv_dir}" 2>/dev/null || true) | sed -E 's/^ansible_ssh_private_key_file:[[:space:]]*//' | sort -u)
    done

    # 3. Discover keyPath from k0sctl.yaml if present
    for k0s_cfg in "../kubernetes/k0sctl.yaml" "/workspace/kubernetes/k0sctl.yaml"; do
        [[ -f "${k0s_cfg}" ]] || continue
        while IFS= read -r raw_path; do
            resolved="$(normalize_key_path "${raw_path}")"
            [[ -n "${resolved}" ]] && candidate_keys+=("${resolved}")
        done < <((grep -oE 'keyPath:[[:space:]]*[^[:space:]#]+' "${k0s_cfg}" 2>/dev/null || true) | sed -E 's/^keyPath:[[:space:]]*//' | sort -u)
    done

    # 4. Standard default SSH key names fallback
    if [[ "${#candidate_keys[@]}" -eq 0 ]]; then
        for default_key in "${HOME}/.ssh/id_ed25519" "${HOME}/.ssh/id_ecdsa" "${HOME}/.ssh/id_rsa"; do
            [[ -f "${default_key}" ]] && candidate_keys+=("${default_key}")
        done
    fi
fi

loaded_keys="$(ssh-add -l 2>/dev/null || true)"
declare -a keys_to_add=()
declare -A seen_keys=()

for key_path in "${candidate_keys[@]}"; do
    [[ -f "${key_path}" ]] || continue
    [[ -n "${seen_keys[${key_path}]:-}" ]] && continue
    seen_keys["${key_path}"]=1

    if ! head -n 1 "${key_path}" 2>/dev/null | grep -qE '^-----BEGIN .*PRIVATE KEY-----[[:space:]]*$'; then
        continue
    fi

    fp=""
    if [[ -f "${key_path}.pub" ]]; then
        fp="$(ssh-keygen -lf "${key_path}.pub" 2>/dev/null | awk '{print $2}' || true)"
    fi
    if [[ -z "${fp}" ]]; then
        fp="$(ssh-keygen -lf "${key_path}" 2>/dev/null | awk '{print $2}' || true)"
    fi
    if [[ -n "${fp}" ]] && printf '%s\n' "${loaded_keys}" | grep -qF "${fp}"; then
        continue
    fi

    if [[ "${ENCRYPTED_ONLY}" == "true" ]]; then
        if ssh-keygen -y -P "" -f "${key_path}" >/dev/null 2>&1; then
            continue
        fi
    fi

    keys_to_add+=("${key_path}")
done

if [[ "${#keys_to_add[@]}" -eq 0 ]]; then
    exit 0
fi

exec ssh-add "${keys_to_add[@]}"
