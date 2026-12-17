#!/bin/sh

set -eu

_setup_rust() {
  [ -f "$HOME/.cargo/env" ] && . "$HOME/.cargo/env"
  if command -v cargo 2>/dev/null; then
    return 0
  else
    curl -fsSL https://sh.rustup.rs -o rustup.sh
    sh rustup.sh -y --profile minimal --default-toolchain none
    rm rustup.sh
    . "$HOME/.cargo/env"
  fi
}

_prepare_android() {
  NDK_VERSION=${NDK_VERSION:-30.0.16248370}
  export ANDROID_HOME="$HOME/android-sdk"
  export NDK_HOME="$ANDROID_HOME/ndk/$NDK_VERSION"
  mkdir -p "$ANDROID_HOME/cmdline-tools"

  curl -fsSL -o cmdlinetools.zip \
    https://dl.google.com/android/repository/commandlinetools-linux_latest.zip
  unzip -q cmdlinetools.zip -d "$ANDROID_HOME/cmdline-tools"
  mv "$ANDROID_HOME/cmdline-tools/cmdline-tools" "$ANDROID_HOME/cmdline-tools/latest"
  rm cmdlinetools.zip
}

platform_version() {
  base_version=$1
  if [ "$base_version" -lt 37 ]; then
    echo "platforms/android-$base_version"
  else
    android sdk list --all |
      grep -o "platforms/android-$base_version.[0-9]\s" |
      tail -n1 |
      tr -d '[:space:]'
  fi
}

_setup_sdk() {
  export PATH="$ANDROID_HOME/cmdline-tools/latest/bin:$PATH"
  android sdk install 'platform-tools' "$(platform_version 37)" \
    'build-tools/37.0.0' "ndk/$NDK_VERSION"
}

# linker bullshit
clang_for() {
  llvm_target=$1
  printf '%s/toolchains/llvm/prebuilt/linux-x86_64/bin/%s28-clang' \
    "$NDK_HOME" "$llvm_target"
}

_setup_linkers() {
  aarch64_clang=$(clang_for aarch64-linux-android)
  armv7_clang=$(clang_for armv7a-linux-androideabi)
  i686_clang=$(clang_for i686-linux-android)
  x86_64_clang=$(clang_for x86_64-linux-android)
  export CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER="$aarch64_clang"
  export CARGO_TARGET_ARMV7_LINUX_ANDROIDEABI_LINKER="$armv7_clang"
  export CARGO_TARGET_I686_LINUX_ANDROID_LINKER="$i686_clang"
  export CARGO_TARGET_X86_64_LINUX_ANDROID_LINKER="$x86_64_clang"
}

# should set up some way to cache this ideally
# but it looks like builds.sr.ht just wipes everything on completion
setup() {
  _prepare_android
  _setup_sdk
  _setup_rust
  _setup_linkers
}

gradle() {
  ./gradlew "$@" --no-daemon --stacktrace \
    -Dorg.gradle.jvmargs="-Xmx2048m -XX:MaxMetaspaceSize=512m" \
    -Porg.gradle.caching=false \
    -Plibklip.debugAbis=arm64-v8a
}

build() {
  gradle assembleDebug
}

lint() {
  cargo clippy --manifest-path=rust/Cargo.toml
  cargo fmt --manifest-path=rust/Cargo.toml --check
  gradle lint ktfmtCheck
  set +e
  ./scripts/lint_report.py -w -L -i app/build/reports/lint-results-debug.xml
  status=$?
  if [ $status -ne 0 ]; then
    echo "Android Lint issues found. See report for details."
    exit $status
  fi
}

main() {
  cmd=
  case ${1?command} in
    build) cmd=build ;;
    lint) cmd=lint ;;
    *) echo "Usage: $0 <build|lint>" && exit 1 ;;
  esac
  setup
  $cmd
}

main "$@"
