#!/usr/bin/env bash
cd "${KINGTV_DIR:-$HOME/KingTV}" || exit 1
db() { docker exec -i kingtv-postgres psql -U kingtv -d kingtv -v ON_ERROR_STOP=1 "$@"; }

filas=$(db -At -F'|' -c "SELECT coalesce(source,''), count(*) FILTER (WHERE deleted_at IS NULL) FROM channels GROUP BY 1 ORDER BY 1") || exit 1
[ -z "$filas" ] && { echo "No hay canales."; exit 0; }

listas=(); n=0
echo "0) BORRAR TODOS los canales"
while IFS='|' read -r src cant; do
  listas+=("$src"); n=$((n+1))
  echo "$n) ${src:-manuales} ($cant canales)"
done <<< "$filas"

echo "d) Borrar canales duplicados"
read -rp "Que lista queres borrar? (Enter para salir) " op
if [[ "$op" == [dD] ]]; then
  dups=$(db -At -F'|' <<'SQL'
WITH claves AS (
  SELECT c.id, c.name, string_agg(regexp_replace(s.url, '\?PlaylistM3UCL$', ''), ' ' ORDER BY s.url) AS clave
  FROM channels c JOIN streams s ON s.channel_id = c.id
  WHERE c.deleted_at IS NULL
  GROUP BY c.id, c.name
), orden AS (
  SELECT id, name, first_value(id) OVER w AS queda, row_number() OVER w AS n
  FROM claves WINDOW w AS (PARTITION BY clave ORDER BY id)
)
SELECT id, name, queda FROM orden WHERE n > 1 ORDER BY name;
SQL
) || exit 1
  [ -z "$dups" ] && { echo "No hay duplicados."; exit 0; }
  while IFS='|' read -r id nom queda; do echo "  borrar $id $nom (queda el $queda)"; done <<< "$dups"
  ids=$(cut -d'|' -f1 <<< "$dups" | paste -sd,)
  read -rp "Se van a borrar $(wc -l <<< "$dups") duplicados. Escribi SI: " ok
  [ "${ok^^}" = "SI" ] || { echo "No se borro nada."; exit 0; }
  respaldo="respaldo-duplicados-$(date +%F-%H%M%S).sql"
  docker exec kingtv-postgres pg_dump -U kingtv kingtv > "$respaldo" || { echo "Fallo el respaldo, no se borro nada."; exit 1; }
  db -v ids="{$ids}" <<'SQL' && echo "Listo. Respaldo: $respaldo"
BEGIN;
DELETE FROM playlist_items WHERE playlist_id IN (SELECT id FROM playlists WHERE channel_id = ANY(:'ids'::bigint[]));
DELETE FROM playlists WHERE channel_id = ANY(:'ids'::bigint[]);
DELETE FROM emissions WHERE channel_id = ANY(:'ids'::bigint[]);
DELETE FROM epg_entries WHERE channel_id = ANY(:'ids'::bigint[]);
DELETE FROM streams WHERE channel_id = ANY(:'ids'::bigint[]);
DELETE FROM channels WHERE id = ANY(:'ids'::bigint[]);
COMMIT;
SQL
  exit
fi
[[ "$op" =~ ^[0-9]+$ ]] && [ "$op" -le "$n" ] || { echo "No se borro nada."; exit 0; }
if [ "$op" -eq 0 ]; then todo=1; src=""; nombre="TODOS los canales"
else todo=0; src="${listas[$((op-1))]}"; nombre="la lista ${src:-manuales}"; fi

read -rp "Se va a borrar $nombre. Escribi SI: " ok
[ "${ok^^}" = "SI" ] || { echo "No se borro nada."; exit 0; }

respaldo="respaldo-eliminar-$(date +%F-%H%M%S).sql"
docker exec kingtv-postgres pg_dump -U kingtv kingtv > "$respaldo" || { echo "Fallo el respaldo, no se borro nada."; exit 1; }

db -v todo="$todo" -v src="$src" <<'SQL' && echo "Listo. Respaldo: $respaldo"
BEGIN;
CREATE TEMP TABLE borrar ON COMMIT DROP AS
  SELECT id FROM channels WHERE :'todo' = '1' OR coalesce(source,'') = :'src';
DELETE FROM playlist_items WHERE playlist_id IN (SELECT id FROM playlists WHERE channel_id IN (SELECT id FROM borrar));
DELETE FROM playlists WHERE channel_id IN (SELECT id FROM borrar);
DELETE FROM emissions WHERE channel_id IN (SELECT id FROM borrar);
DELETE FROM epg_entries WHERE channel_id IN (SELECT id FROM borrar);
DELETE FROM streams WHERE channel_id IN (SELECT id FROM borrar);
DELETE FROM channels WHERE id IN (SELECT id FROM borrar);
COMMIT;
SQL
