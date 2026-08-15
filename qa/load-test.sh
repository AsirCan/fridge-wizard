#!/usr/bin/env bash
# BFF gecikme ölçümü (issue #1 kabul ölçütü: "p95 gecikme ölçülür ve raporlanır").
#
# Bağımlılık eklemez: yalnız `curl` ve POSIX araçları kullanır. Yük testi
# araçları (k6, JMeter) daha zengin ama depoya ikinci bir toolchain sokardı;
# ölçmek istediğimiz şey için gereksiz.
#
# Kullanım:
#   AUTH_MODE=shared-key FRIDGE_WIZARD_API_KEY=yerel-test-anahtari \
#     ./gradlew :backend:run
#   ./qa/load-test.sh [istek_sayisi] [eszamanlilik]
#
# Çok örnekli ölçüm (issue #82): `BASE_URLS` birden çok adres alır ve işçiler
# adresler arasında dağıtılır. Kotanın örnekler arasında ortak olup olmadığını
# **ölçmez** — onu `qa/quota-multi-instance-check.sh` doğrular; burada amaç,
# paylaşılan sayacın eklediği ağ turunun gecikmeye ne kattığını görmek.
#
#   BASE_URLS="http://localhost:8101 http://localhost:8102" ./qa/load-test.sh
#
# Not: yerel ölçüm ağ ve soğuk başlangıç içermez; uygulama kodunun kendi
# payını verir ve regresyon yakalamak için yeterlidir. Gerçek p95 staging'de,
# Cloud Run üzerinde ölçülmelidir (docs/backend-monitoring.md).

set -euo pipefail

BASE_URL="${BASE_URL:-http://localhost:8080}"
# Virgül de ayraç sayılır: tek satırlık ortam değişkeni yazmak kolay olsun.
IFS=', ' read -r -a TARGETS <<< "${BASE_URLS:-$BASE_URL}"
API_KEY="${FRIDGE_WIZARD_API_KEY:-yerel-test-anahtari}"
REQUESTS="${1:-200}"
CONCURRENCY="${2:-10}"

TMP_DIR="$(mktemp -d)"
trap 'rm -rf "$TMP_DIR"' EXIT

payload() {
  cat <<'JSON'
{"ingredients":[{"name":"yumurta"},{"name":"domates"},{"name":"peynir"}],"servings":2,"language":"tr"}
JSON
}

echo "Hedef      : ${TARGETS[*]}"
echo "İstek      : $REQUESTS (eşzamanlılık $CONCURRENCY)"
echo

# Servisler ayakta mı — ölçüme başlamadan önce. Tek bir örnek kapalıysa
# ölçüm sessizce diğerlerine kayar ve sonuç yanıltıcı olur.
for target in "${TARGETS[@]}"; do
  HEALTH=$(curl -sS --max-time 5 "$target/health" || true)
  if ! printf '%s' "$HEALTH" | grep -q '"status":"ok"'; then
    echo "HATA: $target/health sağlıklı yanıt vermedi. Servis çalışıyor mu?" >&2
    exit 1
  fi
  echo "$target → kota modu: $(printf '%s' "$HEALTH" | sed -n 's/.*"quotaMode":"\([^"]*\)".*/\1/p')"
done
echo

# Isınma: JIT derlemesi ilk isteklerde gecikmeyi şişirir ve ölçümü kirletir.
echo "Isınma (örnek başına 20 istek)..."
for target in "${TARGETS[@]}"; do
  for _ in $(seq 1 20); do
    curl -sS -o /dev/null --max-time 30 -X POST "$target/api/v1/recipes/generate" \
      -H 'Content-Type: application/json' -H "X-API-Key: $API_KEY" \
      -d "$(payload)" || true
  done
done

echo "Ölçüm..."
run_batch() {
  local worker="$1" count="$2"
  # İşçiler adreslere sırayla dağıtılır; tek adreste bu tek hedefe düşer.
  local target="${TARGETS[$(( (worker - 1) % ${#TARGETS[@]} ))]}"
  for _ in $(seq 1 "$count"); do
    curl -sS -o /dev/null --max-time 30 \
      -w '%{time_total} %{http_code}\n' \
      -X POST "$target/api/v1/recipes/generate" \
      -H 'Content-Type: application/json' -H "X-API-Key: $API_KEY" \
      -d "$(payload)" >> "$TMP_DIR/w$worker" 2>/dev/null || true
  done
}

PER_WORKER=$(( REQUESTS / CONCURRENCY ))
for w in $(seq 1 "$CONCURRENCY"); do
  run_batch "$w" "$PER_WORKER" &
done
wait

cat "$TMP_DIR"/w* > "$TMP_DIR/all"

TOTAL=$(wc -l < "$TMP_DIR/all")
if [ "$TOTAL" -eq 0 ]; then
  echo "HATA: hiç ölçüm toplanamadı." >&2
  exit 1
fi

OK=$(awk '$2 == 200' "$TMP_DIR/all" | wc -l)
# Kota (429) ölçümü kirletir; gecikme yalnız başarılı isteklerden hesaplanır.
awk '$2 == 200 { printf "%.0f\n", $1 * 1000 }' "$TMP_DIR/all" | sort -n > "$TMP_DIR/ms"

percentile() {
  local p="$1" n
  n=$(wc -l < "$TMP_DIR/ms")
  local idx=$(( (n * p + 99) / 100 ))
  [ "$idx" -lt 1 ] && idx=1
  sed -n "${idx}p" "$TMP_DIR/ms"
}

echo
echo "=== Sonuç ==="
echo "Toplam istek      : $TOTAL"
echo "Başarılı (200)    : $OK"
echo "Başarısız         : $(( TOTAL - OK ))"
echo "min               : $(head -1 "$TMP_DIR/ms") ms"
echo "p50               : $(percentile 50) ms"
echo "p95               : $(percentile 95) ms"
echo "p99               : $(percentile 99) ms"
echo "max               : $(tail -1 "$TMP_DIR/ms") ms"
echo
echo "Sonuçları TEST_LOG.md'ye işleyin (docs/backend-monitoring.md)."
