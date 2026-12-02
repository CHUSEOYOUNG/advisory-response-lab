#!/usr/bin/env bash
# SCA 도구가 "벤더가 직접 준 jar"를 식별하는지 확인하는 실험.
#
# 준비: Java(JDK), Maven, syft, trivy
#   macOS: brew install maven syft trivy
#
# 만드는 것 (sample/WEB-INF/lib):
#   1) commons-fileupload-1.3.1.jar : Maven 중앙 저장소의 실제 오픈소스 jar (옛 버전)
#   2) commons-fileupload-1.6.0.jar : 같은 라이브러리의 1.x 최신 버전
#   3) com.example.vendormodule-1.0.0.jar : 직접 만든 가짜 벤더 jar.
#      실제 상용 제품처럼 Maven 메타데이터(pom.properties) 없이 클래스만 들어 있다.
#
# 결과: results/ 아래에 syft SBOM과 trivy 결과를 저장한다.
set -euo pipefail
cd "$(dirname "$0")"

rm -rf sample results build
mkdir -p sample/WEB-INF/lib results build/src/com/example/vendormodule

echo "[1/5] 오픈소스 jar 받기 (Maven 중앙 저장소)"
for v in 1.3.1 1.6.0; do
  mvn -q dependency:copy -Dartifact="commons-fileupload:commons-fileupload:${v}" -DoutputDirectory=sample/WEB-INF/lib
done

echo "[2/5] 메타데이터 없는 벤더형 jar 만들기"
cat > build/src/com/example/vendormodule/Module.java <<'EOF'
package com.example.vendormodule;

/** 실험용 빈 클래스. 벤더가 jar로 건네주는 상용 모듈을 흉내 낸 것으로 기능은 없다. */
public class Module {
    public String version() { return "1.0.0"; }
}
EOF
javac -d build/classes build/src/com/example/vendormodule/Module.java
jar --create --file sample/WEB-INF/lib/com.example.vendormodule-1.0.0.jar -C build/classes .

echo "[3/5] syft로 SBOM 만들기"
syft dir:sample -o table > results/syft-table.txt
syft dir:sample -o cyclonedx-json > results/sbom.cdx.json

echo "[4/5] trivy로 취약점 검사"
# 주의: trivy fs 는 pom.xml 같은 소스 프로젝트용이라 빌드된 jar를 분석하지 않는다 (결과 0건).
#       배포 산출물(WEB-INF/lib)의 jar를 보려면 rootfs 모드를 써야 한다.
trivy fs --scanners vuln --format table sample > results/trivy-fs.txt 2>&1 || true
trivy rootfs --scanners vuln --format table sample > results/trivy.txt || true

echo "[5/5] 벤더 jar 이름만 바꿔서 다시 SBOM 만들기"
mv sample/WEB-INF/lib/com.example.vendormodule-1.0.0.jar sample/WEB-INF/lib/module.jar
syft dir:sample -o table > results/syft-table-renamed.txt

echo
echo "=== syft가 찾은 구성요소 ==="
cat results/syft-table.txt
echo
echo "=== 벤더 jar 이름을 바꾼 뒤 ==="
cat results/syft-table-renamed.txt
echo
echo "=== trivy fs (소스 프로젝트 모드) ==="
grep -E "not found|Total:" results/trivy-fs.txt || echo "(results/trivy-fs.txt 참고)"
echo
echo "=== trivy rootfs (배포 산출물 모드) ==="
grep -E "Total:|commons-fileupload|vendormodule|module.jar" results/trivy.txt || echo "(results/trivy.txt 참고)"
