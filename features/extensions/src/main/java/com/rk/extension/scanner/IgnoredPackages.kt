package com.rk.extension.scanner

/**
 * Binary-name prefixes of the platform and common bundled libraries.
 *
 * Extension APKs usually bundle these libraries (for example the Kotlin standard library), and their internals are not
 * part of the extension's own code. Skipping them avoids false positives from suspicious-API rules and expensive
 * restricted-member verification inside library classes.
 */
internal val IGNORED_PACKAGE_PREFIXES: Set<String> =
    setOf(
        "java.",
        "javax.",
        "sun.",
        "com.sun.",
        "dalvik.",
        "libcore.",
        "android.",
        "androidx.",
        "kotlin.",
        "kotlinx.",
        "org.jetbrains.",
        "org.intellij.",
        "org.w3c.",
        "org.xml.",
        "org.json.",
        "org.apache.",
        "com.google.",
        "com.android.",
    )

internal fun String.isInIgnoredPackage(): Boolean = IGNORED_PACKAGE_PREFIXES.any { startsWith(it) }

/** Converts a dex class descriptor (`Lkotlin/io/Foo;`) to its binary name (`kotlin.io.Foo`). */
internal fun dexDescriptorToBinaryName(descriptor: String): String =
    descriptor.removePrefix("L").removeSuffix(";").replace('/', '.')

internal fun dexDescriptorIsIgnoredLibraryClass(descriptor: String): Boolean =
    dexDescriptorToBinaryName(descriptor).isInIgnoredPackage()
