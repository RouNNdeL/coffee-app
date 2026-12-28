{
  description = "Tools for building the coffee app and its server: Java, Gradle, the Android SDK and Go";
  inputs.nixpkgs.url = "github:NixOS/nixpkgs/nixos-unstable";
  outputs = { nixpkgs, ... }:
    let
      pkgs = import nixpkgs {
        system = "x86_64-linux";
        # the user accepted Google's SDK licence on 26 Dec 2026
        config = { allowUnfree = true; android_sdk.accept_license = true; };
      };
      sdk = (pkgs.androidenv.composeAndroidPackages {
        platformVersions = [ "37.2" ];
        buildToolsVersions = [ "37.0.0" ];
        includeEmulator = false;
        includeNDK = false;
        includeSystemImages = false;
      }).androidsdk;
    in {
      devShells.x86_64-linux.default = pkgs.mkShellNoCC {
        packages = [ pkgs.jdk21 pkgs.gradle_9 pkgs.go sdk ];
        JAVA_HOME = pkgs.jdk21.home;
        ANDROID_HOME = "${sdk}/libexec/android-sdk";
        # GitHub's machines have an SDK of their own, and Gradle takes only one
        shellHook = "unset ANDROID_SDK_ROOT";
      };
    };
}
