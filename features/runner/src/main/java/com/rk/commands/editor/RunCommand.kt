package com.rk.commands.editor

import android.view.KeyEvent
import com.rk.commands.ActionContext
import com.rk.commands.Command
import com.rk.commands.CommandProvider
import com.rk.commands.KeyCombination
import com.rk.commands.SuspendSupportCommand
import com.rk.file.FileObject
import com.rk.filetree.FileTreeTab
import com.rk.icons.Icon
import com.rk.resources.drawables
import com.rk.resources.getString
import com.rk.resources.strings
import com.rk.runner.RunnerManager
import com.rk.runner.RunnerUI
import com.rk.tabs.editor.EditorTab

object RunCommand : Command(), SuspendSupportCommand {
    override val id: String = "editor.run"

    override fun getLabel(): String = strings.run.getString()

    override fun execute(context: ActionContext) {
        launchRunner(context, forceSelection = false)
    }

    override fun onLongClick(context: ActionContext): Boolean {
        launchRunner(context, forceSelection = true)
        return true
    }

    private fun launchRunner(context: ActionContext, forceSelection: Boolean) {
        val mainViewModel = commandContext.mainViewModel
        val drawerViewModel = commandContext.drawerViewModel

        val currentTab = mainViewModel.currentVisibleTab as? EditorTab
        val currentDrawerTab = drawerViewModel.currentDrawerTab as? FileTreeTab
        val projectRoot = currentTab?.projectRoot ?: currentDrawerTab?.root
        val fileObject = currentTab?.file

        RunnerManager.run(
            activity = context.currentActivity,
            fileObject = fileObject,
            projectRoot = projectRoot,
            forceSelection = forceSelection,
            beforeRun = {
                if (currentTab != null) {
                    CommandProvider.SaveCommand.execute(context)
                }
            },
            onMultipleRunners = {
                RunnerUI.runnersToShow.value = it
                RunnerUI.showRunnerDialog.value = true
            },
        )
    }

    private fun currentRunTarget(): Triple<EditorTab?, FileObject?, FileObject?> {
        val mainViewModel = commandContext.mainViewModel
        val drawerViewModel = commandContext.drawerViewModel

        val currentTab = mainViewModel.currentVisibleTab as? EditorTab
        val currentDrawerTab = drawerViewModel.currentDrawerTab as? FileTreeTab
        val projectRoot = currentTab?.projectRoot ?: currentDrawerTab?.root
        val fileObject = currentTab?.file
        return Triple(currentTab, fileObject, projectRoot)
    }

    /** Fast synchronous check for non-composable callers; the UI uses the off-main [checkSupported]. */
    override fun isSupported(): Boolean {
        val (_, fileObject, projectRoot) = currentRunTarget()
        return RunnerManager.isRunnable(fileObject, projectRoot)
    }

    override suspend fun checkSupported(): Boolean {
        val (_, fileObject, projectRoot) = currentRunTarget()
        return RunnerManager.isRunnable(fileObject, projectRoot)
    }

    override fun getIcon(): Icon = Icon.ResourceIcon(drawables.run)

    override val defaultKeybinds: KeyCombination = KeyCombination(keyCode = KeyEvent.KEYCODE_F5)
}
