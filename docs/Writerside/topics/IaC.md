# Infrastructure as Code (Ansible & Terraform)

The `iac/` directory provides a containerized environment for running **Ansible** and **HashiCorp Terraform** consistently across Windows, macOS, and Linux hosts.

## Structure

- `iac/Dockerfile`: Non-root (`iac`) toolbox image containing Ansible, HashiCorp Terraform, OpenSSH client, Git, and `jq`.
- `iac/entrypoint.sh`: Copies mounted SSH keys into `/home/iac/.ssh` with OpenSSH-compliant permissions (`0700` for directories, `0600` for private keys and `config`, `0644` for `*.pub` and `known_hosts*`), starts a container-local `ssh-agent`, and prompts to unlock encrypted keys on interactive SSH/Ansible runs.
- `iac/ssh-unlock.sh`: Installed as `ssh-unlock` inside the container to load passphrase-protected keys from `ansible/inventory` (or custom keys) into `/home/iac/.ssh/agent.sock`.
- `iac/docker-compose.yml`: Mounts `iac/ansible`, `iac/terraform`, a persistent Terraform provider plugin cache volume, and host SSH keys read-only.
- `iac/ansible/`: Ansible configuration (`ansible.cfg`), inventories (`inventory/hosts.yml`), and playbooks (`playbooks/`).
- `iac/terraform/`: Terraform configuration files (`*.tf`).

## SSH Key Handling

Private SSH keys are **never** baked into the Docker image. Instead, `iac/docker-compose.yml` mounts `${SSH_DIR:-~/.ssh}` read-only to `/tmp/host-ssh:ro`, and `entrypoint.sh` copies regular files into `~/.ssh` inside the container at startup with strict `0600` permissions (preventing OpenSSH permission errors on Windows volume mounts).

### Passphrase-Protected SSH Keys (`ssh-agent`)

Docker Desktop on Windows does not forward the Windows Named Pipe `ssh-agent` into Linux containers. The `iac` container starts its own `ssh-agent` at `/home/iac/.ssh/agent.sock`:

1. **One-off interactive commands (`docker-compose run --rm iac ansible-playbook ...`)**: `entrypoint.sh` automatically runs `ssh-unlock` before Ansible/SSH commands and prompts for your key passphrase(s) (reusing the same passphrase across keys if shared). Ensure `--build` is run once after updating `iac/`, or run `docker-compose build` first.
2. **Persistent session (unlock once, run many commands)**:
   ```bash
   cd iac
   docker-compose up -d --build
   docker-compose exec iac ssh-unlock
   docker-compose exec iac ansible-playbook ansible/playbooks/apt-upgrade.yml
   ```
   Keys stay unlocked in the container's `ssh-agent` until `docker-compose down`. You can also unlock specific keys (`ssh-unlock ~/.ssh/35591_root`) or all keys (`ssh-unlock --all`).

To use a custom host SSH folder (for example `~/ssh`), set `SSH_DIR` when invoking Docker Compose:

```bash
SSH_DIR=~/ssh docker compose -f iac/docker-compose.yml up -d --build
```

## Usage

Run commands from the `iac/` directory (or pass `-f iac/docker-compose.yml` from the repository root):

### Interactive or Background Workflow

```bash
cd iac
docker compose up -d --build
docker compose exec iac bash
```

Stop the background container when finished:

```bash
docker compose down
```

### One-Off Commands

Verify installed tool versions:

```bash
docker compose -f iac/docker-compose.yml run --rm iac ansible --version
docker compose -f iac/docker-compose.yml run --rm iac terraform version
```

Run Ansible connectivity check or playbooks:

```bash
docker compose -f iac/docker-compose.yml run --rm iac ansible all -m ping
docker compose -f iac/docker-compose.yml run --rm iac ansible-playbook ansible/playbooks/apt-upgrade.yml
```

Run Terraform commands:

```bash
docker compose -f iac/docker-compose.yml run --rm iac terraform -chdir=terraform init
docker compose -f iac/docker-compose.yml run --rm iac terraform -chdir=terraform validate
```
