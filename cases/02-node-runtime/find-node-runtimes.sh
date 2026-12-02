#!/usr/bin/env bash
# 이 PC에 설치된 Node.js 실행 파일을 전부 찾아 버전과 권고 판정을 보여 준다.
#
# "업데이트했는데 예전 버전이 계속 돈다"는 문제는 대부분 Node가 여러 개 깔려 있어서 생긴다.
# (Homebrew, nvm, Volta, fnm, asdf, 공식 설치 파일 ...)
#
# 사용법: ./find-node-runtimes.sh
# macOS 기본 bash(3.2)에서도 돌아가도록 작성했다.
set -uo pipefail
cd "$(dirname "$0")"

CHECK="runtime-check/check-node-runtime.mjs"

candidates() {
  # PATH에 있는 것 전부 (먼저 나오는 것이 실제로 실행되는 것)
  which -a node 2>/dev/null
  # 버전 관리 도구와 패키지 관리자 경로
  for p in \
    "$HOME"/.nvm/versions/node/*/bin/node \
    "$HOME"/.volta/tools/image/node/*/bin/node \
    "$HOME"/.local/share/fnm/node-versions/*/installation/bin/node \
    "$HOME/Library/Application Support/fnm/node-versions"/*/installation/bin/node \
    "$HOME"/.asdf/installs/nodejs/*/bin/node \
    /opt/homebrew/Cellar/node*/*/bin/node \
    /usr/local/Cellar/node*/*/bin/node \
    /usr/local/bin/node \
    /usr/bin/node; do
    [ -x "$p" ] && echo "$p"
  done
}

realpath_of() {
  # macOS 기본 환경에도 있는 python 없이 동작하도록 cd + pwd -P 사용
  local f="$1"
  while [ -L "$f" ]; do
    local target
    target="$(readlink "$f")"
    case "$target" in
      /*) f="$target" ;;
      *) f="$(dirname "$f")/$target" ;;
    esac
  done
  echo "$(cd "$(dirname "$f")" && pwd -P)/$(basename "$f")"
}

ACTIVE="$(command -v node 2>/dev/null || true)"
ACTIVE_REAL=""
[ -n "$ACTIVE" ] && ACTIVE_REAL="$(realpath_of "$ACTIVE")"

printf '%-8s %-10s %-12s %s\n' "사용중" "버전" "판정" "경로"
candidates | while IFS= read -r n; do realpath_of "$n"; done | sort -u | while IFS= read -r n; do
  v="$("$n" -v 2>/dev/null)" || continue
  # 찾은 실행 파일로 판정 스크립트를 돌린다 (PATH에 node가 없어도 동작)
  verdict="$("$n" "$CHECK" --version "$v" 2>/dev/null | sed -n 's/^판정 *: *//p')"
  mark=""
  [ "$n" = "$ACTIVE_REAL" ] && mark="  ←"
  printf '%-8s %-10s %-12s %s\n' "$mark" "$v" "${verdict:-?}" "$n"
done

echo
echo "지금 터미널에서 'node'를 치면 실행되는 것: ${ACTIVE:-없음 (이 PC에서 찾은 Node가 없다)}"
echo "확인할 것"
echo "  - 화살표(←)가 붙은 런타임이 PATCHED인가?"
echo "  - IDE, 빌드 도구, 서비스(pm2, systemd 등)가 다른 경로의 Node를 쓰고 있지 않은가?"
echo "  - 쓰지 않는 옛 런타임은 지워도 되는가?"
