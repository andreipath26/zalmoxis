FROM python:3.12-slim

WORKDIR /app
COPY core /app/core
COPY server /app/server

ENV ZALMOXIS_DATA_DIR=/var/lib/zalmoxis
RUN useradd -m -u 10001 zalmoxis && mkdir -p /var/lib/zalmoxis && chown -R zalmoxis:zalmoxis /app /var/lib/zalmoxis
USER zalmoxis
VOLUME ["/var/lib/zalmoxis"]

HEALTHCHECK --interval=30s --timeout=5s --retries=3 CMD ["python3", "server/headless_cli.py", "--health"]
CMD ["python3", "server/headless_cli.py", "--health"]
