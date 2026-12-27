package com.rk.extension.scanner

/**
 * Exact known false-positive call sites that should not be shown in the install findings dialog.
 *
 * Extension APKs typically bundle the Kotlin standard library, whose internal platform/reflection helpers use
 * reflection, dynamic class loading and URL streams for their own implementation. Only the listed category + caller
 * location pairs are hidden from the dialog; they are still scanned and logged, and all other findings (including other
 * findings inside the same classes or packages) are shown normally.
 */
internal object IgnoredFindingLocations {

    private val IGNORED_LOCATIONS: Map<FindingCategory, Set<String>> =
        mapOf(
            FindingCategory.REFLECTION to
                setOf(
                    "Lkotlin/coroutines/jvm/internal/DebugMetadataKt;#getLabel",
                    "Lkotlin/coroutines/jvm/internal/ModuleNameRetriever;#buildCache",
                    "Lkotlin/coroutines/jvm/internal/ModuleNameRetriever;#getModuleName",
                    "Lkotlin/internal/PlatformImplementations;#addSuppressed",
                    "Lkotlin/internal/PlatformImplementations;#getSuppressed",
                    "Lkotlin/internal/jdk7/JDK7PlatformImplementations\$ReflectSdkVersion;#<clinit>",
                    "Lkotlin/internal/jdk8/JDK8PlatformImplementations\$ReflectSdkVersion;#<clinit>",
                    "Lkotlin/jvm/internal/Intrinsics;#checkHasClass",
                    "Lkotlin/jvm/internal/Reflection;#<clinit>",
                ),
            FindingCategory.DYNAMIC_CODE_LOADING to
                setOf("Lkotlin/coroutines/jvm/internal/ModuleNameRetriever;#buildCache"),
            FindingCategory.PROCESS_EXECUTION to setOf("Lkotlin/system/ProcessKt;#exitProcess"),
            FindingCategory.NETWORK to setOf("Lkotlin/io/TextStreamsKt;#readBytes"),
        )

    fun isIgnored(finding: Finding): Boolean = isIgnored(finding.category, finding.className, finding.methodName)

    fun isIgnored(category: FindingCategory, className: String, methodName: String?): Boolean {
        return methodName != null && "$className#$methodName" in IGNORED_LOCATIONS[category].orEmpty()
    }
}
