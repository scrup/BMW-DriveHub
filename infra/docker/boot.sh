#!/bin/sh
set -eu
if [ "${1:-}" = inject ]; then
  umask 077
  tr -d '\015' > /run/drivehub/input
  mv /run/drivehub/input /run/drivehub/ready
  exit 0
fi
while [ ! -f /run/drivehub/ready ]; do sleep 1; done
while IFS=: read -r key value; do
  export "$key=$(printf %s "$value" | base64 -d)"
done < /run/drivehub/ready
rm /run/drivehub/ready
exec "$@"