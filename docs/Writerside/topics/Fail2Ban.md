# Fail2Ban

## Automated Provisioning via Ansible (`iac/`)

Fail2Ban installation, `/etc/fail2ban/jail.local` templating (with automatic cluster IP whitelisting from `iac/ansible/inventory/hosts.yml`), syntax validation (`fail2ban-client -t`), and service activation are codified in `iac/ansible/playbooks/bootstrap-nodes.yml` (see [IaC](IaC.md)):

```bash
docker compose -f iac/docker-compose.yml run --rm iac ansible-playbook ansible/playbooks/bootstrap-nodes.yml --tags fail2ban
```

## Manual Installation
```Bash
apt install fail2ban
```

## Version
```Bash
fail2ban-client version
1.0.2
```

## Configuration (`/etc/fail2ban/jail.local`)

Never edit `/etc/fail2ban/jail.conf` directly, as package updates will overwrite it. Instead, create `/etc/fail2ban/jail.local` on all three cluster nodes (`35591`, `nbs1`, `nbs2`) to override the default rules with stricter thresholds, progressive ban durations, aggressive SSH filtering, and cluster IP whitelisting.

```Ini
[DEFAULT]
# Whitelist localhost, k0s cluster nodes (35591, nbs1, nbs2)
ignoreip = 127.0.0.1/8 ::1 185.229.90.248 91.99.143.250 5.75.129.76

# Initial ban duration, detection window, and retry limit
bantime  = 2h
findtime = 1d
maxretry = 3

# Exponentially increase ban time for repeat offenders
bantime.increment = true
bantime.factor    = 2
bantime.maxtime   = 4w

backend             = auto
banaction           = iptables-multiport
banaction_allports  = iptables-allports

[sshd]
enabled  = true
port     = ssh
mode     = aggressive
maxretry = 3

[recidive]
enabled  = true
bantime  = 1w
findtime = 1d
maxretry = 3
```

### Improvements Over Default Rules

| Setting | Default (`jail.conf`) | Improved (`jail.local`) | Reason |
|---|---|---|---|
| `ignoreip` | `127.0.0.1/8 ::1` (commented out) | Cluster Node IPs | Prevents `k0s` nodes (`35591`, `nbs1`, `nbs2`) from banning each other. |
| `bantime` | `10m` | `2h` | Increases the initial ban from 10 minutes to 2 hours to slow down automated brute-force scanners. |
| `findtime` | `10m` | `1d` | Extends the observation window from 10 minutes to 24 hours to catch slow brute-force attacks. |
| `maxretry` | `5` | `3` | Reduces allowed failed authentication attempts before triggering a ban within `findtime` (`1d`). |
| `bantime.increment` | `false` | `true` (`factor = 2`, `maxtime = 4w`) | Doubles the ban duration on each subsequent ban for the same IP, up to a maximum of 4 weeks. |
| `backend` | `auto` | `auto` | Automatically selects the best available log backend (`pyinotify`, `gamin`, `polling`) and supports file-based jails like `[recidive]`. |
| `banaction` | `iptables-multiport` | `iptables-multiport` | Explicitly pins `iptables` port-level blocking on hosts where `UFW` is not enabled. |
| `[sshd] mode` | `normal` | `aggressive` | Detects additional SSH attack patterns, including key-exchange floods, pre-auth disconnects, and DDoS probes. |
| `[recidive]` | Disabled | `enabled = true` (`bantime = 1w`) | Monitors Fail2Ban's own log and bans repeat offenders across all jails for 1 week after 3 bans in 24 hours. |

### Validate and Apply Configuration
```Bash
# Test configuration syntax before restarting
fail2ban-client -t

# Restart Fail2Ban to apply /etc/fail2ban/jail.local
systemctl restart fail2ban

# Reload configuration without dropping active bans
fail2ban-client reload
```

## Service Commands
```Bash
# Start Fail2Ban
systemctl start fail2ban

# Stop Fail2Ban
systemctl stop fail2ban

# Restart Fail2Ban (recommended after config changes)
systemctl restart fail2ban

# Check status of the Fail2Ban service
systemctl status fail2ban
```

## Status
```Bash
# Show overall status (enabled jails, etc.)
fail2ban-client status
# Show detailed status for a specific jail, example: fail2ban-client status sshd
fail2ban-client status <jail-name>
```

## Ban and Unban
```Bash
# Ban an IP manually in a specific jail
fail2ban-client set <jail-name> banip <IP-address>

# Unban an IP manually
fail2ban-client set <jail-name> unbanip <IP-address>

# List currently banned IPs in a jail
fail2ban-client get <jail-name> banned
```