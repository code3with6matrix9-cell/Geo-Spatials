#!/usr/bin/env bash

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
BACKEND_DIR="$(cd "${SCRIPT_DIR}/.." && pwd)"

COLIMA_SOCKET="${HOME}/.colima/default/docker.sock"
DESKTOP_SOCKET="${HOME}/.docker/run/docker.sock"

if [[ -x /opt/homebrew/bin/docker ]]; then
  export PATH="/opt/homebrew/bin:${PATH}"
fi

if [[ -S "${COLIMA_SOCKET}" ]] && [[ "${DOCKER_CONTEXT:-}" == "colima" || "$(docker context show 2>/dev/null || true)" == "colima" ]]; then
  export DOCKER_HOST="unix://${COLIMA_SOCKET}"
elif [[ -S "${DESKTOP_SOCKET}" ]]; then
  export DOCKER_HOST="unix://${DESKTOP_SOCKET}"
elif [[ -S /var/run/docker.sock ]]; then
  export DOCKER_HOST="unix:///var/run/docker.sock"
else
  echo "Docker is not running or no Docker socket was found." >&2
  echo "Start Docker Desktop or Colima, then rerun this script." >&2
  exit 1
fi

export TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=/var/run/docker.sock
export TESTCONTAINERS_HOST_OVERRIDE=localhost

cd "${BACKEND_DIR}"
bash ./mvnw "$@"
