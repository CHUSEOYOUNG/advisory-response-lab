#!/usr/bin/env bash
# 실험: 의존성 파일(package-lock.json)을 보는 도구는 Node 런타임 취약점을 알려 주는가?
#
# 1) 의존성이 없는 빈 프로젝트를 만들고 npm audit / trivy fs 를 돌린다.
# 2) 같은 프로젝트를 취약한 Node(예: 22.23.3)에서 돌린다고 가정하고 런타임 판정을 한다.
# 3) (syft가 있으면) Node 실행 파일 자체를 SBOM 도구가 식별하는지 본다.
#
# 사용법: ./lockfile-blindspot.sh [가정할 런타임 버전]   기본값: 22.23.3
set -uo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"
ASSUMED="${1:-22.23.3}"

if ! command -v npm >/dev/null || ! command -v node >/dev/null; then
  echo "이 실험에는 Node.js와 npm이 필요하다. (macOS: brew install node@22)"
  exit 1
fi

WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT

cat > "$WORK/package.json" <<'EOF'
{
  "name": "sample-app",
  "version": "1.0.0",
  "private": true,
  "engines": { "node": ">=22" }
}
EOF
(cd "$WORK" && npm install --package-lock-only --silent >/dev/null 2>&1)

echo "=== 1-1) npm audit (package-lock.json 기준) ==="
(cd "$WORK" && npm audit 2>&1 | tail -n 3)

echo
echo "=== 1-2) trivy fs (소스 프로젝트 기준) ==="
if command -v trivy >/dev/null; then
  trivy fs --quiet --scanners vuln "$WORK" 2>&1 | tail -n 5
  echo "(결과가 비어 있으면: 검사할 취약 패키지 없음)"
else
  echo "trivy 없음: 건너뜀"
fi

echo
echo "=== 2) 같은 프로젝트를 Node ${ASSUMED}에서 돌린다면 ==="
node "$HERE/../runtime-check/check-node-runtime.mjs" --version "$ASSUMED" | sed -n '2,4p'

echo
echo "=== 3) SBOM 도구가 Node 실행 파일을 식별하는가 (syft) ==="
if command -v syft >/dev/null; then
  NODE_BIN="$(command -v node)"
  # 심볼릭 링크를 따라가 실제 파일을 검사
  while [ -L "$NODE_BIN" ]; do
    t="$(readlink "$NODE_BIN")"
    case "$t" in /*) NODE_BIN="$t" ;; *) NODE_BIN="$(dirname "$NODE_BIN")/$t" ;; esac
  done
  echo "대상: $NODE_BIN"
  syft scan "file:$NODE_BIN" -o table 2>/dev/null || echo "(syft 실행 실패)"
else
  echo "syft 없음: 건너뜀"
fi
