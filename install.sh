#!/usr/bin/env bash
set -euo pipefail
source "$(dirname "$0")/scripts/common.sh"
command -v apt-get >/dev/null || die "Solo Ubuntu/Debian"
apt-get update
apt-get install -y curl ca-certificates openssl certbot iproute2
command -v docker >/dev/null || curl -fsSL https://get.docker.com | sh
docker compose version >/dev/null 2>&1 || apt-get install -y docker-compose-plugin
systemctl enable --now docker

NEW=0; [ -f "$ENVF" ] || { cp "$ROOT/.env.example" "$ENVF"; NEW=1; }
chmod 600 "$ENVF"
OLD="$(getv DOMAIN)"
read -rp "Dominio para el panel [${OLD}]: " DOMAIN
DOMAIN="${DOMAIN:-$OLD}"
[[ "$DOMAIN" =~ ^[A-Za-z0-9.-]+\.[A-Za-z]{2,}$ ]] || die "Dominio invalido (sin http://)"
setv DOMAIN "$DOMAIN"
for k in BASE_URL NEXT_PUBLIC_STREAM_URL CORS_ALLOW_ORIGINS; do setv $k "https://$DOMAIN"; done
setv NEXT_PUBLIC_API_URL "https://$DOMAIN/api"
if [ $NEW = 1 ]; then
  setv APP_ENV production
  setv DB_PASSWORD "$(openssl rand -hex 24)"
  setv REDIS_PASSWORD "$(openssl rand -hex 24)"
  setv JWT_SECRET "$(openssl rand -hex 32)"
  setv ADMIN_PASSWORD "$(openssl rand -hex 10)"
  P=8088; while ss -ltnH "sport = :$P" | grep -q .; do P=$((P+1)); done
  setv KINGTV_HTTP_PORT $P
fi
chmod +x "$ROOT"/{start,stop}.sh "$ROOT/nginx/setup-nginx.sh"
OWN="$(getv GHCR_OWNER)"
read -rp "Usuario de GitHub [${OWN}]: " G
G="${G:-$OWN}"; [ -n "$G" ] || die "Falta el usuario de GitHub"
setv GHCR_OWNER "${G,,}"
dc pull || die "No se pudieron descargar las imagenes. Revisa Actions en GitHub y, si es privado, docker login ghcr.io"
"$ROOT/start.sh"
"$ROOT/nginx/setup-nginx.sh"
echo "Panel: https://$DOMAIN"
echo "Usuario: $(getv ADMIN_USERNAME)   Clave inicial: $(getv ADMIN_PASSWORD)"
