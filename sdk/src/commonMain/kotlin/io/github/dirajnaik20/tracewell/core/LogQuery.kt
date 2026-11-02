package io.github.dirajnaik20.tracewell.core

/**
 * Log tags that come from Android itself rather than from the app or its libraries. They make up most of what
 * logcat shows for a process, and bury the lines a developer is looking for.
 *
 * This is a list of what Android is known to write, not a guess about everything else: a tag that is not
 * recognised is treated as the app's own, so an unfamiliar line is shown rather than hidden.
 */
object SystemTags {
    private val exact = setOf(
        "ActivityThread", "ApplicationLoaders", "AssetManager", "AssetManager2", "BLASTBufferQueue", "BufferQueueConsumer",
        "BufferQueueProducer", "CameraManagerGlobal", "Choreographer", "CompatChangeReporter", "DecorView", "DisplayManager",
        "EGL_emulation", "GraphicsEnvironment", "HWUI", "ImeTracker", "InputMethodManager", "InputTransport",
        "InsetsController", "libc", "nativeloader", "OpenGLRenderer", "ProfileInstaller", "ResourcesManager",
        "SurfaceControl", "SurfaceView", "VibratorInfo", "View", "ViewRootImpl", "WindowManager", "ashmem", "art",
        "dalvikvm", "Zygote", "zygote", "zygote64", "Looper", "StrictMode", "Gralloc4", "Gralloc3", "MirrorManager",
        "ContentCatcher", "AdrenoGLES", "libEGL", "Surface", "ViewConfiguration", "WindowOnBackDispatcher",
        "SemFloatingFeature", "SecGraphics", "HostConnection", "RenderThread", "ScrollView", "ForceDarkHelper",
        "HardwareRenderer",
    )

    private val prefixes = listOf(
        "VRI[", "ViewRootImpl", "InsetsSource", "InputMethod", "ImeInsets", "ImeFocus", "ImeTracker", "Gralloc",
        "BLASTBufferQueue", "NativeCustom",
    )

    fun isSystem(tag: String): Boolean =
        tag in exact || prefixes.any { tag.startsWith(it) } || looksLikeProcessName(tag)

    /**
     * The runtime logs its own messages (JIT compiler, GC) under the process name, cut to 15 characters, for example
     * `inatorapp.debug`. That is always lowercase and dotted.
     */
    private fun looksLikeProcessName(tag: String): Boolean =
        tag.length == 15 && '.' in tag && tag.all { it in 'a'..'z' || it in '0'..'9' || it == '.' || it == '_' }
}

/** How many lines a tag has under the current level and text filters, and how many of them are errors or warnings. */
data class TagStat(val tag: String, val count: Int, val problems: Int, val isSystem: Boolean)

/**
 * Everything the Logs screen filters by. [tags], when not empty, is an explicit choice and wins over the switch;
 * otherwise system tags are hidden while [hideSystem] is on.
 */
data class LogQuery(
    val level: LogFilter = LogFilter.Info,
    val text: String = "",
    val tags: Set<String> = emptySet(),
    val hideSystem: Boolean = true,
) {
    fun acceptsTag(tag: String): Boolean = when {
        tags.isNotEmpty() -> tag in tags
        hideSystem && SystemTags.isSystem(tag) -> false
        else -> true
    }

    fun acceptsText(event: LogEvent): Boolean =
        text.isBlank() || event.tag.contains(text, ignoreCase = true) || event.message.contains(text, ignoreCase = true)

    fun accepts(event: LogEvent): Boolean =
        level.accepts(event.level) && acceptsTag(event.tag) && acceptsText(event)

    /** Lines that would show but for the level filter, so the screen can say "N lines hidden by the filter". */
    fun hiddenByLevel(lines: List<LogEvent>): Int =
        lines.count { !level.accepts(it.level) && acceptsTag(it.tag) && acceptsText(it) }

    /** System lines the switch is hiding right now. Zero when the switch is off or a tag is chosen explicitly. */
    fun hiddenAsSystem(lines: List<LogEvent>): Int =
        if (!hideSystem || tags.isNotEmpty()) 0
        else lines.count { level.accepts(it.level) && acceptsText(it) && SystemTags.isSystem(it.tag) }

    /**
     * Tags to offer as chips: the busiest [limit], without system tags while the switch is on. A chosen tag always
     * keeps its chip so it can be switched off again.
     */
    fun chipTags(lines: List<LogEvent>, limit: Int = 12): List<TagStat> {
        val offered = tagStats(lines.filter { level.accepts(it.level) && acceptsText(it) })
            .filter { !hideSystem || !it.isSystem || it.tag in tags }
        val top = offered.take(limit)
        return top + offered.drop(limit).filter { it.tag in tags }
    }
}

/** Busiest first, then by name. */
fun tagStats(lines: List<LogEvent>): List<TagStat> =
    lines.groupBy { it.tag }
        .map { (tag, group) ->
            TagStat(tag, group.size, group.count { it.level >= LogLevel.Warning }, SystemTags.isSystem(tag))
        }
        .sortedWith(compareByDescending<TagStat> { it.count }.thenBy { it.tag })
