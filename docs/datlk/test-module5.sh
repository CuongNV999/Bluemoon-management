#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/../.." && pwd)"
cd "$ROOT"
# Chỉ chạy module5; gọi Surefire 3.x trực tiếp vì pom chung chưa khóa phiên bản JUnit5-compatible.
# MODULE5_TEST_DB_URL/USER/PASSWORD bật integration tests trên schema test độc lập.
# Chạy: xvfb-run -a bash docs/datlk/test-module5.sh (Linux không có màn hình).
mvn -B test-compile org.apache.maven.plugins:maven-surefire-plugin:3.2.5:test \
  -Dtest='com.bluemoon.module5.*Test' -Dbluemoon.module5.autoload=false "$@"
