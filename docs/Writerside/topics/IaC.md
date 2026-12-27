# Infrastructure as Code (Ansible, Terraform & k0sctl)

The `iac/` directory provides a containerized, non-root (`iac`) control-node environment for running **Ansible**, **HashiCorp Terraform**, and **`k0sctl`** consistently across Windows, macOS, and Linux hosts.

## Structure

- `iac/Dockerfile`: Non-root (`iac`, `1000:1000`) toolbox image with SHA256-verified HashiCorp Terraform (`1.17.3`) and `k0sctl` (`0.28.0`), pinned Ansible (`15.1.0` via PyPI CDN), OpenSSH client, `rsync`, Git, and `jq`.
- `iac/.dockerignore`: Restricts the Docker build context strictly to build inputs (`Dockerfile`, `entrypoint.sh`, `ssh-unlock.sh`) so local `.env`, `.terraform/`, or state files never enter the Docker daemon.
- `iac/entrypoint.sh`: Stages read-only host `~/.ssh` keys into `/home/iac/.ssh` with strict POSIX modes (`0700` dirs, `0600` private keys/configs, `0644` `*.pub` & `known_hosts*`) and LF line endings, starts a container-local `ssh-agent`, and prompts to unlock encrypted keys on interactive SSH/Ansible/`k0sctl` commands.
- `iac/ssh-unlock.sh`: Installed as `ssh-unlock` inside the container; auto-discovers configured SSH keys from `ansible.cfg`, `ansible/inventory/`, and `kubernetes/k0sctl.yaml`, loading passphrase-protected keys into `/home/iac/.ssh/agent.sock`.
- `iac/docker-compose.yml`: Defines an isolated Compose project (`name: microservices-iac`) mounting the full repository at `/workspace` (`working_dir: /workspace/iac`), host `~/.ssh` read-only, and optional `iac/.env` (see `iac/.env.example`), running with `init: true` for instant signal handling so it never collides with or recreates `iac` containers from sibling repositories. *(Note: `TF_PLUGIN_CACHE_DIR` is left opt-in rather than enabled by default because Terraform symlinks cached providers into `.terraform/providers`, which fails with `EPERM` on Windows NTFS bind mounts without Developer Mode.)*
- `iac/ansible/`:
  - `ansible.cfg` — Default inventory (`inventory/hosts.yml`), SSH pipelining, `ControlMaster` connection reuse, and YAML output.
  - `inventory/hosts.yml` — Cluster nodes (`35591.hostserv.eu`, `nbs1`, `nbs2`) and staggered maintenance variables.
  - `playbooks/bootstrap-nodes.yml` — Idempotent OS baseline hardening (`sshd` key-only drop-in, [Fail2Ban](Fail2Ban.md), quorum-safe [Unattended-Upgrades](Unattended-Upgrades.md), and `/data` directories).
  - `playbooks/apt-upgrade.yml` — Rolling `serial: 1` APT package upgrades with reboot-required detection.
- `iac/terraform/`: Terraform configuration files (`versions.tf`).
- `iac/validate-iac.sh`: Read-only static validator checking Git secret hygiene, `terraform fmt`/`validate`, and `ansible-playbook --syntax-check`.

## SSH Key Handling & Passphrase-Protected Keys (`ssh-agent`)

Private SSH keys are **never** baked into the Docker image. `iac/docker-compose.yml` mounts `${SSH_DIR:-~/.ssh}` read-only to `/tmp/host-ssh:ro`, and `entrypoint.sh` copies regular files into `/home/iac/.ssh` at startup with `0600` permissions and normalized LF line endings.

Because Docker Desktop on Windows does not forward the Windows Named Pipe `ssh-agent` into Linux containers, the `iac` container manages its own `ssh-agent` at `/home/iac/.ssh/agent.sock`:

1. **One-off interactive commands (`docker compose run --rm iac ...`)**: `entrypoint.sh` automatically runs `ssh-unlock --encrypted-only` before interactive Ansible, `k0sctl`, or SSH commands (skipping `--syntax-check`, `--version`, `validate`, `fmt`) and prompts for your passphrase once (reusing a shared passphrase across keys automatically).
2. **Persistent session (unlock once, run many commands)**:
   ```bash
   cd iac
   docker compose up -d --build
   docker compose exec iac ssh-unlock
   docker compose exec iac ansible-playbook ansible/playbooks/bootstrap-nodes.yml --check --diff
   docker compose exec iac ansible-playbook ansible/playbooks/apt-upgrade.yml
   docker compose exec iac k0sctl apply --config ../kubernetes/k0sctl.yaml
   ```
   Keys stay unlocked in the container's `ssh-agent` until `docker compose down`. You can also unlock specific keys (`ssh-unlock ~/.ssh/35591_root`) or all keys (`ssh-unlock --all`).

To use a custom host SSH folder (for example `~/ssh`), set `SSH_DIR` in `iac/.env` (copied from `iac/.env.example`) or on the command line:

```bash
SSH_DIR=~/ssh docker compose -f iac/docker-compose.yml up -d --build
```

## Usage

Run commands from the repository root with `-f iac/docker-compose.yml` (or from `iac/` directly):

### Build & Interactive Shell

```bash
# Build (or rebuild) the IaC toolbox image
docker compose -f iac/docker-compose.yml build

# Open an ephemeral interactive shell inside /workspace/iac
docker compose -f iac/docker-compose.yml run --rm iac

# Or run as a background toolbox container (retains unlocked ssh-agent across exec calls)
docker compose -f iac/docker-compose.yml up -d
docker compose -f iac/docker-compose.yml exec iac bash
docker compose -f iac/docker-compose.yml down
```

### Static IaC Validation (Read-Only)

```bash
docker compose -f iac/docker-compose.yml run --rm iac bash validate-iac.sh
```

### Ansible & `k0sctl` Operations

```bash
# Verify connectivity across all 3 cluster nodes
docker compose -f iac/docker-compose.yml run --rm iac ansible all -m ping

# Preview or apply OS hardening baseline (SSH, Fail2Ban, Unattended-Upgrades, /data dirs)
docker compose -f iac/docker-compose.yml run --rm iac ansible-playbook ansible/playbooks/bootstrap-nodes.yml --check --diff
docker compose -f iac/docker-compose.yml run --rm iac ansible-playbook ansible/playbooks/bootstrap-nodes.yml

# Run rolling package upgrades (serial: 1)
docker compose -f iac/docker-compose.yml run --rm iac ansible-playbook ansible/playbooks/apt-upgrade.yml

# Manage the k0s cluster using the mounted kubernetes/k0sctl.yaml manifest
docker compose -f iac/docker-compose.yml run --rm iac k0sctl apply --config ../kubernetes/k0sctl.yaml
```

### Terraform Commands

```bash
docker compose -f iac/docker-compose.yml run --rm iac terraform -chdir=terraform init
docker compose -f iac/docker-compose.yml run --rm iac terraform -chdir=terraform validate
```
