#!/usr/bin/env bash
# 本地发版门槛：compile -> test -> static check -> package -> 报告归档 -> 校验和
# 用法：在交付目录执行 ./scripts/ci-local.sh
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"

# 本机代理对 Maven Central 不通（直连 200），脚本内固定清掉
unset HTTP_PROXY HTTPS_PROXY http_proxy https_proxy ALL_PROXY all_proxy || true

# 1) 探测 Maven：优先 wrapper（无需本机安装），其次 PATH，最后本机已知路径
if [ -x ./mvnw ]; then
  MVN=(./mvnw)
elif command -v mvn >/dev/null 2>&1; then
  MVN=(mvn)
elif [ -x ../.tmp/maven/apache-maven-3.9.9/bin/mvn ]; then
  MVN=(../.tmp/maven/apache-maven-3.9.9/bin/mvn)
else
  echo "ERROR: 未找到 Maven。请使用 ./mvnw，或安装 Maven 并加入 PATH。" >&2
  exit 1
fi

VERSION="$(awk '/<artifactId>intern-helper<\/artifactId>/{found=1;next} found && /<version>/{gsub(/.*<version>|<\/version>.*/,"");print;exit}' pom.xml)"
if [ -z "$VERSION" ]; then
  echo "ERROR: 无法从 pom.xml 读取项目版本" >&2
  exit 1
fi

STAMP="$(date +%Y%m%d-%H%M%S)"
REPORT_DIR="ci-reports/${VERSION}-${STAMP}"
mkdir -p "$REPORT_DIR"

echo "==> [1/6] 清理旧产物"
rm -f target/intern-helper-*.jar

echo "==> [2/6] 编译"
"${MVN[@]}" -q -DskipTests compile

echo "==> [3/6] 全套测试（失败即退出，不产出 jar）"
"${MVN[@]}" -q test

echo "==> [4/6] 静态检查（Checkstyle 首期只告警，不阻断）"
if ! "${MVN[@]}" -q checkstyle:check -Dcheckstyle.failOnViolation=false; then
  echo "WARN: Checkstyle 未通过，按首期约定只告警不阻断" >&2
fi

echo "==> [5/6] 打包"
"${MVN[@]}" -q -DskipTests package

JAR="target/intern-helper-${VERSION}.jar"
if [ ! -f "$JAR" ]; then
  echo "ERROR: 打包未产出 $JAR" >&2
  exit 1
fi

cp -R target/surefire-reports "$REPORT_DIR/" 2>/dev/null || true
cp "$JAR" "$REPORT_DIR/"

python3 - "$REPORT_DIR" > "$REPORT_DIR/summary.txt" <<'PY' 2>/dev/null || \
  echo "WARN: 无法生成测试汇总（python3 不可用）" > "$REPORT_DIR/summary.txt"
import glob, sys, xml.etree.ElementTree as ET
root = sys.argv[1]
t = f = e = s = 0
for p in glob.glob(root + '/surefire-reports/TEST-*.xml'):
    r = ET.parse(p).getroot()
    t += int(r.get('tests', 0)); f += int(r.get('failures', 0))
    e += int(r.get('errors', 0)); s += int(r.get('skipped', 0))
print(f'version={root.split("/")[1]}\ntests={t} failures={f} errors={e} skipped={s}')
PY

echo "==> [6/6] 生成 SHA256SUMS（在归档目录内执行）"
# 不用 xargs：归档含大量小文件时环境变量可能超出 exec 上限
(cd "$REPORT_DIR" && python3 - <<'PY'
import hashlib, pathlib
root = pathlib.Path('.')
lines = []
for p in sorted(root.rglob('*')):
    if p.is_file() and p.name != 'SHA256SUMS':
        digest = hashlib.sha256(p.read_bytes()).hexdigest()
        lines.append(f'{digest}  {p.as_posix()}')
pathlib.Path('SHA256SUMS').write_text('\n'.join(lines) + '\n', encoding='utf-8')
print(f'SHA256SUMS: {len(lines)} files')
PY
)

echo "OK: 版本 $VERSION 全部门槛通过"
echo "   jar      : $JAR"
echo "   归档目录 : $REPORT_DIR"
cat "$REPORT_DIR/summary.txt"
