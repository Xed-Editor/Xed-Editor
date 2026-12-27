package com.rk.account

import androidx.compose.runtime.mutableStateListOf
import com.rk.common.PackageType
import com.rk.extension.api.RestrictedAPI

data class AccountPackage(
    val id: String,
    val type: PackageType,
    val name: String,
    val description: String? = null,
    val version: String? = null,
    val iconUrl: String? = null,
    val updatedAt: Long? = null,
    val detailUrl: String,
)

interface AccountPackageProvider {
    val type: PackageType

    suspend fun fetchPublished(): List<AccountPackage>
}

@RestrictedAPI
object AccountPackageRegistry {
    val providers: List<AccountPackageProvider>
        field = mutableStateListOf<AccountPackageProvider>()

    fun register(provider: AccountPackageProvider) {
        if (providers.none { it.type == provider.type }) {
            providers.add(provider)
        }
    }

    fun unregister(provider: AccountPackageProvider) {
        providers.remove(provider)
    }

    suspend fun fetchPublished(type: PackageType): List<AccountPackage> =
        providers.firstOrNull { it.type == type }?.fetchPublished().orEmpty()
}
