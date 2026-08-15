#!/usr/bin/env bash
# Yatay ölçeklemede kota doğrulaması (issue #82 kabul ölçütü:
# "Birden çok örnekle koşarken toplam kota yapılandırılan değeri aşmaz").
#
# Betik iki aşama koşar ve ikisini karşılaştırır:
#
#   1. Paylaşılan sayaç KAPALI  → beklenen: kabul = kota × örnek sayısı (hata)
#   2. Paylaşılan sayaç AÇIK    → beklenen: kabul = kota            (düzeltme)
#
# Birinci aşama bilinçlidir: düzeltmenin neyi değiştirdiğini ölçmeden "çalışıyor"
# demek, kotanın zaten doğru olduğu bir ortamda yeşil görmekle aynı şey olurdu.
#
# Bağımlılık eklemez: `curl`, POSIX araçları ve bir Redis. Redis yoksa:
#   docker run -d --rm --name fw-quota-redis -p 6399:6379 redis:7-alpine
#
# Kullanım:
#   ./qa/quota-multi-instance-check.sh [ornek_sayisi] [kota]
#
# Ortam:
#   QUOTA_REDIS_URL  Varsayılan redis://127.0.0.1:6399
#   BASE_PORT        Varsayılan 8101

set -euo pipefail

INSTANCES="${1:-3}"
QUOTA="${2:-6}"
REDIS_URL="${QUOTA_REDIS_URL:-redis://127.0.0.1:6399}"
BASE_PORT="${BASE_PORT:-8101}"
API_KEY="yerel-test-anahtari"
# Kota tuzu koşuya özgü: art arda koşulan iki denemede aynı anahtarlar
# kullanılırsa ikinci koşu birincinin penceresini devralır.
SALT="qa-$(date +%s)-$$"

ROOT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
LOG_DIR="$(mktemp -d)"
PIDS=()

cleanup() {
  for pid in "${PIDS[@]:-}"; do
    kill "$pid" 2>/dev/null || true
  done
  wait 2>/dev/null || true
  rm -rf "$LOG_DIR"
}
trap cleanup EXIT

payload() {
  printf '%s' '{"ingredients":[{"name":"yumurta"},{"name":"domates"}],"servings":2,"language":"tr"}'
}

# --- servis örnekleri -------------------------------------------------------

start_instances() {
  local shared="$1"
  PIDS=()
  for i in $(seq 0 $((INSTANCES - 1))); do
    local port=$((BASE_PORT + i))
    (
      export PORT="$port"
      export AUTH_MODE=shared-key
      export FRIDGE_WIZARD_API_KEY="$API_KEY"
      export RATE_LIMIT_REQUESTS="$QUOTA"
      export RATE_LIMIT_WINDOW_SECONDS=60
      if [ "$shared" = "shared" ]; then
        export QUOTA_REDIS_URL="$REDIS_URL"
        export QUOTA_KEY_SALT="$SALT"
      fi
      exec "$ROOT_DIR/backend/build/install/backend/bin/backend"
    ) > "$LOG_DIR/instance-$port.log" 2>&1 &
    PIDS+=($!)
  done

  for i in $(seq 0 $((INSTANCES - 1))); do
    local port=$((BASE_PORT + i))
    local ready=""
    for _ in $(seq 1 60); do
      if curl -sS --max-time 2 "http://127.0.0.1:$port/health" 2>/dev/null | grep -q '"status":"ok"'; then
        ready="evet"
        break
      fi
      sleep 1
    done
    if [ -z "$ready" ]; then
      echo "HATA: örnek $port açılmadı. Log:" >&2
      cat "$LOG_DIR/instance-$port.log" >&2
      exit 1
    fi
  done

  # Kota modunun gerçekten beklenen kipte olduğunu doğrula: yanlış
  # yapılandırılmış bir örnek, ölçümü sessizce anlamsız kılardı.
  local expected="in-memory"
  [ "$shared" = "shared" ] && expected="shared"
  local mode
  mode=$(curl -sS "http://127.0.0.1:$BASE_PORT/health" | sed -n 's/.*"quotaMode":"\([^"]*\)".*/\1/p')
  if [ "$mode" != "$expected" ]; then
    echo "HATA: kota modu '$mode', beklenen '$expected'." >&2
    exit 1
  fi
}

stop_instances() {
  for pid in "${PIDS[@]:-}"; do
    kill "$pid" 2>/dev/null || true
  done
  wait 2>/dev/null || true
  PIDS=()
}

# Örnekler arasında sırayla dolaşarak istek gönderir; kabul edilen (200)
# istek sayısını basar. Kota IP başına uygulandığı için tüm istekler aynı
# çağıran kimliğine düşer — ölçülmek istenen tam olarak budur.
measure() {
  local total=$(( (QUOTA * INSTANCES) + INSTANCES ))
  local accepted=0
  for n in $(seq 1 "$total"); do
    local port=$((BASE_PORT + ((n - 1) % INSTANCES)))
    local status
    status=$(curl -sS -o /dev/null -w '%{http_code}' --max-time 20 \
      -X POST "http://127.0.0.1:$port/api/v1/recipes/generate" \
      -H 'Content-Type: application/json' -H "X-API-Key: $API_KEY" \
      -d "$(payload)" || echo 000)
    [ "$status" = "200" ] && accepted=$((accepted + 1))
  done
  echo "$accepted"
}

# --- koşu -------------------------------------------------------------------

echo "Örnek sayısı : $INSTANCES"
echo "Kota         : $QUOTA istek / 60 sn"
echo "Redis        : $REDIS_URL"
echo

if ! curl -sS --max-time 2 "http://127.0.0.1:$BASE_PORT/health" >/dev/null 2>&1; then
  : # port boş, beklenen durum
else
  echo "HATA: $BASE_PORT portu zaten kullanımda." >&2
  exit 1
fi

echo "Servis derleniyor..."
(cd "$ROOT_DIR" && ./gradlew -q :backend:installDist)

echo
echo "1/2 — paylaşılan sayaç KAPALI (bugünkü hata)"
start_instances "local"
WITHOUT=$(measure)
stop_instances
echo "     kabul edilen istek: $WITHOUT (beklenen $((QUOTA * INSTANCES)))"

echo
echo "2/2 — paylaşılan sayaç AÇIK"
start_instances "shared"
WITH=$(measure)
stop_instances
echo "     kabul edilen istek: $WITH (beklenen $QUOTA)"

echo
echo "=== Sonuç ==="
FAIL=0

if [ "$WITHOUT" -ne $((QUOTA * INSTANCES)) ]; then
  echo "UYARI: kontrol aşaması beklendiği gibi davranmadı ($WITHOUT != $((QUOTA * INSTANCES)))."
  echo "       Ölçüm ortamı hakkında bir sorun var; karşılaştırma anlamsız."
  FAIL=1
else
  echo "Kontrol : örnek başına sayaçla kota $INSTANCES katına çıkıyor ($WITHOUT)."
fi

if [ "$WITH" -gt "$QUOTA" ]; then
  echo "HATA    : paylaşılan sayaçla kota aşıldı ($WITH > $QUOTA)."
  FAIL=1
elif [ "$WITH" -lt "$QUOTA" ]; then
  echo "HATA    : paylaşılan sayaçla kota eksik uygulandı ($WITH < $QUOTA)."
  FAIL=1
else
  echo "Doğrulandı: paylaşılan sayaçla toplam kota $WITH — örnek sayısından bağımsız."
fi

echo
echo "Sonucu TEST_LOG.md'ye işleyin (docs/backend-quota.md)."
exit "$FAIL"
