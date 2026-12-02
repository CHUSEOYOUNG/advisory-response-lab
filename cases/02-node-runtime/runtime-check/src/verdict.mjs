// 런타임 버전을 권고 기준과 비교해 판정한다.
//
// 판정 근거는 Node.js 자체 버전뿐이다.
// process.versions.brotli 같은 내장 라이브러리 버전 문자열은 쓰지 않는다.
// Node는 보안 수정을 cherry-pick으로 가져오기 때문에, 패치된 런타임에서도
// 내장 라이브러리 버전 문자열이 그대로인 경우가 있다. (README의 실험 참고)

export const Verdict = Object.freeze({
  PATCHED: 'PATCHED',           // 권고 기준 이상
  VULNERABLE: 'VULNERABLE',     // 같은 라인의 수정 버전보다 낮음
  END_OF_LIFE: 'END_OF_LIFE',   // 지원 종료 라인. 이 라인에는 패치가 없음
  NOT_COVERED: 'NOT_COVERED',   // 권고보다 새 라인. 그 라인의 릴리스 노트를 따로 확인
});

export function parseVersion(text) {
  const m = /^v?(\d+)\.(\d+)\.(\d+)$/.exec(String(text ?? '').trim());
  if (!m) {
    throw new Error(`Node.js 버전 형식이 아닙니다: ${text}`);
  }
  return { major: Number(m[1]), minor: Number(m[2]), patch: Number(m[3]) };
}

export function compareVersions(a, b) {
  const x = typeof a === 'string' ? parseVersion(a) : a;
  const y = typeof b === 'string' ? parseVersion(b) : b;
  return x.major - y.major || x.minor - y.minor || x.patch - y.patch;
}

export function judge(version, advisory) {
  const v = parseVersion(version);
  const lines = Object.keys(advisory.fixedIn).map(Number);
  const newestLine = Math.max(...lines);
  const fixed = advisory.fixedIn[String(v.major)];

  if (fixed) {
    const patched = compareVersions(v, fixed) >= 0;
    return {
      version: `${v.major}.${v.minor}.${v.patch}`,
      verdict: patched ? Verdict.PATCHED : Verdict.VULNERABLE,
      required: fixed,
      action: patched ? '조치 불필요' : `${fixed} 이상으로 업데이트`,
    };
  }
  if (v.major < newestLine) {
    const target = advisory.fixedIn[String(newestLine)];
    return {
      version: `${v.major}.${v.minor}.${v.patch}`,
      verdict: Verdict.END_OF_LIFE,
      required: null,
      action: `지원 종료 라인이라 패치가 없음. 지원 중인 라인(예: ${target} 이상)으로 이전`,
    };
  }
  return {
    version: `${v.major}.${v.minor}.${v.patch}`,
    verdict: Verdict.NOT_COVERED,
    required: null,
    action: '이 권고보다 새 라인. 해당 라인의 보안 릴리스 노트를 확인',
  };
}

// 외부에서 연결한 라이브러리(예: Homebrew Node가 쓰는 brotli)의 버전을 판정한다.
// fixedIn은 업스트림이 수정을 낸 버전 목록이다 (예: brotli 1.0.10, 1.1.1, 1.2.1).
// 같은 major.minor 라인에 수정 버전이 있으면 그것과 비교하고,
// 모든 수정 버전보다 새 버전이면 수정이 포함된 것으로 본다.
export function judgeSharedLibrary(version, fixedIn) {
  const v = parseVersion(version);
  const fixes = fixedIn.map(parseVersion).sort(compareVersions);
  const sameLine = fixes.find((f) => f.major === v.major && f.minor === v.minor);
  let patched;
  if (sameLine) {
    patched = compareVersions(v, sameLine) >= 0;
  } else {
    patched = compareVersions(v, fixes[fixes.length - 1]) > 0;
  }
  return patched ? Verdict.PATCHED : Verdict.VULNERABLE;
}

// 여러 판정 중 가장 나쁜 것을 고른다.
export function worst(...verdicts) {
  const order = [Verdict.PATCHED, Verdict.NOT_COVERED, Verdict.END_OF_LIFE, Verdict.VULNERABLE];
  return verdicts.reduce((a, b) => (order.indexOf(a) >= order.indexOf(b) ? a : b));
}

export function exitCodeOf(verdict) {
  switch (verdict) {
    case Verdict.PATCHED:
      return 0;
    case Verdict.NOT_COVERED:
      return 2;
    default:
      return 1;
  }
}
