# Housekeeper Mini

Android and Meta Quest companion to Housekeeper.

## License and third-party notices

Morad Moazami’s original source code and documentation are available under the [MIT License](LICENSE). That grant covers his work only.

- **Gradle wrapper:** `gradlew`, `gradlew.bat`, and `gradle/wrapper/gradle-wrapper.jar` are upstream Gradle components under Apache License 2.0. Keep the notices in the scripts and the license inside the JAR. The project MIT license does not replace them.
- **Other dependencies:** AndroidX (including Jetpack Compose), Gson, JUnit, the Android SDK, Kotlin, and the Gradle toolchain are resolved separately and retain their own licenses. This source release is not an APK or a bundle of those dependencies.
- **Route catalog:** `app/src/main/assets/surfshark_clusters.json` is the compact list derived from [RouteSweep](https://github.com/aghamorad/RouteSweep) and the [Surfshark server catalog](https://api.surfshark.com/v4/server/clusters/all). Provider-supplied hostnames and catalog records are not relicensed here. Surfshark’s name belongs to its owner.
- **Project identity and artwork:** The Housekeeper and Benign Monster names, mascots, launcher artwork (including icon resources), and images in `docs/release-assets/` are separate from the MIT grant. No trademark rights or endorsement are granted.
