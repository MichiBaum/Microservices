#!/usr/bin/env bash
set -euo pipefail

HOST_SSH_DIR="${HOST_SSH_MOUNT:-/tmp/host-ssh}"
TARGET_SSH_DIR="${HOME}/.ssh"
export SSH_AUTH_SOCK="${SSH_AUTH_SOCK:-${TARGET_SSH_DIR}/agent.sock}"

mkdir -p "${TARGET_SSH_DIR}" "${TF_PLUGIN_CACHE_DIR:-${HOME}/.terraform.d/plugin-cache}"
chmod 0700 "${TARGET_SSH_DIR}"

if [ -d "${HOST_SSH_DIR}" ]; then
    (
        cd "${HOST_SSH_DIR}"
        find . -mindepth 1 -type d -exec mkdir -p "${TARGET_SSH_DIR}/{}" \;
        find . -mindepth 1 -type f -exec cp -f "{}" "${TARGET_SSH_DIR}/{}" \;
    )

    find "${TARGET_SSH_DIR}" -type d -exec chmod 0700 {} +
    find "${TARGET_SSH_DIR}" -type f -exec chmod 0600 {} +
    find "${TARGET_SSH_DIR}" -type f \( -name "*.pub" -o -name "known_hosts*" \) -exec chmod 0644 {} +
fi

# Start container-local ssh-agent if no forwarded/existing agent is reachable
agent_status=0
ssh-add -l >/dev/null 2>&1 || agent_status=$?
if [ "${agent_status}" -eq 2 ]; then
    rm -f "${SSH_AUTH_SOCK}"
    mkdir -p "$(dirname "${SSH_AUTH_SOCK}")"
    chmod 0700 "$(dirname "${SSH_AUTH_SOCK}")"
    ssh-agent -a "${SSH_AUTH_SOCK}" >/dev/null
fi

if [ "$#" -eq 0 ]; then
    set -- /bin/bash
fi

should_auto_unlock() {
    local mode="${AUTO_SSH_ADD:-auto}"
    case "${mode}" in
        false|0|no|off) return 1 ;;
    esac

    [ -t 0 ] && [ -t 1 ] || return 1

    local cmd
    cmd="$(basename "$1")"

    [ "${cmd}" = "sleep" ] && return 1

    local arg
    for arg in "$@"; do
        case "${arg}" in
            --version|--help|-h|--syntax-check|--list-hosts|--list-tasks|--list-tags|version|validate|fmt)
                return 1
                ;;
        esac
    done

    if [ "${mode}" = "always" ] || [ "${mode}" = "true" ] || [ "${mode}" = "1" ]; then
        return 0
    fi

    case "${cmd}" in
        ansible|ansible-playbook|ansible-console|ansible-pull|ssh|scp|sftp)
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
