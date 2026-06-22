plugins {
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.binary.compatibility.validator)
}

// Binary Compatibility Validator: tracks the public ABI of the published modules.
// Run `./gradlew apiDump` after intentional public-API changes; CI runs `apiCheck`.
apiValidation {
    ignoredProjects.add("demo")   // the demo app has no published API
}
