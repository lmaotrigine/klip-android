# this flake only provides dev shells for x86_64-linux systems.
# Android does not ship the necessary build toold for ARM, and nix-darwin is
# out of scope.
# the default shell only provides the Android components, and assumes
# that rustup and other dev tools are already installed.
# a #full shell is also provided which provides a complete build environment.
{
  inputs = {
    nixpkgs.url = "github:NixOS/nixpkgs/nixos-unstable";
    rust-overlay = {
      url = "github:oxalica/rust-overlay";
      inputs.nixpkgs.follows = "nixpkgs";
    };
  };
  outputs =
    {
      self,
      nixpkgs,
      rust-overlay,
    }:
    let
      pkgs = import nixpkgs {
        system = "x86_64-linux";
        config = {
          allowUnfree = true;
          android_sdk.accept_license = true;
        };
        overlays = [ (import rust-overlay) ];
      };
      findLatest =
        major:
        let
          prefix = "v${major}";
          cands = builtins.attrNames pkgs.androidenv.androidPkgs.all.packages.platforms;
          matches = builtins.filter (name: name == prefix || pkgs.lib.hasPrefix "${prefix}_" name) cands;
          vers = map (name: pkgs.lib.replaceStrings [ "_" ] [ "." ] (pkgs.lib.removePrefix "v" name)) matches;
          sorted = pkgs.lib.sort (a: b: builtins.compareVersions a b > 0) vers;
        in
        builtins.head sorted;
      minSdk = "28";
      buildToolsVersion = "37.0.0";
      androidComposition = pkgs.androidenv.composeAndroidPackages {
        buildToolsVersions = [ buildToolsVersion ];
        platformVersions = [ (findLatest "37") ];
        includeEmulator = false;
        includeSystemImages = false;
        includeNDK = true;
        ndkVersions = [ "30.0.16248370" ];
        includeSources = false;
      };
      sdk = androidComposition.androidsdk;
      ndk = "${sdk}/libexec/android-sdk/ndk-bundle";
      ndkTools = "${ndk}/toolchains/llvm/prebuilt/linux-x86_64/bin";
      # rust stuff
      targets = [
        "aarch64-linux-android"
        "armv7-linux-androideabi"
        "i686-linux-android"
        "x86_64-linux-android"
      ];
      rustToolchain = pkgs.pkgsBuildHost.rust-bin.fromRustupToolchainFile ./rust-toolchain.toml;
      androidTarget =
        target: if target == "armv7-linux-androideabi" then "armv7a-linux-androideabi" else target;
      envVar =
        target:
        let
          upper = pkgs.lib.toUpper (builtins.replaceStrings [ "-" ] [ "_" ] target);
        in
        "CARGO_TARGET_${upper}_LINKER";
      linkers = builtins.listToAttrs (
        map (t: {
          name = envVar t;
          value = "${ndk}/toolchains/llvm/prebuilt/linux-x86_64/bin/${androidTarget t}${minSdk}-clang";
        }) targets
      );
      shellFn =
        p:
        pkgs.mkShell (
          linkers
          // {
            packages = p ++ [ sdk ];
            ANDROID_HOME = "${sdk}/libexec/android-sdk";
            NDK_HOME = "${ndk}";
            GRADLE_OPTS = "-Dorg.gradle.project.android.aapt2FromMavenOverride=${sdk}/libexec/android-sdk/build-tools/${buildToolsVersion}/aapt2";
            shellHook = ''
              export PATH="$PATH:${sdk}/libexec/android-sdk/build-tools/${buildToolsVersion}"
            '';
          }
        );

    in
    {
      devShells.x86_64-linux = {
        default = shellFn [ ];
        full = shellFn [
          pkgs.jdk
          pkgs.jq
          pkgs.just
          rustToolchain
        ];
      };
    };
}
