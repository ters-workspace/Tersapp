#!/bin/sh
# Tears runtime entrypoint (Railway).
# Uploaded files are written under /app/uploads (public) and the private invoice
# directory. Railway's container disk is wiped on every deploy, so when a Volume is
# attached (Railway sets RAILWAY_VOLUME_MOUNT_PATH, e.g. /data) both are kept on it.
set -e

VOLUME_DIR="${RAILWAY_VOLUME_MOUNT_PATH:-}"

if [ -n "$VOLUME_DIR" ] && [ "$VOLUME_DIR" != "/app/uploads" ]; then
    mkdir -p "$VOLUME_DIR/uploads" "$VOLUME_DIR/private-uploads"
    # /app/uploads -> $VOLUME_DIR/uploads (only an empty directory is ever replaced)
    if [ -d /app/uploads ] && [ ! -L /app/uploads ]; then
        rmdir /app/uploads 2>/dev/null || echo "WARN: /app/uploads is not empty; not linking it to the volume"
    fi
    [ -e /app/uploads ] || ln -s "$VOLUME_DIR/uploads" /app/uploads
    export TEARS_PRIVATE_STORAGE_DIR="${TEARS_PRIVATE_STORAGE_DIR:-$VOLUME_DIR/private-uploads}"
elif [ -z "$VOLUME_DIR" ]; then
    echo "WARN: no Railway volume attached; uploaded files will be lost on the next deploy"
fi

exec java $JAVA_OPTS -jar /app/app.jar "$@"
