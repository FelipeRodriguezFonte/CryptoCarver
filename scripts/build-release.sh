#!/usr/bin/env bash
set -euo pipefail

# Produces the release artifacts for the current OS and architecture and their checksums.
# Platform installers are built afterwards with package_macos.sh or
# package_windows.bat and can be added to the same manifest explicitly.

cd "$(dirname "$0")/.."
source scripts/toolchain.sh
find_java
find_maven


RELEASE_CHANNEL="${RELEASE_CHANNEL:-laboratory}"
case "$RELEASE_CHANNEL" in
  laboratory) RELEASE_PROFILES="release-artifacts" ;;
  stable) RELEASE_PROFILES="release-artifacts,release-stable" ;;
  experimental) RELEASE_PROFILES="release-artifacts,release-experimental" ;;
  *)
    echo "RELEASE_CHANNEL must be laboratory, stable or experimental." >&2
    exit 2
    ;;
esac

git_build_args
"$MAVEN_BIN" -P"$RELEASE_PROFILES" clean package ${GIT_BUILD_ARGS[@]+"${GIT_BUILD_ARGS[@]}"}
VERSION="$("$MAVEN_BIN" -q -DforceStdout help:evaluate -Dexpression=project.version)"
if [ -z "$VERSION" ]; then
  echo "Unable to resolve the Maven project version." >&2
  exit 1
fi

bash scripts/create-release-manifest.sh "$VERSION" "$RELEASE_CHANNEL" \
  "target/cryptocarver-${VERSION}.jar" \
  target/cryptocarver-sbom.json

echo "Release deliverables: dist/release-${VERSION} (channel: ${RELEASE_CHANNEL})"
