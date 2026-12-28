package com.daylight.app.system.usage

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.Build
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

data class AppMetadata(
    val packageName: String,
    val displayName: String,
    val icon: Drawable? = null,
    val isMetadataResolved: Boolean = false,
)

interface PackageMetadataResolver {
    fun resolve(packageName: String): AppMetadata
    fun listVisibleLauncherPackages(): Set<String>
}

/**
 * Resolves user-facing application labels and icons strictly via Android's
 * launcher-scoped <queries> declaration (without QUERY_ALL_PACKAGES).
 * Any unresolvable or system package falls back gracefully.
 */
@Singleton
class AndroidPackageMetadataResolver @Inject constructor(
    @ApplicationContext private val context: Context,
) : PackageMetadataResolver {

    private val packageManager: PackageManager = context.packageManager
    private val cacheLock = Any()
    private val metadataCache = object : LinkedHashMap<String, AppMetadata>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, AppMetadata>?): Boolean =
            size > MAX_CACHE_ENTRIES
    }

    override fun resolve(packageName: String): AppMetadata {
        synchronized(cacheLock) {
            metadataCache[packageName]?.let { return it }
        }
        val resolved = try {
            val appInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.getApplicationInfo(
                    packageName,
                    PackageManager.ApplicationInfoFlags.of(0L),
                )
            } else {
                @Suppress("DEPRECATION")
                packageManager.getApplicationInfo(packageName, 0)
            }
            val label = packageManager.getApplicationLabel(appInfo).toString()
                .ifBlank { formatFallbackName(packageName) }
            val icon = runCatching { packageManager.getApplicationIcon(appInfo) }.getOrNull()
            AppMetadata(
                packageName = packageName,
                displayName = label,
                icon = icon,
                isMetadataResolved = true,
            )
        } catch (_: PackageManager.NameNotFoundException) {
            fallbackMetadata(packageName)
        } catch (_: SecurityException) {
            fallbackMetadata(packageName)
        }
        synchronized(cacheLock) {
            metadataCache[packageName] = resolved
        }
        return resolved
    }

    fun clearCache() {
        synchronized(cacheLock) {
            metadataCache.clear()
        }
    }

    override fun listVisibleLauncherPackages(): Set<String> {
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.queryIntentActivities(
                launcherIntent,
                PackageManager.ResolveInfoFlags.of(0L),
            )
        } else {
            @Suppress("DEPRECATION")
            packageManager.queryIntentActivities(launcherIntent, 0)
        }
        return resolved.mapNotNull { it.activityInfo?.packageName }.toSet()
    }

    private fun fallbackMetadata(packageName: String): AppMetadata =
        AppMetadata(
            packageName = packageName,
            displayName = formatFallbackName(packageName),
            icon = null,
            isMetadataResolved = false,
        )

    companion object {
        private const val MAX_CACHE_ENTRIES = 128

        fun formatFallbackName(packageName: String): String {
            val candidate = packageName.substringAfterLast('.').ifBlank { packageName }
            return candidate.replace('_', ' ').replaceFirstChar { ch ->
                if (ch.isLowerCase()) ch.titlecase(Locale.getDefault()) else ch.toString()
            }
        }
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class SystemUsageModule {
    @Binds
    @Singleton
    abstract fun bindPackageMetadataResolver(
        impl: AndroidPackageMetadataResolver,
    ): PackageMetadataResolver
}
