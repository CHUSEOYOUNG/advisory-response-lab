# 02. Node.js 런타임 보안 릴리스 (2026-10-21)

## 상황

2026년 10월 21일 Node.js가 지원 중인 세 라인에 보안 업데이트를 냈다. 런타임과 내장 구성요소에서 10건을 고쳤고, 그중 가장 주목받은 것은 Node 안에 들어 있는 Brotli 압축 해제 코드의 메모리 오류(CVE-2026-111497)다.

| 라인 | 수정 버전 |
|---|---|
| 22.x (LTS) | 22.23.4 |
| 24.x (LTS) | 24.22.1 |
| 26.x | 26.12.1 |
| 20.x 이하, 홀수 라인 | 지원 종료. 패치 없음 |

- 같은 Brotli 수정은 Brotli 1.2.1, 1.1.1, 1.0.10으로도 배포됐다. Brotli를 내장한 다른 소프트웨어(Python, Bun, Envoy, .NET 등)도 각자 업데이트를 냈다.
- 2026-10-27 CISA가 이 CVE를 실제 악용 확인 목록(KEV)에 올렸다.
- 웹 방화벽 규칙으로 들어오는 요청은 막을 수 있어도, 애플리케이션이 다른 서버에서 받아 오는 Brotli 응답까지 막지는 못한다. 근본 조치는 런타임 업데이트다.

출처: [Node.js 22.23.4 릴리스 노트](https://nodejs.org/en/blog/release/v22.23.4), [The Hacker News](https://thehackernews.com/2026/10/nodejs-brotli-decoder-bug-could-allow.html), [Corgea](https://corgea.com/research/cve-2026-111497-105482-106069-nodejs-brotli-rce-dns-tls-october-2026)

## 이 사례에서 배울 점

| 포인트 | 내용 |
|---|---|
| 의존성 파일에 없는 구성요소 | Brotli는 package.json에 넣는 라이브러리가 아니라 Node 런타임 안에 들어 있다. `npm audit`처럼 lock 파일을 보는 도구는 이 취약점을 알려 주지 않는다. → [실험 1](#실험-1-의존성-파일을-보는-도구는-런타임-취약점을-알려-주는가) |
| 내장 라이브러리 버전 숫자로 판정하면 틀림 | Node는 수정을 cherry-pick으로 가져온다. 공식 배포본은 패치 전(22.23.3)과 후(22.23.4) 모두 `process.versions.brotli`가 `1.1.0`이다(업스트림 수정 버전은 1.1.1). → [실험 2](#실험-2-패치-전후-내장-라이브러리-버전-문자열이-바뀌는가) |
| 설치 경로에 따라 조치 주체가 다름 | Homebrew판 Node는 Brotli를 외부 라이브러리로 연결해 쓴다. 이 경우 Node를 올려도 brotli 패키지가 옛 버전이면 취약하다. 판정 도구가 이 경우를 따로 확인한다. → [실험 2](#실험-2-패치-전후-내장-라이브러리-버전-문자열이-바뀌는가) |
| 조치는 npm 패키지 업데이트가 아니라 런타임 교체 | `npm update`로는 해결되지 않는다. 개발 PC, CI, 컨테이너 이미지, 서버의 Node를 각각 바꿔야 한다. |
| 런타임이 여러 개 | Homebrew, nvm, Volta 등으로 Node가 여러 개 깔려 있으면 하나만 업데이트하고 다른 것이 계속 쓰일 수 있다. → `find-node-runtimes.sh` |
| 지원 종료 라인 | 20.x 이하는 패치가 나오지 않는다. 버전을 올리는 게 아니라 지원 라인으로 옮겨야 한다. |
| 영향 판정 | 신뢰할 수 없는 Brotli 데이터를 푸는 곳이 위험하다. 서버의 요청 본문 처리뿐 아니라 외부 응답을 받는 `fetch`도 해당할 수 있다. 화면 빌드에만 쓰는 개발 PC는 노출이 낮지만, 같은 Node로 다른 도구를 돌리므로 업데이트한다. |

## 대응 절차 적용

| 단계 | 이 사례에서 한 것 |
|---|---|
| 1. 권고 정리 | 위 "상황", [advisory.json](runtime-check/advisory.json) |
| 2. 구성요소 위치 확인 | `find-node-runtimes.sh`로 PC의 모든 Node 찾기. CI·이미지·서버는 [checklist.md](checklist.md) |
| 3. 영향 판정 | `check-node-runtime.mjs`로 버전 판정. 사용 방식 판정은 위 표 마지막 줄 |
| 4. 조치 | 라인별 수정 버전 이상으로 교체, 지원 종료 라인은 이전 |
| 5. 검증 | 각 환경에서 `check-node-runtime.mjs` 실행, CI에서 자동 확인 |
| 6. 개발자용 가이드 | [checklist.md](checklist.md) |

## 도구

### runtime-check: 권고 기준 판정

```bash
cd runtime-check
npm test                                  # 판정 로직 단위 테스트 (27개)
node check-node-runtime.mjs               # 지금 쓰는 Node 판정
node check-node-runtime.mjs --version 22.23.3   # 서버에서 확인한 node -v 값 판정
node check-node-runtime.mjs --json        # CI용
```

- 종료 코드: 0 조치 완료, 1 조치 필요(취약·지원 종료), 2 권고 범위 밖(새 라인, 수동 확인)
- 판정 기준은 [advisory.json](runtime-check/advisory.json)에 있다. 다음 권고가 오면 이 파일만 바꾸면 된다.
- 버전은 숫자 단위로 비교한다. 문자열로 비교하면 `22.9.0`이 `22.23.4`보다 크다고 잘못 판정된다(테스트에 포함).
- 지금 실행 중인 Node를 판정할 때는 외부 연결 라이브러리(brotli)도 확인한다. `--version`으로 다른 환경을 판정할 때는 빌드 정보를 알 수 없으므로, 그 환경에서 직접 실행해야 한다.
- 루트의 GitHub Actions가 CI에서 이 판정을 실행해, 취약한 Node로 빌드하면 실패하게 한다.

### find-node-runtimes.sh: PC에 깔린 Node 전부 찾기

```bash
./find-node-runtimes.sh
```

PATH, nvm, Volta, fnm, asdf, Homebrew 경로를 뒤져 실행 파일마다 버전과 판정을 출력한다. 지금 터미널에서 실제로 실행되는 것에 화살표를 붙인다.

## 실험

### 실험 1: 의존성 파일을 보는 도구는 런타임 취약점을 알려 주는가

```bash
./experiments/lockfile-blindspot.sh
```

결과 (2026-12-02, macOS, Homebrew node@22 22.23.5, Trivy 0.76.2, Syft 1.57.2)

| 확인 | 결과 |
|---|---|
| `npm audit` (빈 프로젝트) | found 0 vulnerabilities |
| `trivy fs` | 검사한 취약 패키지 없음 |
| 같은 프로젝트를 Node 22.23.3에서 실행한다고 가정 | VULNERABLE, 22.23.4 이상 필요 |
| `syft`에 Node 실행 파일을 직접 넣었을 때 | **No packages discovered** (구성요소로 식별하지 못함) |

의존성 검사 결과가 0건이어도 런타임은 취약할 수 있다. 그리고 SBOM 도구에 런타임 실행 파일을 직접 넣어도 식별하지 못하는 경우가 있다. 런타임 버전은 별도 점검(`check-node-runtime.mjs`)으로 확인해야 한다.

### find-node-runtimes.sh 실행 결과

| 시점 | 결과 |
|---|---|
| 처음 실행 | 찾은 Node 없음 (이 맥에는 Node가 설치돼 있지 않았다) |
| `brew install node@22` 후 | `/opt/homebrew/Cellar/node@22/22.23.5_2/bin/node` 한 개, v22.23.5, PATCHED |

설치할 때 Homebrew가 "node@22는 유지보수 단계이고 2027-04-30에 지원이 끝난다"고 경고했다. 지금은 패치된 버전이지만, 지원 종료 전에 다음 LTS 라인으로 옮길 계획이 필요하다. 지원이 끝나면 이번 같은 보안 수정이 더는 나오지 않는다.

### 실험 2: 패치 전후 내장 라이브러리 버전 문자열이 바뀌는가

```bash
./experiments/bundled-version-string.sh 22.23.3 22.23.4
```

두 가지를 본다.

- A) 지금 PC의 Node가 Brotli를 내장했는지, 외부 라이브러리를 연결해 쓰는지 (`otool -L` / `ldd`)
- B) nodejs.org 공식 배포본(패치 전/후)을 임시 폴더에 받아 SHA256을 검증한 뒤 버전 정보만 출력하고 지운다

결과 (2026-12-02, macOS arm64)

| node | 배포 경로 | process.versions.brotli | Brotli 연결 | openssl | 판정 |
|---|---|---|---|---|---|
| 22.23.3 | 공식 macOS 배포본 | 1.1.0 | 내장 | 3.5.8 | VULNERABLE |
| 22.23.4 | 공식 macOS 배포본 | 1.1.0 | 내장 | 3.5.9 | PATCHED |
| 22.23.5 | 공식 Linux 배포본 (작업 환경에서 확인) | 1.1.0 | 내장 | 3.5.9 | PATCHED |
| 22.23.5 | Homebrew node@22 | **1.2.1** | **외부** (`/opt/homebrew/opt/brotli/lib/libbrotlidec.1.dylib`) | | PATCHED |

**발견 1: 공식 배포본은 패치 전후 brotli 값이 같다.** 취약한 22.23.3과 패치된 22.23.4가 모두 `1.1.0`이다. 업스트림 수정 버전은 1.1.1이므로, 이 숫자만 보는 도구나 사람은 **패치된 런타임을 취약하다고 잘못 판정**한다. (OpenSSL은 3.5.8 → 3.5.9로 바뀌었다. 구성요소마다 다르다.)

**발견 2: 같은 Node 버전이라도 설치 경로에 따라 Brotli의 출처가 다르다.** Homebrew판 Node는 Brotli를 내장하지 않고 Homebrew의 brotli 패키지를 연결해 쓴다. 그래서 brotli 값이 연결된 라이브러리 버전(1.2.1)으로 나온다. 이 경우:

- Brotli 수정은 Node 업데이트가 아니라 **brotli 패키지 업데이트**(`brew upgrade brotli`)로 이뤄진다.
- 거꾸로, **Node 버전이 22.23.4 이상이어도 연결된 brotli가 옛 버전이면 취약하다.** Node 버전만 보는 판정은 이 경우를 놓친다.

그래서 판정 도구를 보강했다. `check-node-runtime.mjs`는 `process.config.variables.node_shared_brotli`로 외부 연결 여부를 확인하고, 외부 연결이면 연결된 brotli 버전도 업스트림 수정 버전(1.0.10 / 1.1.1 / 1.2.1)과 비교한다. 둘 중 나쁜 쪽이 최종 판정이다.

보강 후 macOS Homebrew node@22에서 실행한 결과 (2026-12-02):

```
대상 버전   : 22.23.5  [/opt/homebrew/Cellar/node@22/22.23.5_2/bin/node]
판정        : PATCHED

외부 라이브러리: brotli 1.2.1 → PATCHED
  이 Node는 brotli를 내장하지 않고 외부 라이브러리를 연결해 쓴다.
  brotli 수정은 Node가 아니라 이 라이브러리 버전에 달려 있다. (수정 버전: 1.0.10, 1.1.1, 1.2.1)
```

정리하면 판정 근거는 **"그 구성요소를 실제로 배포한 쪽의 기준"**이어야 한다. 내장이면 Node 릴리스 기준, 외부 연결이면 그 라이브러리 패키지 기준이다. 같은 시기 Brotli 수정 때문에 나온 PHP Windows 빌드 재배포도 PHP 버전 번호는 그대로이고 빌드 번호만 바뀌었다. 같은 종류의 문제다. 버전 숫자 하나로 판정하지 말고, 그 구성요소를 배포한 쪽의 릴리스 기준으로 판정한다.

## 한계

- Electron 앱(VS Code 등)처럼 Node를 자체 내장한 프로그램은 찾지 않는다. 그런 앱은 앱 자체 업데이트로 조치한다.
- 판정은 버전 기준이다. 사용 방식(신뢰할 수 없는 Brotli 데이터를 푸는지)은 코드를 보고 따로 판단해야 한다.
