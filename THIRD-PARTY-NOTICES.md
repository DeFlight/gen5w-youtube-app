# Third-party software

Gen5W YouTube App's own code is MIT licensed (see [LICENSE](LICENSE)). The app package also carries these
libraries, unchanged, under their own licenses:

| Library | Version | License | Source |
|---|---|---|---|
| Mozilla GeckoView (`org.mozilla.geckoview:geckoview-armeabi-v7a`), the web engine | 118.0.20231009140911 (Firefox 118.0.2) | [Mozilla Public License 2.0](https://www.mozilla.org/MPL/2.0/) | [firefox-118.0.2.source.tar.xz](https://archive.mozilla.org/pub/firefox/releases/118.0.2/source/) from Mozilla, revision `e26ce7fb8b2358ad45a84d34b1f5b6a1cc59d7fb` |
| GeckoView ExoPlayer (`org.mozilla.geckoview:geckoview-exoplayer2`) | 118.0.20231009140911 | Apache License 2.0 | same as GeckoView |
| AndroidX (legacy-support-v4, lifecycle 2.6.1, multidex 2.0.1, startup, profileinstaller and the other libraries they pull in) | as resolved by the build | Apache License 2.0 | [android.googlesource.com](https://android.googlesource.com/platform/frameworks/support/) |
| Kotlin standard library | 1.8.21 | Apache License 2.0 | [github.com/JetBrains/kotlin](https://github.com/JetBrains/kotlin) |
| kotlinx.coroutines | 1.6.4 | Apache License 2.0 | [github.com/Kotlin/kotlinx.coroutines](https://github.com/Kotlin/kotlinx.coroutines) |
| JetBrains annotations | 13.0 | Apache License 2.0 | [github.com/JetBrains/java-annotations](https://github.com/JetBrains/java-annotations) |
| Guava ListenableFuture | 1.0 | Apache License 2.0 | [github.com/google/guava](https://github.com/google/guava) |
| Google Play services FIDO, base, basement and tasks (`com.google.android.gms`), GeckoView dependencies | 20.0.1 / 18.0.1 / 18.0.0 / 18.0.1 | Android Software Development Kit License | Google's Maven repository |
| SnakeYAML | 2.0 | Apache License 2.0 | [bitbucket.org/snakeyaml/snakeyaml](https://bitbucket.org/snakeyaml/snakeyaml) |

GeckoView is used as Mozilla publishes it on [maven.mozilla.org](https://maven.mozilla.org/maven2/org/mozilla/geckoview/);
no Mozilla source file was changed. The exact list of libraries in a build is what Gradle resolves for
`gen5w-youtube-app/app/build.gradle`.

"Firefox" and "Mozilla" are trademarks of the Mozilla Foundation. Gen5W YouTube App is not made, endorsed or
supported by Mozilla.

"YouTube" is a trademark of Google LLC. Gen5W YouTube App is not made, endorsed or supported by Google or YouTube.
