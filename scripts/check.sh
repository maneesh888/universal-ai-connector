#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
MODE="${1:---full}"

usage() {
  cat <<'EOF'
Usage: ./scripts/check.sh [--hygiene|--quick|--full]

  --hygiene  Validate shell syntax, secrets, and whitespace, including untracked files.
  --quick    Run hygiene plus deterministic JVM, Android, iOS Simulator, and consumer checks.
  --full     Run quick coverage plus XCFramework, Swift Package, iOS app-extension, and simulator/device sample checks.
             This is the default.
EOF
}

run_hygiene() {
  local preflight_mode="${1:---hygiene}"

  "$ROOT/scripts/check-environment.sh" "$preflight_mode"

  while IFS= read -r shell_file; do
    bash -n "$ROOT/$shell_file"
  done < <(git -C "$ROOT" ls-files '*.sh' '.githooks/*')

  python3 -I "$ROOT/scripts/tests/verification-policy-test.py"
  "$ROOT/scripts/tests/agent-execution-workflow-policy-test.sh"
  python3 -I -B "$ROOT/scripts/tests/agent-read-only-guard-test.py"
  python3 -I -B "$ROOT/scripts/tests/sample-parity-test.py"
  python3 -I -B "$ROOT/scripts/tests/openrouter-limits-test.py"
  python3 -I -B "$ROOT/scripts/tests/openrouter-diagnostic-test.py"
  python3 -I -B "$ROOT/scripts/native-notices.py"
  python3 -I -B "$ROOT/scripts/tests/native-notices-test.py"
  python3 -I -B "$ROOT/scripts/tests/maven-inventory-test.py"
  python3 -I -B "$ROOT/scripts/tests/maven-distribution-test.py"
  python3 -I -B "$ROOT/scripts/tests/maven-signing-test.py"
  python3 -I -B "$ROOT/scripts/tests/central-publication-test.py"
  python3 -I -B "$ROOT/scripts/tests/apple-distribution-test.py"
  "$ROOT/scripts/check-apple-distribution.sh" metadata
  "$ROOT/scripts/tests/environment-preflight-test.sh"
  "$ROOT/scripts/secret-scan.sh"
  "$ROOT/scripts/tests/secret-scan-test.sh"
  "$ROOT/scripts/tests/local-config-worktree-test.sh"
  "$ROOT/scripts/tests/gradle-wrapper-policy-test.sh"
  "$ROOT/scripts/tests/dependabot-policy-test.sh"
  "$ROOT/scripts/tests/xcode-mcp-workflow-policy-test.sh"
  "$ROOT/scripts/check-distribution-metadata.sh"
  "$ROOT/scripts/tests/distribution-metadata-test.sh"
  "$ROOT/scripts/tests/distribution-readiness-test.sh"
  "$ROOT/scripts/check-contracts.sh" --layout-only
  "$ROOT/scripts/check-sample-parity.sh" --catalog
  git -C "$ROOT" diff --check

  local temp_index_directory
  local temp_index
  local temp_object_directory
  local repository_object_directory
  temp_index_directory="$(mktemp -d)"
  temp_index="$temp_index_directory/index"
  temp_object_directory="$temp_index_directory/objects"
  repository_object_directory="$(git -C "$ROOT" rev-parse --git-path objects)"
  mkdir -p "$temp_object_directory"

  GIT_INDEX_FILE="$temp_index" \
    GIT_OBJECT_DIRECTORY="$temp_object_directory" \
    GIT_ALTERNATE_OBJECT_DIRECTORIES="$repository_object_directory" \
    git -C "$ROOT" read-tree --empty
  GIT_INDEX_FILE="$temp_index" \
    GIT_OBJECT_DIRECTORY="$temp_object_directory" \
    GIT_ALTERNATE_OBJECT_DIRECTORIES="$repository_object_directory" \
    git -C "$ROOT" add --intent-to-add .
  GIT_INDEX_FILE="$temp_index" \
    GIT_OBJECT_DIRECTORY="$temp_object_directory" \
    GIT_ALTERNATE_OBJECT_DIRECTORIES="$repository_object_directory" \
    git -C "$ROOT" diff --check
  rm -rf "$temp_index_directory"

  echo "Adidi Universal AI Connector hygiene checks passed."
}

run_script_tests() {
  "$ROOT/scripts/tests/native-notice-cache-test.sh"
  "$ROOT/scripts/tests/check-live-test.sh"
  "$ROOT/scripts/tests/launch-ios-live-sample-test.sh"
  "$ROOT/scripts/tests/ios-sample-result-test.sh"
  python3 -B "$ROOT/scripts/tests/android-live-seed-test.py"
  "$ROOT/scripts/tests/live-impact-test.sh"
  "$ROOT/scripts/tests/pre-push-live-test.sh"
  "$ROOT/scripts/tests/live-workflow-policy-test.sh"
  "$ROOT/scripts/tests/ordinary-ci-secretless-test.sh"
  "$ROOT/scripts/tests/provider-boundary-test.sh"
  "$ROOT/scripts/tests/run-android-sample-test.sh"
  "$ROOT/scripts/tests/xcframework-header-audit-test.sh"
}

run_cross_platform_gradle_checks() {
  "$ROOT/scripts/check-contracts.sh" --all

  "$ROOT/gradlew" \
    :bridge:bundleAndroidMainAar \
    :bridge:checkKotlinAbi \
    :samples:jvm-console:consumerCheck \
    :samples:host-controller:test \
    :samples:desktop:consumerCheck \
    :samples:android:consumerCheck

  python3 -I "$ROOT/scripts/sample-parity.py" kotlin

  verify_platform_packaging_boundaries
}

verify_platform_packaging_boundaries() {
  local library_version
  local jvm_jar
  local android_aar="$ROOT/bridge/build/outputs/aar/bridge.aar"
  local temp_artifact_directory
  local jvm_listing
  local android_listing
  local android_classes_jar
  local jar_command
  local javap_command
  local scan_status

  library_version="$(
    awk -F= '
      $1 == "VERSION_NAME" {
        sub(/^[^=]*=/, "")
        print
      }
    ' "$ROOT/gradle.properties"
  )"
  if [[ -z "$library_version" ]]; then
    echo "Could not resolve VERSION_NAME for the JVM packaging boundary check." >&2
    return 1
  fi
  jvm_jar="$ROOT/bridge/build/libs/bridge-jvm-$library_version.jar"

  jar_command="$("$ROOT/scripts/resolve-jdk-tool.sh" jar)" || return 1
  javap_command="$("$ROOT/scripts/resolve-jdk-tool.sh" javap)" || return 1
  if ! command -v unzip >/dev/null 2>&1; then
    echo "Apple packaging boundary check requires unzip." >&2
    return 1
  fi
  if [[ ! -f "$jvm_jar" ]]; then
    echo "Expected JVM artifact is missing: $jvm_jar" >&2
    return 1
  fi
  if [[ ! -f "$android_aar" ]]; then
    echo "Expected Android artifact is missing: $android_aar" >&2
    return 1
  fi

  temp_artifact_directory="$(mktemp -d)"
  jvm_listing="$temp_artifact_directory/jvm-classes.txt"
  android_listing="$temp_artifact_directory/android-classes.txt"
  android_classes_jar="$temp_artifact_directory/classes.jar"

  if ! "$jar_command" tf "$jvm_jar" >"$jvm_listing"; then
    rm -rf -- "$temp_artifact_directory"
    echo "Could not inspect JVM artifact: $jvm_jar" >&2
    return 1
  fi
  if grep -q '^com/myadidi/universalai/apple/.*\.class$' "$jvm_listing"; then
    rm -rf -- "$temp_artifact_directory"
    echo "JVM artifact must not contain Apple bridge classes: $jvm_jar" >&2
    return 1
  else
    scan_status=$?
    if (( scan_status != 1 )); then
      rm -rf -- "$temp_artifact_directory"
      echo "Could not scan JVM artifact listing: $jvm_jar" >&2
      return 1
    fi
  fi
  if grep -q '^com/myadidi/universalai/poc/.*\.class$' "$jvm_listing"; then
    rm -rf -- "$temp_artifact_directory"
    echo "JVM artifact must not contain retired POC classes: $jvm_jar" >&2
    return 1
  else
    scan_status=$?
    if (( scan_status != 1 )); then
      rm -rf -- "$temp_artifact_directory"
      echo "Could not scan JVM artifact listing for retired POC classes: $jvm_jar" >&2
      return 1
    fi
  fi

  if ! unzip -qq "$android_aar" classes.jar -d "$temp_artifact_directory"; then
    rm -rf -- "$temp_artifact_directory"
    echo "Could not extract classes.jar from Android artifact: $android_aar" >&2
    return 1
  fi
  if [[ ! -f "$android_classes_jar" ]]; then
    rm -rf -- "$temp_artifact_directory"
    echo "Android artifact does not contain classes.jar: $android_aar" >&2
    return 1
  fi
  if ! "$jar_command" tf "$android_classes_jar" >"$android_listing"; then
    rm -rf -- "$temp_artifact_directory"
    echo "Could not inspect Android classes.jar from: $android_aar" >&2
    return 1
  fi
  if grep -q '^com/myadidi/universalai/apple/.*\.class$' "$android_listing"; then
    rm -rf -- "$temp_artifact_directory"
    echo "Android artifact must not contain Apple bridge classes: $android_aar" >&2
    return 1
  else
    scan_status=$?
    if (( scan_status != 1 )); then
      rm -rf -- "$temp_artifact_directory"
      echo "Could not scan Android artifact listing: $android_aar" >&2
      return 1
    fi
  fi
  if grep -q '^com/myadidi/universalai/poc/.*\.class$' "$android_listing"; then
    rm -rf -- "$temp_artifact_directory"
    echo "Android artifact must not contain retired POC classes: $android_aar" >&2
    return 1
  else
    scan_status=$?
    if (( scan_status != 1 )); then
      rm -rf -- "$temp_artifact_directory"
      echo "Could not scan Android artifact listing for retired POC classes: $android_aar" >&2
      return 1
    fi
  fi

  verify_public_artifact_signatures \
    "$jvm_listing" \
    "$jvm_jar" \
    "$temp_artifact_directory/jvm-public-signatures.txt" \
    "JVM" \
    "$javap_command"
  verify_public_artifact_signatures \
    "$android_listing" \
    "$android_classes_jar" \
    "$temp_artifact_directory/android-public-signatures.txt" \
    "Android" \
    "$javap_command"

  rm -rf -- "$temp_artifact_directory"
  echo "Platform classes, public signatures, and provider DTO boundaries passed."
}

verify_public_artifact_signatures() {
  local listing="$1"
  local artifact="$2"
  local signatures="$3"
  local label="$4"
  local javap_command="$5"
  local class_entry
  local class_name
  local scan_status

  : > "$signatures"
  while IFS= read -r class_entry; do
    case "$class_entry" in
      com/myadidi/universalai/connector/internal/* | *'$'* | module-info.class)
        continue
        ;;
      com/myadidi/universalai/connector/*.class | \
        com/myadidi/universalai/connector/contract/*.class | \
        com/myadidi/universalai/connector/contract/*/*.class)
        class_name="${class_entry%.class}"
        class_name="${class_name//\//.}"
        if ! "$javap_command" -public -classpath "$artifact" "$class_name" >> "$signatures"; then
          echo "Could not inspect $label public artifact signature: $class_name" >&2
          return 1
        fi
        ;;
    esac
  done < "$listing"

  if grep -Eq \
    'com\.myadidi\.universalai\.connector\.internal\.provider\.(openai|anthropic|openrouter|openaicompatible)\.|(OpenAi|Anthropic|OpenRouter)[A-Za-z0-9_]*(Wire|Adapter|Translator)' \
    "$signatures"; then
    echo "$label public artifact signatures expose a provider implementation or wire DTO." >&2
    return 1
  else
    scan_status=$?
    if (( scan_status != 1 )); then
      echo "Could not scan $label public artifact signatures." >&2
      return 1
    fi
  fi
}

run_quick() {
  run_hygiene --quick
  run_script_tests
  run_cross_platform_gradle_checks
  echo "Adidi Universal AI Connector quick checks passed."
}

run_full() {
  run_hygiene --full
  run_script_tests
  run_cross_platform_gradle_checks

  # Build once, then reuse the artifact for package and consumer checks.
  "$ROOT/scripts/build-xcframework.sh"
  UAC_SKIP_XCFRAMEWORK_BUILD=1 "$ROOT/scripts/test-swift-package.sh"
  UAC_SKIP_XCFRAMEWORK_BUILD=1 "$ROOT/scripts/check-sample-parity.sh" --ios
  UAC_SKIP_XCFRAMEWORK_BUILD=1 "$ROOT/scripts/build-app-extension-consumer.sh"
  UAC_SKIP_XCFRAMEWORK_BUILD=1 "$ROOT/scripts/build-sample.sh"
  UAC_SKIP_XCFRAMEWORK_BUILD=1 "$ROOT/scripts/build-sample-device.sh"
  "$ROOT/scripts/check-maven-distribution.sh" local
  "$ROOT/scripts/check-apple-distribution.sh" build

  echo "Adidi Universal AI Connector complete deterministic checks passed."
}

case "$MODE" in
  --hygiene|hygiene)
    run_hygiene --hygiene
    ;;
  --quick|quick)
    run_quick
    ;;
  --full|full)
    run_full
    ;;
  --help|-h|help)
    usage
    ;;
  *)
    echo "Unknown check mode: $MODE" >&2
    usage >&2
    exit 2
    ;;
esac
