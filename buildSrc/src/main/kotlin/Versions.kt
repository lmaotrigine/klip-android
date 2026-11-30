import org.gradle.jvm.toolchain.JavaLanguageVersion

object Versions {
    const val APP_CODE = 1
    const val APP_NAME = "0.1.0"
    // keep in sync with flake.nix
    const val COMPILE_SDK = 37
    const val COMPILE_SDK_MINOR = 2
    const val TARGET_SDK = 37
    const val MIN_SDK = 28
    const val NDK = "30.0.16248370"
    const val BUILD_TOOLS = "37.0.0"
    val JAVA = JavaLanguageVersion.of(17)
}
