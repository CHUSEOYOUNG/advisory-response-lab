#!/usr/bin/env node
// 사용법
//   node check-node-runtime.mjs                     지금 실행 중인 Node를 판정
//   node check-node-runtime.mjs --version 22.23.3   다른 환경에서 확인한 버전을 판정 (서버의 node -v 결과 등)
//   node check-node-runtime.mjs --json              CI나 다른 도구에서 읽기 좋은 JSON 출력
//   node check-node-runtime.mjs --advisory other.json
//
// 종료 코드: 0 조치 완료, 1 조치 필요(취약·지원 종료), 2 권고 범위 밖(수동 확인)

import { readFileSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

import { exitCodeOf, judge, judgeSharedLibrary, worst } from './src/verdict.mjs';

const here = dirname(fileURLToPath(import.meta.url));

function arg(name) {
  const i = process.argv.indexOf(name);
  return i >= 0 ? process.argv[i + 1] : undefined;
}

const advisoryPath = arg('--advisory') ?? join(here, 'advisory.json');
const advisory = JSON.parse(readFileSync(advisoryPath, 'utf8'));
const target = arg('--version') ?? process.version;
const checkingSelf = arg('--version') === undefined;

const runtime = judge(target, advisory);

// 지금 실행 중인 Node가 외부 라이브러리를 연결해 쓰는 경우, 그 라이브러리 버전도 판정한다.
// (--version으로 다른 환경을 판정할 때는 빌드 정보를 알 수 없으므로 하지 않는다.)
const shared = [];
if (checkingSelf) {
  for (const [name, rule] of Object.entries(advisory.sharedLibraries ?? {})) {
    const isShared = process.config?.variables?.[rule.buildFlag] === true;
    if (!isShared) continue;
    const version = process.versions[name];
    let verdict;
    try {
      verdict = judgeSharedLibrary(version, rule.fixedIn);
    } catch {
      verdict = 'NOT_COVERED';
    }
    shared.push({ name, version, verdict, fixedIn: rule.fixedIn });
  }
}

const overall = worst(runtime.verdict, ...shared.map((s) => s.verdict));

if (process.argv.includes('--json')) {
  const out = { advisory: advisory.id, verdict: overall, runtime, sharedLibraries: shared };
  if (checkingSelf) {
    out.execPath = process.execPath;
    out.bundled = process.versions;
  }
  console.log(JSON.stringify(out, null, 2));
} else {
  console.log(`권고        : ${advisory.title} (${advisory.published})`);
  console.log(`대상 버전   : ${runtime.version}${checkingSelf ? `  [${process.execPath}]` : ''}`);
  console.log(`판정        : ${overall}`);
  console.log(`조치        : ${runtime.action}`);
  for (const s of shared) {
    console.log('');
    console.log(`외부 라이브러리: ${s.name} ${s.version} → ${s.verdict}`);
    console.log(`  이 Node는 ${s.name}를 내장하지 않고 외부 라이브러리를 연결해 쓴다.`);
    console.log(`  ${s.name} 수정은 Node가 아니라 이 라이브러리 버전에 달려 있다. (수정 버전: ${s.fixedIn.join(', ')})`);
    if (s.verdict !== 'PATCHED') {
      console.log(`  조치: 시스템의 ${s.name} 패키지를 업데이트 (예: brew upgrade ${s.name})`);
    }
  }
  if (checkingSelf && shared.length === 0) {
    const { brotli, zlib, openssl, uv } = process.versions;
    console.log('');
    console.log('참고: 내장 구성요소 버전 문자열 (판정 근거로 쓰지 않음)');
    console.log(`  brotli ${brotli} / zlib ${zlib} / openssl ${openssl} / libuv ${uv}`);
    console.log('  Node는 보안 수정을 cherry-pick으로 가져오므로, 패치된 런타임에서도 이 숫자가 그대로일 수 있다.');
  }
}

process.exitCode = exitCodeOf(overall);
