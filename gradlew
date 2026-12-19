#!/usr/bin/env sh
set -eu
ROOT="$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)"
GRADLE_VERSION=8.9
GRADLE_HOME_DIR="${GRADLE_USER_HOME:-$HOME/.gradle}/manual-dists/gradle-$GRADLE_VERSION"
if command -v gradle >/dev/null 2>&1; then exec gradle -p "$ROOT" "$@"; fi
if [ ! -x "$GRADLE_HOME_DIR/bin/gradle" ]; then
  mkdir -p "$(dirname "$GRADLE_HOME_DIR")"
  ZIP="${TMPDIR:-/tmp}/gradle-$GRADLE_VERSION-bin.zip"
  echo "Gradle $GRADLE_VERSION is not installed; downloading the official distribution..."
  if command -v curl >/dev/null 2>&1; then curl -fL "https://services.gradle.org/distributions/gradle-$GRADLE_VERSION-bin.zip" -o "$ZIP"
  elif command -v wget >/dev/null 2>&1; then wget -O "$ZIP" "https://services.gradle.org/distributions/gradle-$GRADLE_VERSION-bin.zip"
  else echo "Install Gradle $GRADLE_VERSION or add curl/wget." >&2; exit 127; fi
  unzip -q "$ZIP" -d "$(dirname "$GRADLE_HOME_DIR")"
fi
exec "$GRADLE_HOME_DIR/bin/gradle" -p "$ROOT" "$@"
