FROM python:3.13-slim-bookworm

ARG TERRAFORM_VERSION=1.17.3
ARG ANSIBLE_VERSION=15.1.0
ARG TARGETARCH
ARG USERNAME=iac
ARG USER_UID=1000
ARG USER_GID=1000

ENV DEBIAN_FRONTEND=noninteractive \
    PYTHONDONTWRITEBYTECODE=1 \
    PYTHONUNBUFFERED=1 \
    PIP_NO_CACHE_DIR=1 \
    PIP_DISABLE_PIP_VERSION_CHECK=1 \
    PYTHONWARNINGS="ignore:DSA is deprecated:UserWarning" \
    ANSIBLE_CONFIG=/workspace/ansible/ansible.cfg \
    SSH_AUTH_SOCK=/home/${USERNAME}/.ssh/agent.sock \
    TF_PLUGIN_CACHE_DIR=/home/${USERNAME}/.terraform.d/plugin-cache

RUN apt-get update \
    && apt-get install -y --no-install-recommends \
        bash \
        ca-certificates \
        curl \
        git \
        jq \
        openssh-client \
        sshpass \
        unzip \
    && rm -rf /var/lib/apt/lists/*

# Install and verify official HashiCorp Terraform binary
RUN set -eux; \
    ARCH="${TARGETARCH:-amd64}"; \
    curl -fsSLO "https://releases.hashicorp.com/terraform/${TERRAFORM_VERSION}/terraform_${TERRAFORM_VERSION}_linux_${ARCH}.zip"; \
    curl -fsSLO "https://releases.hashicorp.com/terraform/${TERRAFORM_VERSION}/terraform_${TERRAFORM_VERSION}_SHA256SUMS"; \
    grep -E "[[:space:]]terraform_${TERRAFORM_VERSION}_linux_${ARCH}\.zip$" "terraform_${TERRAFORM_VERSION}_SHA256SUMS" | sha256sum -c -; \
    unzip "terraform_${TERRAFORM_VERSION}_linux_${ARCH}.zip" -d /usr/local/bin; \
    chmod 0755 /usr/local/bin/terraform; \
    rm -f "terraform_${TERRAFORM_VERSION}_linux_${ARCH}.zip" "terraform_${TERRAFORM_VERSION}_SHA256SUMS"; \
    terraform version

# Install Ansible community package
RUN python3 -m pip install "ansible==${ANSIBLE_VERSION}" \
    && ansible --version

# Create non-root user and required workspace/cache directories
RUN groupadd --gid "${USER_GID}" "${USERNAME}" \
    && useradd --uid "${USER_UID}" --gid "${USER_GID}" --create-home --shell /bin/bash "${USERNAME}" \
    && mkdir -p /workspace "/home/${USERNAME}/.ssh" "/home/${USERNAME}/.terraform.d/plugin-cache" \
    && chmod 0700 "/home/${USERNAME}/.ssh" \
    && chown -R "${USERNAME}:${USERNAME}" /workspace "/home/${USERNAME}"

COPY entrypoint.sh /usr/local/bin/entrypoint.sh
COPY ssh-unlock.sh /usr/local/bin/ssh-unlock
RUN sed -i 's/\r$//' /usr/local/bin/entrypoint.sh /usr/local/bin/ssh-unlock \
    && chmod 0755 /usr/local/bin/entrypoint.sh /usr/local/bin/ssh-unlock

USER ${USERNAME}
WORKDIR /workspace

ENTRYPOINT ["/usr/local/bin/entrypoint.sh"]
CMD ["sleep", "infinity"]
