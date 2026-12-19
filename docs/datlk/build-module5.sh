#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/../.." && pwd)"
cd "$ROOT"
OUT="$ROOT/target/datlk-module5"
mvn -B compile dependency:copy-dependencies -DincludeScope=runtime -DoutputDirectory="$OUT/lib"
mkdir -p "$OUT/config"
jar --create --file "$OUT/app.jar" --main-class com.bluemoon.controller.module5_payment.PaymentModuleLauncher -C target/classes .
cp src/main/resources/db.properties.example "$OUT/config/db.properties.example"
cat > "$OUT/run.sh" <<'RUN'
#!/usr/bin/env bash
set -euo pipefail
cd -- "$(dirname -- "${BASH_SOURCE[0]}")"
if [[ ! -f config/db.properties ]]; then
  printf 'Hãy copy config/db.properties.example thành config/db.properties và cấu hình DB riêng.\n' >&2
  exit 1
fi
exec java -cp 'config:app.jar:lib/*' com.bluemoon.controller.module5_payment.PaymentModuleLauncher "$@"
RUN
cat > "$OUT/run.bat" <<'RUN'
@echo off
cd /d "%~dp0"
if not exist config\db.properties (
  echo Hay copy config\db.properties.example thanh config\db.properties va cau hinh DB rieng.
  pause
  exit /b 1
)
java -cp "config;app.jar;lib/*" com.bluemoon.controller.module5_payment.PaymentModuleLauncher %*
RUN
chmod +x "$OUT/run.sh"
printf '\nĐã build Module 5: %s\n' "$OUT"
printf 'Cần JDK 17+ và thư viện JavaFX đúng hệ điều hành. Bản Linux không tự chạy trên Windows.\n'
