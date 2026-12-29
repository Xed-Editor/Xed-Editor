package com.rk.runner

import android.app.Activity
import android.content.Context
import androidx.compose.runtime.mutableStateListOf
import com.rk.DefaultScope
import com.rk.events.Events
import com.rk.extension.ExtensionCrashHandler
import com.rk.extension.api.DisposableManager
import com.rk.extension.api.Disposer
import com.rk.extension.api.XedExtensionPoint
import com.rk.file.FileEntry
import com.rk.icons.Icon
import com.rk.runner.runners.XedProjectRunner
import com.rk.runner.runners.web.html.HtmlRunner
import com.rk.runner.runners.web.markdown.MarkdownRunner
import com.rk.settings.Settings
import com.rk.utils.errorDialog
import kotlinx.coroutines.launch
import org.jetbrains.annotations.ApiStatus

object RunnerManager {

    private val _extensionRunners = mutableStateListOf<Runner>()

    val extensionRunners: List<Runner>
        get() = _extensionRunners.toList()

    private val _builtinRunners = mutableStateListOf(HtmlRunner, MarkdownRunner, XedProjectRunner)
    val builtinRunners: List<Runner>
        get() = _builtinRunners.toList()

    @XedExtensionPoint
    fun registerRunner(runner: Runner) {
        ExtensionCrashHandler.associate(runner)
        if (!_extensionRunners.contains(runner)) {
            _extensionRunners.add(runner)
        }
    }

    @ApiStatus.Internal
    // TODO: Temp
    fun addBuiltInRunner(vararg servers: Runner) {
        _builtinRunners.addAll(servers)
    }

    @ApiStatus.Internal
    // TODO: Temp
    fun removeBuiltInRunner(vararg servers: Runner) {
        _builtinRunners.removeAll(servers.toSet())
    }

    @XedExtensionPoint
    fun unregisterRunner(runner: Runner) {
        _extensionRunners.remove(runner)
        ExtensionCrashHandler.disassociate(runner)
    }

    private val runnerDisposer = Disposer<Runner> { unregisterRunner(it) }

    @XedExtensionPoint
    fun registerRunner(runner: Runner, dm: DisposableManager) {
        registerRunner(runner)
        dm.register(runner, runnerDisposer)
    }

    @XedExtensionPoint
    fun unregisterRunner(runner: Runner, dm: DisposableManager) {
        unregisterRunner(runner)
        dm.unregister(runner, runnerDisposer)
    }

    fun isRunnable(fileEntry: FileEntry?, projectEntry: FileEntry?): Boolean {
        return getAvailableRunners(fileEntry, projectEntry).isNotEmpty()
    }

    fun getAvailableRunners(fileEntry: FileEntry?, projectEntry: FileEntry?): List<Runner> {
        val result = mutableListOf<Runner>()

        val runners = builtinRunners + extensionRunners + ShellBasedRunners.runners
        runners.forEach { runner ->
            if (runner.safeIsEnabled()) {
                when (runner) {
                    is FileRunner if fileEntry != null && runner.safeMatcher(fileEntry) -> {
                        result.add(runner)
                    }

                    is ProjectRunner if projectEntry != null && runner.safeMatcher(projectEntry) -> {
                        result.add(runner)
                    }
                }
            }
        }

        return result
    }

    fun run(
        activity: Activity,
        fileEntry: FileEntry?,
        projectEntry: FileEntry?,
        forceSelection: Boolean = false,
        beforeRun: () -> Unit = {},
        onMultipleRunners: (List<RunnableOption>) -> Unit,
    ) {
        val availableRunners = getAvailableRunners(fileEntry, projectEntry)

        if (availableRunners.isEmpty()) {
            errorDialog(activity, msg = "No runners available")
            return
        }

        if (availableRunners.size == 1 && !forceSelection) {
            DefaultScope.launch {
                beforeRun()
                val runner = availableRunners.first()
                runRunner(activity, runner, fileEntry, projectEntry)
            }
        } else {
            val options = availableRunners.map { runner ->
                object : RunnableOption {
                    override val label: String
                        get() = runner.safeLabel()

                    override fun getIcon(context: Context): Icon? = runner.safeGetIcon(context)

                    override fun run(activity: Activity) {
                        DefaultScope.launch {
                            beforeRun()
                            runRunner(activity, runner, fileEntry, projectEntry)
                        }
                    }
                }
            }
            onMultipleRunners.invoke(options)
        }
    }

    private suspend fun runRunner(
        activity: Activity,
        runner: Runner,
        fileEntry: FileEntry?,
        projectEntry: FileEntry?,
    ) {
        val ran =
            when (runner) {
                is FileRunner if fileEntry != null -> runner.safeRun(activity, fileEntry.file)
                is ProjectRunner if projectEntry != null -> {
                    runner.safeRun(activity, projectEntry.file)
                }
                else -> false
            }
        if (ran) {
            Settings.runs += 1
            Events.publish(RunnerEvent.RunnerRun(runner))
        }
    }
}
