#!/usr/bin/env bash
# Stages the read-only host ~/.ssh mount (/tmp/host-ssh) into $HOME/.ssh with
# strict OpenSSH/Ansible POSIX permissions (0700 dirs, 0600 private keys & config,
# 0644 *.pub & known_hosts) and LF line endings, starts a container-local ssh-agent,
# and optionally prompts to unlock encrypted SSH keys on interactive commands.
set -euo pipefail

HOST_SSH_DIR="${HOST_SSH_MOUNT:-/tmp/host-ssh}"
TARGET_SSH_DIR="${HOME}/.ssh"
export SSH_AUTH_SOCK="${SSH_AUTH_SOCK:-${TARGET_SSH_DIR}/agent.sock}"

mkdir -p "${TARGET_SSH_DIR}"
chmod 0700 "${TARGET_SSH_DIR}"

if [[ -n "${TF_PLUGIN_CACHE_DIR:-}" ]]; then
    mkdir -p "${TF_PLUGIN_CACHE_DIR}"
fi

if command -v git >/dev/null 2>&1 && [[ -d /workspace/.git ]]; then
    git config --global --add safe.directory /workspace 2>/dev/null || true
fi

if [[ -d "${HOST_SSH_DIR}" ]]; then
    while IFS= read -r -d '' dir; do
        rel="${dir#"${HOST_SSH_DIR}"}"
        rel="${rel#/}"
        [[ -z "${rel}" ]] && continue
        mkdir -p "${TARGET_SSH_DIR}/${rel}"
        chmod 0700 "${TARGET_SSH_DIR}/${rel}"
    done < <(find "${HOST_SSH_DIR}" -type d -print0)

    while IFS= read -r -d '' src_file; do
        rel="${src_file#"${HOST_SSH_DIR}"}"
        rel="${rel#/}"
        dst_file="${TARGET_SSH_DIR}/${rel}"

        cp -f "${src_file}" "${dst_file}"

        case "${rel}" in
            *.pub|known_hosts|known_hosts.*)
                chmod 0644 "${dst_file}"
                sed -i 's/\r$//' "${dst_file}"
                ;;
            config|config.d/*|authorized_keys|authorized_keys.*)
                chmod 0600 "${dst_file}"
                sed -i 's/\r$//' "${dst_file}"
                ;;
            *)
                chmod 0600 "${dst_file}"
                if head -c 11 "${dst_file}" 2>/dev/null | grep -q '^-----BEGIN '; then
                    sed -i 's/\r$//' "${dst_file}"
                fi
                ;;
        esac
    done < <(find "${HOST_SSH_DIR}" -type f -print0)
fi

# Start container-local ssh-agent if no forwarded/existing agent is reachable
agent_status=0
ssh-add -l >/dev/null 2>&1 || agent_status=$?
if [[ "${agent_status}" -eq 2 ]]; then
    rm -f "${SSH_AUTH_SOCK}"
    mkdir -p "$(dirname "${SSH_AUTH_SOCK}")"
    chmod 0700 "$(dirname "${SSH_AUTH_SOCK}")"
    ssh-agent -a "${SSH_AUTH_SOCK}" >/dev/null
fi

if [[ "$#" -eq 0 ]]; then
    set -- /bin/bash
fi

should_auto_unlock() {
    local mode="${AUTO_SSH_ADD:-auto}"
    case "${mode}" in
        false|0|no|off) return 1 ;;
    esac

    [[ -t 0 && -t 1 ]] || return 1

    local cmd
    cmd="$(basename "$1")"

    case "${cmd}" in
        sleep|bash|sh) return 1 ;;
    esac

    local arg
    for arg in "$@"; do
        case "${arg}" in
            --version|--help|-h|--syntax-check|--list-hosts|--list-tasks|--list-tags|version|validate|fmt)
                return 1
                ;;
        esac
    done

    if [[ "${mode}" == "always" || "${mode}" == "true" || "${mode}" == "1" ]]; then
        return 0
    fi

    case "${cmd}" in
        ansible|ansible-playbook|ansible-console|ansible-pull|k0sctl|ssh|scp|sftp|rsync)
            return 0
            ;;
        *)
            return 1
            ;;
    esac
}

if should_auto_unlock "$@"; then
    /usr/local/bin/ssh-unlock --encrypted-only || echo "Warning: Not all SSH keys were unlocked in ssh-agent; continuing..." >&2
fi

exec "$@"
