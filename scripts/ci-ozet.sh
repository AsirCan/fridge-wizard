#!/usr/bin/env bash
# CI sonucunu tek komutla, model çağırmadan özetler (CLAUDE.md § İş akışı 5).
#
#   scripts/ci-ozet.sh <pr-no>    PR kontrolleri + dalın son Device Tests koşusu
#   scripts/ci-ozet.sh <run-id>   tek bir workflow koşusunun işleri
#
# `skipped` işler `success`'ten ayrı listelenir: yeşil nokta, işin koştuğu
# anlamına gelmez (docs/surec-dersleri.md § skipped ≠ success).
set -euo pipefail

if [ $# -ne 1 ] || ! [[ "$1" =~ ^[0-9]+$ ]]; then
  echo "Kullanım: $0 <pr-no|run-id>" >&2
  exit 2
fi

# gh bu makinede PATH'te olmayabilir; Windows'taki varsayılan kurulum yolunu dene.
GH="${GH:-}"
if [ -z "$GH" ]; then
  if command -v gh >/dev/null 2>&1; then
    GH=gh
  elif [ -x "/c/Program Files/GitHub CLI/gh.exe" ]; then
    GH="/c/Program Files/GitHub CLI/gh.exe"
  else
    echo "gh bulunamadı" >&2
    exit 127
  fi
fi

# gh auth yapılmamışsa token'ı git credential store'dan al.
if [ -z "${GH_TOKEN:-}" ] && ! "$GH" auth status >/dev/null 2>&1; then
  GH_TOKEN=$(printf 'protocol=https\nhost=github.com\n\n' | git credential fill 2>/dev/null | sed -n 's/^password=//p')
  export GH_TOKEN
fi

ozetle_kosu() {
  local run="$1"
  echo "== Koşu $run: $("$GH" run view "$run" --json workflowName,headBranch,status,conclusion \
    --jq '"\(.workflowName) [\(.headBranch)] \(.status)/\(.conclusion // "-")"')"
  local jobs
  jobs=$("$GH" run view "$run" --json jobs --jq '.jobs[] | "\(.conclusion // .status)\t\(.name)"')
  echo "$jobs" | awk -F'\t' '$1 != "skipped" { printf "  %-10s %s\n", $1, $2 }'
  local atlanan
  atlanan=$(echo "$jobs" | awk -F'\t' '$1 == "skipped" { print "  " $2 }')
  if [ -n "$atlanan" ]; then
    echo "  ATLANAN (koşmadı, yeşil sayılmaz):"
    echo "$atlanan"
  fi
  # Device Tests koşusu test sayısını tek satırla loga yazar. Desen sayıya
  # sabit: log, adımın Python kaynağını da içerdiği için yalnız
  # `DEVICE_TEST_TOTALS` aramak kaynak satırını yakalıyor.
  local toplam
  toplam=$("$GH" run view "$run" --log 2>/dev/null \
    | grep -oE 'DEVICE_TEST_TOTALS files=[0-9]+ tests=[0-9]+ failures=[0-9]+ errors=[0-9]+ skipped=[0-9]+' \
    | head -n 1 || true)
  [ -n "$toplam" ] && echo "  $toplam"
  return 0
}

if dal=$("$GH" pr view "$1" --json headRefName --jq .headRefName 2>/dev/null); then
  echo "== PR #$1 ($dal)"
  "$GH" pr checks "$1" --json name,state --jq '.[] | "  \(.state)\t\(.name)"' \
    | awk -F'\t' '{ printf "  %-10s %s\n", substr($1, 3), $2 }' || true
  son=$("$GH" run list --workflow device-tests.yml --branch "$dal" --limit 1 \
    --json databaseId --jq '.[0].databaseId // empty')
  if [ -n "$son" ]; then
    ozetle_kosu "$son"
  else
    echo "  Device Tests: bu dalda koşu yok (nightly, required değil)."
  fi
else
  ozetle_kosu "$1"
fi
