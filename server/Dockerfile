FROM python:3.12-slim

WORKDIR /app
COPY core /app/core
COPY server /app/server

ENV ZALMOXIS_DATA_DIR=/var/lib/zalmoxis
VOLUME ["/var/lib/zalmoxis"]

CMD ["python3", "server/headless_cli.py", "--health"]
