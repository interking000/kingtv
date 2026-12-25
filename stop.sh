#!/usr/bin/env bash
# Detiene solo KingTV. Nginx queda activo porque tambien lo usa DTunnel.
set -euo pipefail
source "$(dirname "$0")/scripts/common.sh"
dc stop
