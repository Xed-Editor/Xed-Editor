package com.rk.packages

/** Progress of a package install/update/uninstall triggered from the store. */
enum class InstallState {
    Idle,
    Installing,
    Installed,
    Updatable,
    Updating,
    Uninstalling,
}
