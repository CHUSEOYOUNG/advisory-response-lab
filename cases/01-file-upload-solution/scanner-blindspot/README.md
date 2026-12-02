# 실험: SCA 도구는 벤더 jar를 찾아내는가

## 질문

공공 시스템에는 파일 업로드, 리포팅, 에디터처럼 벤더가 jar를 직접 건네주는 상용 솔루션이 많다. 이런 jar는 Maven 중앙 저장소에 없어서 pom.xml에도 선언되지 않고, `WEB-INF/lib`에 손으로 넣는 경우가 많다.

이런 구성요소도 SCA 도구(Syft, Trivy)의 SBOM과 취약점 결과에 나타나는가?

## 가설

- SCA 도구는 jar 안의 Maven 메타데이터(`META-INF/maven/**/pom.properties`)나 파일 해시로 구성요소를 식별한다.
- 메타데이터가 있는 오픈소스 jar(commons-fileupload)는 이름과 버전이 식별되고, 옛 버전은 취약점 DB와 대조된다.
- 메타데이터가 없는 벤더 jar는 목록에 아예 없거나, 나오더라도 취약점 DB와 연결되지 않는다.

## 실행

```bash
brew install maven syft trivy   # macOS
./run.sh
```

`sample/WEB-INF/lib`에 jar 세 개를 넣고 Syft와 Trivy를 돌린 뒤 결과를 `results/`에 저장한다.

| jar | 출처 | Maven 메타데이터 |
|---|---|---|
| commons-fileupload-1.3.1.jar | Maven 중앙 저장소 (옛 버전) | 있음 |
| commons-fileupload-1.6.0.jar | Maven 중앙 저장소 (1.x 최신) | 있음 |
| com.example.vendormodule-1.0.0.jar | 직접 만든 빈 클래스 | 없음 |

가짜 벤더 jar는 기능이 없는 빈 클래스다. 실제 상용 jar는 라이선스 때문에 쓰지 않는다.

## 결과 (2026-12-02, macOS, Syft 1.57.2, Trivy 0.76.2)

### 1) Syft SBOM

| jar | Syft에 나왔나 | 식별된 이름·버전 |
|---|---|---|
| commons-fileupload-1.3.1 | 나옴 | commons-fileupload 1.3.1 |
| commons-fileupload-1.6.0 | 나옴 | commons-fileupload 1.6.0 |
| com.example.vendormodule-1.0.0 | 나옴 | vendormodule 1.0.0 |
| 같은 벤더 jar를 `module.jar`로 이름만 바꿈 | 나옴 | module **UNKNOWN** |

### 2) Trivy 취약점 검사

| 모드 | commons-fileupload-1.3.1 | commons-fileupload-1.6.0 | 벤더 jar |
|---|---|---|---|
| `trivy fs` | 검사 안 함 (`Supported files ... not found`) | 검사 안 함 | 검사 안 함 |
| `trivy rootfs` | **4건** (CRITICAL 1, HIGH 3) | 0건 | 결과 목록에 없음 |

`trivy rootfs`에서 commons-fileupload 1.3.1에 나온 취약점 중 일부

| CVE | 심각도 | 내용 (Trivy 요약) | 고쳐진 버전 |
|---|---|---|---|
| CVE-2016-1000031 | CRITICAL | DiskFileItem 파일 조작 | 1.3.3 |
| CVE-2025-48976 | HIGH | multipart 헤더 처리 DoS | 1.6.0 |

나머지 HIGH 2건은 `results/trivy.txt`에 있다.

## 해석

**가설과 달랐던 점: 벤더 jar도 SBOM 목록에는 나온다.** 다만 jar 안에 버전 정보가 없어서 Syft는 **파일 이름에서 이름과 버전을 추측**했다. 파일 이름만 바꾸자 버전이 `UNKNOWN`이 됐다. 벤더가 jar 이름을 바꿔서 배포하거나 운영 중에 누가 이름을 바꾸면, SBOM에 적힌 버전은 실제와 다를 수 있다.

**가설대로였던 점: 벤더 jar는 취약점 DB와 연결되지 않는다.** Trivy는 벤더 jar를 결과에 아예 올리지 않았다. 취약점 DB에 그 제품이 없고, Maven 좌표(그룹·이름·버전)도 없기 때문이다. 상용 솔루션 자체의 취약점은 **스캐너가 아니라 공급사 공지와 권고문으로만 알게 된다.**

**예상하지 못한 점: 같은 도구도 모드에 따라 결과가 0건이 된다.** `trivy fs`는 pom.xml 같은 소스 프로젝트를 보는 모드라서 빌드된 jar를 검사하지 않았다. CRITICAL 취약점이 있는 옛 버전이 있는데도 결과는 "찾은 파일 없음"이었다. 배포 산출물(`WEB-INF/lib`, 컨테이너 이미지)을 검사하려면 `rootfs`나 이미지 스캔을 써야 한다. **스캐너 결과 0건이 "안전"을 뜻하지 않을 수 있다.**

**오픈소스는 확인되고, 상용 jar는 안 된다.** 같은 폴더에서 옛 commons-fileupload는 4건이 바로 잡혔고, 최신 버전은 0건이었다. 손으로 넣은 jar라도 오픈소스면 SCA 도구로 확인할 수 있다. 확인할 수 없는 건 상용 jar 자체다.

## 실무에 옮기면

- 벤더 jar는 SBOM에 **수동 항목**으로 넣고, 제품명·버전·공급사·문의처를 함께 적는다. 파일 이름에 의존하지 않는다.
- 사내 저장소(Nexus 등)에 올릴 때 그룹·이름·버전 좌표를 정해 등록하면 이후 도구가 일관되게 식별한다.
- SCA 검사는 소스(pom.xml)와 **배포 산출물** 두 군데서 돌린다.
- 상용 솔루션 목록은 따로 관리하고, 공급사 보안 공지와 기관 권고문을 받는 경로를 정해 둔다.
