#!/usr/bin/env bash
# Toma DOMAIN del .env, actualiza la app Android y lo sube a GitHub
cd "${KINGTV_DIR:-$HOME/KingTV}" || exit 1
grep -q 'SERVER_URL' android/app/build.gradle.kts || { echo "Faltan los cambios de la app."; exit 1; }
d=$(grep '^DOMAIN=' .env | tail -1 | cut -d= -f2- | tr -d "\r\"' ")
[[ "$d" =~ ^[A-Za-z0-9.-]+\.[A-Za-z]{2,}$ ]] || { echo "DOMAIN vacio o no valido en .env: '$d'"; exit 1; }
url="https://$d"
code=$(curl -s -o /dev/null -m 15 -w '%{http_code}' -X POST "$url/api/v1/auth/login" -H 'Content-Type: application/json' -d '{}')
[ "$code" = "400" ] || { echo "KingTV no responde en $url (codigo $code). No se cambio nada."; exit 1; }
git pull -q --rebase --autostash || exit 1
echo "$url" > android/SERVER_URL
git add android/SERVER_URL apk.sh
git diff --cached --quiet || git commit -q -m "chore(android): dominio $d" || exit 1
git push -q origin HEAD:main || { echo "No se pudo subir a GitHub."; exit 1; }
echo "Listo, la app usa $url"
echo "APK: https://github.com/interking000/kingtv/actions/workflows/build-apk.yml"
