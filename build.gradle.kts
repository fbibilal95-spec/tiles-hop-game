// Top-level build file where you can add configuration options common to all sub-projects/modules.
plugins {
  alias(libs.plugins.android.application) apply false
  alias(libs.plugins.kotlin.compose) apply false
  alias(libs.plugins.google.devtools.ksp) apply false
  alias(libs.plugins.secrets) apply false
  alias(libs.plugins.google.services) apply false
}

tasks.register("buildDebugApk") {
  group = "packaging"
  description = "Assembles and exports the NeonPulse Debug APK."
  dependsOn(":app:exportDebugApk")
}

tasks.register("buildReleaseApk") {
  group = "packaging"
  description = "Assembles and exports the signed NeonPulse Release APK."
  dependsOn(":app:exportReleaseApk")
}

tasks.register("buildReleaseBundle") {
  group = "packaging"
  description = "Assembles and exports the signed NeonPulse Release AAB bundle."
  dependsOn(":app:exportReleaseBundle")
}

