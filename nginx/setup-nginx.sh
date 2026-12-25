#!/usr/bin/env bash
# Publica KingTV en el Nginx del servidor (80/443) sin tocar los sitios de DTunnel.
set -euo pipefail
source "$(dirname "$0")/../scripts/common.sh"
DOMAIN="$(getv DOMAIN)"; PORT="$(getv KINGTV_HTTP_PORT)"; PORT="${PORT:-8088}"
[[ "$DOMAIN" =~ ^[A-Za-z0-9.-]+\.[A-Za-z]{2,}$ ]] || die "DOMAIN invalido o vacio en .env"
CONF=/etc/nginx/conf.d/kingtv.conf

# Los puertos 80/443 solo pueden compartirse si quien los usa es Nginx
for p in 80 443; do
  other="$(ss -ltnpH "sport = :$p" | grep -v '"nginx"' || true)"
  [ -z "$other" ] || die "El puerto $p lo usa otro programa (no Nginx). No se cambio nada:
$other"
done
command -v nginx >/dev/null || apt-get install -y nginx
FULL="$(nginx -T 2>/dev/null)" || die "La configuracion actual de Nginx ya tiene errores (nginx -t)"
grep -q 'ssl_preread' <<<"$FULL" && die "Tu Nginx reparte el 443 con 'stream/ssl_preread'. Hay que agregar $DOMAIN a ese mapa a mano."
grep -q 'conf\.d/\*' <<<"$FULL" || die "nginx.conf no incluye /etc/nginx/conf.d/*.conf"

BACKUP=""; [ -f "$CONF" ] && BACKUP="$(cat "$CONF")"
apply(){
  if nginx -t && { systemctl reload nginx || systemctl start nginx; }; then return 0; fi
  if [ -n "$BACKUP" ]; then echo "$BACKUP" > "$CONF"; else rm -f "$CONF"; fi
  die "Nginx rechazo la configuracion; se restauro la anterior"
}
proxy(){ cat <<P
    client_max_body_size 10G;
    location / {
        proxy_pass http://127.0.0.1:$PORT;
        proxy_http_version 1.1;
        proxy_set_header Host \$host;
        proxy_set_header X-Real-IP \$remote_addr;
        proxy_set_header X-Forwarded-For \$proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto \$scheme;
        proxy_set_header Upgrade \$http_upgrade;
        proxy_set_header Connection "upgrade";
        proxy_request_buffering off;
        proxy_buffering off;
        proxy_read_timeout 86400s;
        proxy_send_timeout 86400s;
    }
P
}
WEB=/var/www/kingtv-acme; mkdir -p "$WEB"
CERT=/etc/letsencrypt/live/$DOMAIN
ACME="location /.well-known/acme-challenge/ { root $WEB; }"

if [ ! -f "$CERT/fullchain.pem" ]; then
  { echo "server { listen 80; server_name $DOMAIN; $ACME"; proxy; echo "}"; } > "$CONF"
  apply
  MAIL="$(getv LETSENCRYPT_EMAIL)"
  if [ -n "$MAIL" ]; then M=(-m "$MAIL"); else M=(--register-unsafely-without-email); fi
  certbot certonly --webroot -w "$WEB" -d "$DOMAIN" --non-interactive --agree-tos "${M[@]}" \
    || die "No se pudo crear el SSL. Revisa que $DOMAIN apunte a esta IP y repite: sudo ./nginx/setup-nginx.sh"
  BACKUP="$(cat "$CONF")"
fi
{
  echo "server { listen 80; server_name $DOMAIN; $ACME location / { return 301 https://\$host\$request_uri; } }"
  echo "server { listen 443 ssl; server_name $DOMAIN;"
  echo "    ssl_certificate $CERT/fullchain.pem; ssl_certificate_key $CERT/privkey.pem;"
  proxy; echo "}"
} > "$CONF"
apply
systemctl enable nginx >/dev/null
mkdir -p /etc/letsencrypt/renewal-hooks/deploy
printf '#!/bin/sh\nsystemctl reload nginx\n' > /etc/letsencrypt/renewal-hooks/deploy/reload-nginx.sh
chmod +x /etc/letsencrypt/renewal-hooks/deploy/reload-nginx.sh
echo "Listo: https://$DOMAIN"
