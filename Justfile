set lazy

profile := "debug"
cargo := "cargo"
app_id := "me.isis.klip"
abi := "arm64-v8a"
staging_dir := "staging"
_versions_file := justfile_dir() / "buildSrc" / "src" / "main" / "kotlin" / "Versions.kt"
_expr := 'print if s/.*APP_NAME\s*=\s*"([^"]+)"/$1/'
_version := shell(f"perl -ne '{{_expr}}' {{_versions_file}}")
_suffix := if profile == "debug" { ".debug" } else { "" }
_package := app_id + _suffix
_activity := f"{{_package}}/{{app_id}}.MainActivity"
_build_task := if profile == "debug" { "assembleDebug" } else { "assembleRelease" }
_apk := if profile == "debug" { f"klip-{{abi}}-debug.apk" } else { f"klip-v{{_version}}-{{abi}}.apk" }
_apk_path := justfile_dir() / "app" / "build" / "outputs" / "apk" / profile / _apk

_default:
  @just --list

# run a cargo command in the context of the the rust/ crate
[group('build')]
cargo cmd *args="":
  {{cargo}} {{cmd}} --manifest-path {{justfile_directory()/"rust"/"Cargo.toml"}} {{args}}

# build the APK
[group('build')]
build *args="":
  ./gradlew {{_build_task}} -Plibklip.debugAbis={{abi}} {{args}}

# build and install a release APK regardless of variable settings
[group('release')]
_install-release:
  ./gradlew assembleRelease
  ./scripts/sign {{staging_dir}} app/build/outputs/apk/release/klip-v{{_version}}-{{abi}}.apk
  adb install --user 0 -r {{staging_dir}}/klip-v{{_version}}-{{abi}}-signed.apk

# install the built APK to the connected device
install:
  @just {{if profile == "debug" { "_install-debug" } else { "_install-release" }}}

# sign built APKs
[group('release')]
sign *apks="": build
  ./scripts/sign {{staging_dir}} {{apks}}

# install the built APK to the connected device
[group('test')]
_install-debug: build
  adb install --user 0 -r {{_apk_path}}

# uninstall the APK from the connected device
[group('test')]
uninstall:
  adb uninstall {{_package}}

# launch the application on the connected device
[group('test')]
launch: install
  adb shell am start -n {{_activity}}

# start a logcat for the application
[group('test')]
logcat *args="":
  ./scripts/logcat {{app_id}} {{args}}

# delete all build artifacts
clean: (cargo "clean")
  ./gradlew clean
  find . -type d -name build -exec rm -r {} +

# run linters for kotlin and rust
[group('lint')]
lint: (cargo "clippy") (cargo "fmt --check")
  ./gradlew lint ktfmtCheck
