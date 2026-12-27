# SSH

Server access uses SSH public-key authentication (`/root/.ssh/authorized_keys`), with password logins disabled via `/etc/ssh/sshd_config.d/99-key-only.conf` (enforced by `iac/ansible/playbooks/bootstrap-nodes.yml --tags ssh`).

## Windows `ssh-agent` (Native PowerShell SSH)

1. Start PowerShell as **Administrator**:
   ```powershell
   Get-Service ssh-agent
   Set-Service ssh-agent -StartupType Automatic
   Start-Service ssh-agent
   ```
2. Load the cluster node keys in a regular PowerShell session:
   ```powershell
   ssh-add $env:USERPROFILE\.ssh\nbs2_root
   ssh-add $env:USERPROFILE\.ssh\35591_root
   ssh-add $env:USERPROFILE\.ssh\nbs1_root
   ```

## Containerized IaC Toolbox (`ssh-unlock`)

Because Docker Desktop on Windows does not forward the Windows Named Pipe `ssh-agent` into Linux containers, the [IaC toolbox](IaC.md) runs a dedicated `ssh-agent` inside the `iac` container and automatically unlocks passphrase-protected keys via `ssh-unlock`.
