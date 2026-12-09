plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.compose.compiler) apply false
    alias(libs.plugins.play.publisher) apply false
}

// ── Releasing to Google Play ────────────────────────────────────────────────────────────────
// The phone app and the watch app are one Play listing (one applicationId), so a release is
// the pair. Each module's `play { }` block says which of Play's tracks is its own — the watch
// has Wear OS tracks of its own — and these two tasks drive both. See ANDROID.md "Releasing".
//
//   ./gradlew publishInternal      build both release bundles, upload them to internal testing
//   ./gradlew publishProduction    promote what is on internal testing to production, no rebuild
//
// Bump versionCode first. Play refuses one it has already seen, and the phone's must stay
// clear of the watch's 10001+ range.
tasks.register("publishInternal") {
    group = "publishing"
    description = "Builds the phone and watch release bundles and uploads both to internal testing."
    dependsOn(":app:publishReleaseBundle", ":wear:publishReleaseBundle")
}

tasks.register("publishProduction") {
    group = "publishing"
    description = "Promotes the phone and watch releases on internal testing to production."
    dependsOn(":app:promoteReleaseArtifact", ":wear:promoteReleaseArtifact")
}
