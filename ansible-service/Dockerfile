# ansible-service: roda os playbooks de configuração das VMs, isolado do app-service.
FROM python:3.12-slim

# openssh-client: conexão com as VMs | util-linux: setpriv (troca de usuário por execução)
RUN apt-get update \
    && apt-get install -y --no-install-recommends openssh-client util-linux \
    && rm -rf /var/lib/apt/lists/*

COPY requirements.txt /app/requirements.txt
RUN pip install --no-cache-dir -r /app/requirements.txt

# Um usuário por vaga de execução: cada playbook roda com o seu, sem acesso às chaves das outras VMs
# nem aos arquivos das outras execuções. O ssh exige que o usuário exista em /etc/passwd.
ARG JOB_SLOTS=4
RUN for i in $(seq 1 ${JOB_SLOTS}); do \
      useradd --system --uid $((61000 + i)) --user-group --no-create-home --home-dir /nonexistent \
              --shell /usr/sbin/nologin ansiblejob$i; \
    done
ENV JOB_UIDS=61001,61002,61003,61004 \
    KEYS_DIR=/var/lib/ansible-service/keys \
    JOBS_DIR=/var/lib/ansible-service/jobs \
    LISTEN_PORT=8083 \
    PYTHONUNBUFFERED=1

COPY automa_ansible /app/automa_ansible
RUN chmod -R a+rX /app
WORKDIR /app

# Roda como root DE PROPÓSITO: só o root troca para o usuário de cada execução e guarda as chaves (0700).
# Nenhum playbook roda como root aqui dentro.
EXPOSE 8083
VOLUME ["/var/lib/ansible-service"]
CMD ["python", "-m", "automa_ansible.server"]
