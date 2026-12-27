#!/usr/bin/env bash
# Read-only static validation for Microservices IaC (Terraform, Ansible, k0sctl & Git secret hygiene).
# Run via Docker Compose from repository root:
#   docker compose -f iac/docker-compose.yml run --rm iac bash validate-iac.sh
#
# Never reads gitignored *.tfvars, *.tfstate*, or .env files.
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "${SCRIPT_DIR}/.." && pwd)"

if ! command -v terraform >/dev/null 2>&1 || ! command -v ansible-playbook >/dev/null 2>&1; then
    echo "ERROR: 'terraform' and/or 'ansible-playbook' not found in current shell." >&2
    echo "Run via Docker Compose:" >&2
    echo "  docker compose -f iac/docker-compose.yml run --rm iac bash validate-iac.sh" >&2
    exit 1
fi

errors=0

echo "==> 1. Checking Git secret hygiene (tracked & unignored files only)..."
while IFS= read -r path; do
    [[ -z "${path}" ]] && continue
    case "${path}" in
        *.example|*.template|*template.env) ;;
        *.tfvars|*.tfvars.json|*.tfstate|*.tfstate.*|.env|*/.env|*.pem|*.key|*.p12|*.pfx)
            echo "  [ERROR] Sensitive file is tracked or not gitignored: ${path}"
            ((errors += 1))
            ;;
    esac
done < <(git -C "${REPO_ROOT}" ls-files --cached --others --exclude-standard)

echo "==> 2. Checking Terraform formatting & module validity..."
if ! terraform -chdir="${SCRIPT_DIR}/terraform" fmt -check -recursive; then
    echo "  [ERROR] Terraform files need formatting (run: terraform -chdir=iac/terraform fmt -recursive)"
    ((errors += 1))
fi

if [[ ! -d "${SCRIPT_DIR}/terraform/.terraform" ]]; then
    terraform -chdir="${SCRIPT_DIR}/terraform" init -backend=false -input=false -no-color >/dev/null
fi

if ! terraform -chdir="${SCRIPT_DIR}/terraform" validate -no-color >/dev/null 2>&1; then
    find "${SCRIPT_DIR}/terraform/.terraform/providers" -type l -delete 2>/dev/null || true
    terraform -chdir="${SCRIPT_DIR}/terraform" init -backend=false -input=false -no-color >/dev/null 2>&1 || true
fi

if terraform -chdir="${SCRIPT_DIR}/terraform" validate -no-color >/dev/null; then
    echo "  - terraform: valid"
else
    terraform -chdir="${SCRIPT_DIR}/terraform" validate -no-color || true
    ((errors += 1))
fi

echo "==> 3. Validating Ansible configuration & playbook syntax..."
ansible_dir="${SCRIPT_DIR}/ansible"
for playbook in "${ansible_dir}"/playbooks/*.yml; do
    [[ -f "${playbook}" ]] || continue
    pb_name="$(basename "${playbook}")"
    printf "  - %s: " "${pb_name}"
    if err_out="$(cd "${ansible_dir}" && ANSIBLE_CONFIG="${ansible_dir}/ansible.cfg" ansible-playbook --syntax-check "playbooks/${pb_name}" 2>&1)"; then
        echo "syntax OK"
    else
        echo "SYNTAX ERROR"
        printf '%s\n' "${err_out}"
        ((errors += 1))
    fi
done

if command -v k0sctl >/dev/null 2>&1 && [[ -f "${REPO_ROOT}/kubernetes/k0sctl.yaml" ]]; then
    echo "==> 4. Verifying k0sctl CLI & cluster manifest presence..."
    echo "  - $(k0sctl version | tr '\n' ' ')"
fi

echo ""
echo "IaC validation complete: ${errors} error(s)."
if (( errors > 0 )); then
    exit 1
fi
