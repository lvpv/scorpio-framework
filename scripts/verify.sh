#!/usr/bin/env bash
# 本地与 CI 共用：编译、契约测试、enforcer、ArchUnit。
set -euo pipefail
cd "$(dirname "$0")/.."
export JAVA_HOME="${JAVA_HOME:-/Library/Java/JavaVirtualMachines/liberica-jdk-21.jdk/Contents/Home}"
mvn -B verify
