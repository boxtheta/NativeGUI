// Root project: no code. `./gradlew run` opens the gallery; `./gradlew test` runs every module's tests.
tasks.register("run") {
    group = "application"
    description = "Opens the component gallery (alias of :gallery:run)."
    dependsOn(":gallery:run")
}

tasks.register("splitScreenshots") {
    group = "verification"
    description = "Writes the light-and-dark split screenshots to screenshots/split/ (alias of :gallery:splitScreenshots)."
    dependsOn(":gallery:splitScreenshots")
}
