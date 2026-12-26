package com.rk.extension

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class TestExtensionClassLoader(
    override val extensionCrashInfo: ExtensionCrashInfo,
    private val loadedClasses: Set<String>,
) : ClassLoader(null), ExtensionClassLoaderMarker {
    override fun hasLoadedClass(name: String): Boolean = name in loadedClasses
}

class ExtensionCrashHandlerTest {

    @Before
    fun setUp() {
        ExtensionCrashHandler.unregisterExtension("extA")
        ExtensionCrashHandler.unregisterExtension("extB")
    }

    @Test
    fun testSameClassNameDifferentExtensionsDoesNotDisableWrongExtension() {
        val infoA = ExtensionCrashInfo("extA", "Extension A", "1.0.0", "Unknown", "")
        val infoB = ExtensionCrashInfo("extB", "Extension B", "1.0.0", "Unknown", "")

        // Both extensions bundle the same library (e.g. Gson), but each has its own extension class
        val loaderA = TestExtensionClassLoader(infoA, setOf("com.google.gson.Gson", "com.extA.MyPlugin"))
        val loaderB = TestExtensionClassLoader(infoB, setOf("com.google.gson.Gson", "com.extB.MyPlugin"))

        ExtensionCrashHandler.registerClassLoader(loaderA, infoA)
        ExtensionCrashHandler.registerClassLoader(loaderB, infoB)

        // Stack trace from Ext A's crash inside Gson:
        // Frame 0 is shared (Gson), Frame 1 is Ext A specific (MyPlugin)
        val stackTrace =
            arrayOf(
                StackTraceElement("com.google.gson.Gson", "fromJson", "Gson.java", 100),
                StackTraceElement("com.extA.MyPlugin", "doStuff", "MyPlugin.kt", 42),
            )

        val exception = RuntimeException("Crash inside Gson")
        exception.stackTrace = stackTrace

        val owner = ExtensionCrashHandler.findOwner(exception)

        assertEquals("Should attribute crash to Extension A, not Extension B", infoA, owner)
    }

    @Test
    fun testUnregisterExtensionRemovesLoaderEntries() {
        val infoA = ExtensionCrashInfo("extA", "Extension A", "1.0.0", "Unknown", "")
        val loaderA = TestExtensionClassLoader(infoA, setOf("com.extA.MyPlugin"))

        ExtensionCrashHandler.registerClassLoader(loaderA, infoA)

        val exception = RuntimeException("Crash")
        exception.stackTrace = arrayOf(StackTraceElement("com.extA.MyPlugin", "doStuff", "MyPlugin.kt", 42))

        assertEquals(infoA, ExtensionCrashHandler.findOwner(exception))

        // Restarting/Unloading/Uninstalling unregisters the extension
        ExtensionCrashHandler.unregisterExtension("extA")

        assertNull(
            "After unregistering, stack frames from old loader should no longer match",
            ExtensionCrashHandler.findOwner(exception),
        )
    }
}
