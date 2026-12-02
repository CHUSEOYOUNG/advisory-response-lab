import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { test } from 'node:test';

import { Verdict, compareVersions, exitCodeOf, judge, judgeSharedLibrary, parseVersion, worst } from '../src/verdict.mjs';

const advisory = JSON.parse(readFileSync(new URL('../advisory.json', import.meta.url), 'utf8'));

const cases = [
  // [버전, 기대 판정]
  ['22.23.3', Verdict.VULNERABLE],
  ['v22.23.4', Verdict.PATCHED],     // node -v 출력 그대로(v 접두사)
  ['22.23.5', Verdict.PATCHED],
  ['22.9.0', Verdict.VULNERABLE],    // 문자열 비교면 "22.9" > "22.23"으로 잘못 판정됨
  ['24.22.0', Verdict.VULNERABLE],
  ['24.22.1', Verdict.PATCHED],
  ['26.12.0', Verdict.VULNERABLE],
  ['26.12.1', Verdict.PATCHED],
  ['26.14.0', Verdict.PATCHED],
  ['20.19.5', Verdict.END_OF_LIFE],  // 지원 종료: 패치 없음
  ['18.20.8', Verdict.END_OF_LIFE],
  ['23.11.1', Verdict.END_OF_LIFE],  // 홀수 라인도 지원 종료
  ['25.9.0', Verdict.END_OF_LIFE],
  ['27.1.0', Verdict.NOT_COVERED],   // 권고 이후 라인: 따로 확인
];

for (const [version, expected] of cases) {
  test(`${version} → ${expected}`, () => {
    assert.equal(judge(version, advisory).verdict, expected);
  });
}

test('취약 판정에는 같은 라인의 수정 버전을 안내한다', () => {
  const r = judge('24.21.0', advisory);
  assert.equal(r.required, '24.22.1');
  assert.match(r.action, /24\.22\.1/);
});

test('버전은 숫자 단위로 비교한다', () => {
  assert.ok(compareVersions('22.9.0', '22.23.4') < 0);
  assert.ok(compareVersions('22.23.10', '22.23.4') > 0);
  assert.equal(compareVersions('v22.23.4', '22.23.4'), 0);
});

test('버전 형식이 아니면 판정하지 않는다', () => {
  for (const bad of ['', 'lts', '22', '22.23', 'v22.23.4-rc.1', null]) {
    assert.throws(() => parseVersion(bad));
  }
});

// 외부 연결 라이브러리(brotli) 판정: 업스트림 수정 버전 1.0.10 / 1.1.1 / 1.2.1
const brotliFixes = advisory.sharedLibraries.brotli.fixedIn;
const sharedCases = [
  ['1.1.0', Verdict.VULNERABLE], // 공식 배포본이 표시하는 값. 외부 연결이라면 실제로 취약
  ['1.1.1', Verdict.PATCHED],
  ['1.2.0', Verdict.VULNERABLE],
  ['1.2.1', Verdict.PATCHED],    // macOS Homebrew node@22에서 확인한 값
  ['1.0.9', Verdict.VULNERABLE],
  ['1.0.10', Verdict.PATCHED],   // 숫자 비교 (문자열이면 1.0.10 < 1.0.9)
  ['1.3.0', Verdict.PATCHED],    // 모든 수정 버전보다 새 버전
  ['0.6.0', Verdict.VULNERABLE],
];
for (const [version, expected] of sharedCases) {
  test(`외부 brotli ${version} → ${expected}`, () => {
    assert.equal(judgeSharedLibrary(version, brotliFixes), expected);
  });
}

test('Node 버전이 패치돼도 외부 brotli가 취약하면 전체 판정은 취약', () => {
  const runtime = judge('22.23.5', advisory).verdict;
  const lib = judgeSharedLibrary('1.1.0', brotliFixes);
  assert.equal(worst(runtime, lib), Verdict.VULNERABLE);
  assert.equal(worst(runtime, judgeSharedLibrary('1.2.1', brotliFixes)), Verdict.PATCHED);
});

test('종료 코드: 조치 완료 0, 조치 필요 1, 범위 밖 2', () => {
  assert.equal(exitCodeOf(Verdict.PATCHED), 0);
  assert.equal(exitCodeOf(Verdict.VULNERABLE), 1);
  assert.equal(exitCodeOf(Verdict.END_OF_LIFE), 1);
  assert.equal(exitCodeOf(Verdict.NOT_COVERED), 2);
});
