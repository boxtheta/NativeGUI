import java.time.Duration

plugins {
    id("boxtheta.texts")
    id("boxtheta.publish")
}

// LineChart, ChartStack, Histogram and HeatMap: charts of data. A module of their own (artifact ui-charts), because
// most applications need none. Compose runtime, foundation and ui come from the convention plugin; nothing else
// besides the theme and the components.
dependencies {
    api(project(":theme"))
    api(project(":components"))

    testImplementation(project(":testkit"))
}

// The render and performance tests save what they rendered here.
tasks.test {
    systemProperty("boxtheta.scratch", layout.buildDirectory.dir("test-renders").get().asFile.also { it.mkdirs() }.absolutePath)
    // A focus loop in a UI test spins instead of failing: stop the run rather than hang the build.
    timeout.set(Duration.ofMinutes(10))
}
