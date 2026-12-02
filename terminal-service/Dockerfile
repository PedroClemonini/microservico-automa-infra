# terminal-service: terminal SSH das VMs no navegador (WebSocket -> SSH com certificado de curta duração).
# Roda sem root; a CA fica no volume /var/lib/terminal-service (0700 do usuário do serviço).
FROM python:3.12-slim

ENV PYTHONDONTWRITEBYTECODE=1 PYTHONUNBUFFERED=1 CA_DIR=/var/lib/terminal-service

WORKDIR /app
COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt \
    && useradd --system --uid 61100 --home-dir /var/lib/terminal-service --shell /usr/sbin/nologin terminal \
    && install -d -o terminal -g terminal -m 0700 /var/lib/terminal-service

COPY terminal_service ./terminal_service

USER terminal
EXPOSE 8084
CMD ["python", "-m", "terminal_service.server"]
