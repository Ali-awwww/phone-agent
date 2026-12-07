#!/usr/bin/env bash
# Pre-download the Robolectric android-all runtime jar for SDK 34.
#
# v1.0.31 fix round 5 (CI runs #52-#54: testDebugUnitTest hung to the
# 60-min job timeout with zero test output).
#
# WHY THIS STEP EXISTS
# --------------------
# Robolectric 4.16.1 fetches its Android runtime jar lazily, inside the
# test worker, via org.robolectric.internal.dependency.MavenArtifactFetcher
# (plugins-maven-dependency-resolver 4.16.1, sources jar on Maven Central).
# That fetcher opens a plain URLConnection with NO connect/read timeout,
# NO retry, and an unbounded blocking read (ByteStreams.copy) of the jar.
# A stalled download therefore hangs the test task FOREVER, silently,
# before any test class runs. The jar is 144 MB, so even a healthy
# download takes a while — and every cancelled run (#52 6h, #53 60m,
# #54 60m) saved NO actions/cache entry, because GitHub only saves a
# cache "if the job completes successfully" (docs.github.com, Dependency
# caching reference). The cache-key lottery (hashFiles of
# libs.versions.toml, invalidated by fix round 3's org.json addition)
# made a cold download likely; the cancelled runs made it certain.
#
# WHAT IT DOES
# ------------
# Downloads the artifact Robolectric 4.16.1 actually wants for SDK 34
# (all 27 Robolectric test classes pin @Config(sdk = [34]); no Robolectric
# class runs at the default SDK, so no SDK 36 artifact is needed) into
# exactly the local Maven layout Robolectric reads from:
#   ~/.m2/repository/org/robolectric/android-all-instrumented/
#     14-robolectric-10818077-i7/
#       android-all-instrumented-14-robolectric-10818077-i7.jar (+ .pom,
#       .jar.sha512, .pom.sha512)
# The version string is NOT "34-robolectric-4.16.1" (that coordinate
# 404s on Maven Central). Robolectric 4.16.1's DefaultSdkProvider
# (robolectric-4.16.1-sources.jar) maps API 34 (U) to android version
# "14", robolectric build "10818077", pre-instrumented version 7:
#   version = "14" + "-robolectric-" + "10818077" + "-i7"
# If the jar is already present and verifies, the download is skipped.
# The jar is verified by SIZE and by SHA-512 against the values recorded
# live from Maven Central (see BUILD-1.0.31-FIX5.md §2) — not against the
# downloaded .sha512 file alone. curl gives visible progress, 3 retries,
# and a 300 s per-attempt cap, so a failure here fails FAST with a clear
# error instead of hanging the test task silently.
#
# USAGE: pre-download-android-all.sh [target-dir]
#   target-dir defaults to $HOME/.m2/repository/org/robolectric
#   (the same path the workflow's actions/cache step caches).
# Exit 0 only when the jar is present, the right size, and SHA-512-valid.
set -euo pipefail

ARTIFACT_VERSION="14-robolectric-10818077-i7"
GROUP_PATH="org/robolectric/android-all-instrumented"
BASE_URL="https://repo1.maven.org/maven2"
# Recorded live from Maven Central (repo1.maven.org) in fix round 5:
#   jar Content-Length 151142227, .jar.sha1
#   dd5e1d356107e9d99ebf58beb5329debe2849140
EXPECTED_JAR_SIZE=151142227
EXPECTED_JAR_SHA512="7cdc0b1306e7865f1acd25a363073149654caee5b8e278c5ae37ff4724185724eff39f0b0111800b521e640bb28698d9d2e655134a801569a0f07470e7b5f455"
EXPECTED_POM_SHA512="fb97a3028bb1eb4c4b3d1ab9c23c8b6b245842139f76194afc16afe002a212c2f93baff400a83cb6f35e525d0753e5b13aeda172fbdf0f628b25d21aa4a065d6"

TARGET_DIR="${1:-$HOME/.m2/repository/org/robolectric}"
DEST="$TARGET_DIR/android-all-instrumented/$ARTIFACT_VERSION"
JAR_NAME="android-all-instrumented-$ARTIFACT_VERSION.jar"
POM_NAME="android-all-instrumented-$ARTIFACT_VERSION.pom"

verify_present() {
  [ -f "$DEST/$JAR_NAME" ] || return 1
  [ "$(stat -c%s "$DEST/$JAR_NAME")" = "$EXPECTED_JAR_SIZE" ] || return 1
  echo "$EXPECTED_JAR_SHA512  $DEST/$JAR_NAME" | sha512sum -c - >/dev/null 2>&1 || return 1
  [ -f "$DEST/$POM_NAME" ] || return 1
  echo "$EXPECTED_POM_SHA512  $DEST/$POM_NAME" | sha512sum -c - >/dev/null 2>&1 || return 1
  return 0
}

mkdir -p "$DEST"

if verify_present; then
  echo "android-all $ARTIFACT_VERSION already present and verified in $DEST — skipping download."
  ls -l "$DEST"
  exit 0
fi

echo "Downloading org.robolectric:android-all-instrumented:$ARTIFACT_VERSION ..."
for f in "$JAR_NAME" "$POM_NAME" "$JAR_NAME.sha512" "$POM_NAME.sha512"; do
  echo "--- $f"
  # Do NOT let a curl failure exit under `set -e` before the
  # `::error::` annotation below: capture curl's status, emit the
  # annotation, then exit with curl's own code (e.g. 52 for an
  # unreachable host, 22 for a 404, 23 for a write error), so the
  # CI log carries the script's clear message as well as curl's
  # stderr. (Review nit N1 / QA observation O2: previously a
  # curl-level failure exited with curl's code and the annotation
  # in the verify block was never reached.)
  CURL_STATUS=0
  curl --fail --show-error --location \
    --connect-timeout 30 --max-time 300 \
    --retry 3 --retry-all-errors --retry-delay 5 \
    --progress-bar \
    -o "$DEST/$f" "$BASE_URL/$GROUP_PATH/$ARTIFACT_VERSION/$f" || CURL_STATUS=$?
  if [ "$CURL_STATUS" -ne 0 ]; then
    echo "::error::android-all $ARTIFACT_VERSION download failed for $f (curl exit $CURL_STATUS) — see curl output above."
    exit "$CURL_STATUS"
  fi
done

if ! verify_present; then
  echo "::error::android-all $ARTIFACT_VERSION failed verification after download (size/SHA-512 mismatch or missing files in $DEST)."
  ls -l "$DEST"
  exit 1
fi

echo "android-all $ARTIFACT_VERSION downloaded and verified:"
ls -l "$DEST"
