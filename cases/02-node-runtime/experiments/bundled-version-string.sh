#!/usr/bin/env bash
# 실험: Node.js가 쓰는 Brotli는 어디서 오고, 그 버전 문자열로 패치 여부를 판정할 수 있는가?
#
# A) 지금 PC의 Node: process.versions.brotli 값과, Brotli를 내장했는지 / 외부 라이브러리를 연결했는지
# B) nodejs.org 공식 배포본(패치 전/후): 임시 폴더에 받아 SHA256 검증 후 버전 정보만 출력하고 지운다.
#    설치하지 않으므로 지금 쓰는 Node에는 영향이 없다.
#
# 사용법: ./bundled-version-string.sh [취약 버전] [수정 버전]   기본값: 22.23.3 22.23.4
set -u

BEFORE="${1:-22.23.3}"
AFTER="${2:-22.23.4}"
HERE="$(cd "$(dirname "$0")" && pwd)"
CHECK="$HERE/../runtime-check/check-node-runtime.mjs"

fail() { echo "오류: $*" >&2; exit 1; }

linked_brotli() {
  # 실행 파일이 외부 brotli 라이브러리를 연결하는지 확인
  local bin="$1"
  if command -v otool >/dev/null; then
    otool -L "$bin" 2>/dev/null | grep -i brotli | awk '{print $1}' | head -n 3
  elif command -v ldd >/dev/null; then
    ldd "$bin" 2>/dev/null | grep -i brotli | awk '{print $3}' | head -n 3
  fi
}

echo "=== A) 지금 PC의 Node ==="
if command -v node >/dev/null; then
  NODE_BIN="$(command -v node)"
  echo "실행 파일 : $NODE_BIN"
  echo "버전      : $(node -v)"
  echo "brotli    : $(node -p 'process.versions.brotli')"
  libs="$(linked_brotli "$NODE_BIN")"
  if [ -n "$libs" ]; then
    echo "연결 방식 : 외부 라이브러리 연결 (Node 밖의 brotli를 씀)"
    echo "$libs" | sed 's/^/            /'
  else
    echo "연결 방식 : 외부 brotli 연결 없음 (Node 안에 내장)"
  fi
else
  echo "Node 없음: 건너뜀"
fi
echo

echo "=== B) nodejs.org 공식 배포본 비교 ==="
case "$(uname -s)" in
  Darwin) OS=darwin ;;
  Linux) OS=linux ;;
  *) fail "지원하지 않는 OS: $(uname -s)" ;;
esac
case "$(uname -m)" in
  arm64 | aarch64) ARCH=arm64 ;;
  x86_64 | amd64) ARCH=x64 ;;
  *) fail "지원하지 않는 CPU: $(uname -m)" ;;
esac

sha256() {
  if command -v sha256sum >/dev/null; then sha256sum "$1" | cut -d' ' -f1; else shasum -a 256 "$1" | cut -d' ' -f1; fi
}

WORK="$(mktemp -d)" || fail "임시 폴더를 만들 수 없음"
trap 'rm -rf "$WORK"' EXIT

fetch() {
  # 성공하면 node 실행 파일 경로를 출력, 실패하면 이유를 stderr에 쓰고 1 반환
  local v="$1"
  local name="node-v${v}-${OS}-${ARCH}"
  local base="https://nodejs.org/dist/v${v}"
  echo "  받는 중: ${name}.tar.gz" >&2
  curl -fsSL "${base}/${name}.tar.gz" -o "${WORK}/${name}.tar.gz" || { echo "  다운로드 실패: ${base}/${name}.tar.gz" >&2; return 1; }
  curl -fsSL "${base}/SHASUMS256.txt" -o "${WORK}/SHASUMS256-${v}.txt" || { echo "  체크섬 파일 다운로드 실패" >&2; return 1; }
  local expected actual
  expected="$(awk -v f="${name}.tar.gz" '$2 == f {print $1}' "${WORK}/SHASUMS256-${v}.txt")"
  actual="$(sha256 "${WORK}/${name}.tar.gz")"
  [ -n "$expected" ] || { echo "  체크섬 목록에 ${name}.tar.gz 없음" >&2; return 1; }
  [ "$expected" = "$actual" ] || { echo "  SHA256 불일치: ${name}" >&2; return 1; }
  echo "  SHA256 확인 완료" >&2
  tar -xzf "${WORK}/${name}.tar.gz" -C "$WORK" || { echo "  압축 해제 실패" >&2; return 1; }
  echo "${WORK}/${name}/bin/node"
}

rows=""
for v in "$BEFORE" "$AFTER"; do
  bin="$(fetch "$v")" || { echo "  ${v} 건너뜀" >&2; continue; }
  info="$("$bin" -p '[process.versions.node, process.versions.brotli, process.versions.zlib, process.versions.openssl].join(" ")')"
  verdict="$("$bin" "$CHECK" --version "$v" | sed -n 's/^판정 *: *//p')"
  libs="$(linked_brotli "$bin")"
  [ -n "$libs" ] && link="외부" || link="내장"
  rows="${rows}$(printf '%-10s %-10s %-6s %-14s %-10s %s' $info "$link" "$verdict")"$'\n'
done

echo
printf '%-10s %-10s %-6s %-14s %-10s %s\n' "node" "brotli" "연결" "zlib" "openssl" "판정"
# 열 순서: node brotli zlib openssl 연결 판정 → 보기 좋게 다시 배치
echo -n "$rows" | awk '{printf "%-10s %-10s %-6s %-14s %-10s %s\n", $1, $2, $5, $3, $4, $6}'

echo
echo "읽는 법"
echo "  - 공식 배포본 두 버전의 brotli 값이 같다면: 내장 라이브러리 버전 숫자로는 패치 여부를 판정할 수 없다."
echo "  - A에서 '외부 라이브러리 연결'이라면: 그 Node의 Brotli 조치는 Node가 아니라 연결된 brotli 패키지 업데이트로 이뤄진다."
