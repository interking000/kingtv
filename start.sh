#!/usr/bin/env bash
set -euo pipefail
source "$(dirname "$0")/scripts/common.sh"
[ -f "$ENVF" ] || die "Primero ejecuta: sudo ./install.sh"
systemctl enable --now docker
dc up -d --no-build
if command -v nginx >/dev/null; then systemctl enable --now nginx; fi
dc ps
