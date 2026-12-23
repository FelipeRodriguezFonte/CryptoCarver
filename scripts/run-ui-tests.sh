#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
PROJECT_ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"
cd "$PROJECT_ROOT"

if ! command -v xvfb-run >/dev/null 2>&1; then
  echo "[ui-tests] xvfb-run is required; install Xvfb on the Linux runner." >&2
  exit 2
fi

if ! command -v mvn >/dev/null 2>&1; then
  echo "[ui-tests] mvn is required; install Maven or use a Maven-enabled runner." >&2
  exit 2
fi

export LIBGL_ALWAYS_SOFTWARE=1
XVFB_SERVER_ARGS="${XVFB_SERVER_ARGS:--screen 0 1920x1080x24}"
# UI tests must not open modal JavaFX dialogs: they block the FX thread and
# make the suite depend on manual interaction. Controllers expose test.mode
# specifically to emit non-modal diagnostics instead.
# Each class releases its toolkit/native rendering state when its fork exits.
# A reused Java 21 software-rendering fork exhausted the existing 3 GiB heap
# across the complete UI suite. Keep the heap and timeouts unchanged.
MAVEN_ARGS=(-q -DrunUiTests=true -Dtest.mode=true -Dprism.order=sw -Dgroups=ui -Dsurefire.reuseForks=false test)
# UI_TEST_PART=1/2 runs every second test class, so that CI can run the parts at the same time.
# The parts split all the classes and Maven keeps those tagged "ui": none can be left out here.
if [[ -n "${UI_TEST_PART:-}" ]]; then
  part="${UI_TEST_PART%/*}"
  parts="${UI_TEST_PART#*/}"
  if [[ ! "$UI_TEST_PART" =~ ^[1-9][0-9]*/[1-9][0-9]*$ ]] || ((part > parts)); then
    echo "[ui-tests] UI_TEST_PART must look like 1/2, not '$UI_TEST_PART'." >&2
    exit 2
  fi
  classes="$(find src/test/java \( -name 'Test*.java' -o -name '*Test.java' -o -name '*Tests.java' -o -name '*TestCase.java' \) \
    -exec basename {} .java \; | LC_ALL=C sort -u | awk -v part="$part" -v parts="$parts" 'NR % parts == part % parts' | paste -sd, -)"
  MAVEN_ARGS+=("-Dtest=$classes" -Dsurefire.failIfNoSpecifiedTests=false)
fi
if (($# > 0)); then
  MAVEN_ARGS+=("$@")
fi

echo "[ui-tests] running opt-in JavaFX suite with Xvfb${UI_TEST_PART:+, part $UI_TEST_PART}"
xvfb-run --auto-servernum --server-args="$XVFB_SERVER_ARGS" mvn "${MAVEN_ARGS[@]}"
echo "[ui-tests] $(find target/surefire-reports -name 'TEST-*.xml' | wc -l | tr -d ' ') test classes ran"
