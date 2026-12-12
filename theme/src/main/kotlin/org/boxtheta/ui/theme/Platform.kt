package org.boxtheta.ui.theme

import java.util.concurrent.TimeUnit

/** Operating-system preferences Compose Desktop does not expose. */
public object BtPlatform {
    /** True on macOS. */
    public val isMac: Boolean = System.getProperty("os.name").lowercase().contains("mac")

    /**
     * The macOS "Reduce motion" accessibility setting (`defaults read com.apple.universalaccess reduceMotion`);
     * false elsewhere or when it cannot be read. Read once at start-up; there is no change notification.
     */
    public fun reducedMotion(): Boolean = isMac && readDefaults("com.apple.universalaccess", "reduceMotion") == "1"

    /**
     * The macOS appearance (`defaults read -g AppleInterfaceStyle` is "Dark" in dark mode, absent in light mode);
     * null on other systems, where `isSystemInDarkTheme()` is the source.
     */
    public fun systemDarkMode(): Boolean? = if (!isMac) null else readDefaults("-g", "AppleInterfaceStyle") == "Dark"

    private fun readDefaults(domain: String, key: String): String? = runCatching {
        val p = ProcessBuilder("defaults", "read", domain, key).redirectErrorStream(true).start()
        if (!p.waitFor(2, TimeUnit.SECONDS)) {
            p.destroy()
            return null
        }
        if (p.exitValue() != 0) return null
        p.inputStream.bufferedReader().readText().trim()
    }.getOrNull()
}
