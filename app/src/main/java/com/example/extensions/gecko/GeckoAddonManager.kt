```kotlin
package com.example.extensions.gecko

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.WebExtension
import org.mozilla.geckoview.WebExtensionController
import java.io.File
import java.util.UUID

/**
 * Manages the full lifecycle of official Mozilla Firefox WebExtensions on top of GeckoView:
 * - Attaches [WebExtensionController.PromptDelegate] & [WebExtensionController.AddonManagerDelegate]
 * - Supports installing signed `.xpi` extensions from AMO (addons.mozilla.org), remote URLs, or local files
 * - Auto-installs uBlock Origin once on first Gecko startup (if not already present)
 * - Supports listing, enabling/disabling, private browsing toggle, updating, and uninstalling
 */
object GeckoAddonManager {

    private const val TAG = "GeckoAddonManager"
    private const val UBO_ID = "uBlock0@raymondhill.net"
    private const val UBO_XPI_URL = "https://addons.mozilla.org/firefox/downloads/latest/ublock-origin/latest.xpi"

    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var attachedRuntime: GeckoRuntime? = null

    @Volatile
    private var noticeListener: ((String) -> Unit)? = null

    @Volatile
    private var silentBootstrapIds: MutableSet<String> = mutableSetOf()

    @Volatile
    private var pendingPromptResult: GeckoResult<WebExtension.PermissionPromptResponse>? = null

    private val _installedAddons = MutableStateFlow<List<GeckoAddonItem>>(emptyList())
    val installedAddons: StateFlow<List<GeckoAddonItem>> = _installedAddons.asStateFlow()

    private val _pendingInstallPrompt = MutableStateFlow<PendingAddonInstallPrompt?>(null)
    val pendingInstallPrompt: StateFlow<PendingAddonInstallPrompt?> = _pendingInstallPrompt.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    fun setNoticeListener(listener: ((String) -> Unit)?) {
        noticeListener = listener
    }

    private fun emitNotice(message: String) {
        noticeListener?.invoke(message)
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    /**
     * Connects this manager to the singleton [GeckoRuntime]. Safe to call multiple times.
     */
    fun attachRuntime(runtime: GeckoRuntime, ensureDefaultUblock: Boolean = true) {
        if (attachedRuntime === runtime) {
            refreshInstalledAddons()
            return
        }
        attachedRuntime = runtime
        val controller = runtime.webExtensionController

        runOnMain {
            controller.setPromptDelegate(object : WebExtensionController.PromptDelegate {
                override fun onInstallPromptRequest(
                    extension: WebExtension,
                    permissions: Array<out String>,
                    origins: Array<out String>,
                    dataCollectionPermissions: Array<out String>
                ): GeckoResult<WebExtension.PermissionPromptResponse> {
                    val meta = extension.metaData
                    // Allow silent first-run bootstrap for uBlock Origin only
                    if (silentBootstrapIds.remove(extension.id) || silentBootstrapIds.remove(UBO_ID) && extension.id == UBO_ID) {
                        return GeckoResult.fromValue(
                            WebExtension.PermissionPromptResponse(
                                /* isPermissionsGranted = */ true,
                                /* isPrivateModeGranted = */ true,
                                /* isTechnicalAndInteractionDataGranted = */ false
                            )
                        )
                    }

                    // Reject any stale pending prompt before presenting the new one
                    pendingPromptResult?.complete(
                        WebExtension.PermissionPromptResponse(false, false, false)
                    )

                    val result = GeckoResult<WebExtension.PermissionPromptResponse>()
                    pendingPromptResult = result
                    _pendingInstallPrompt.value = PendingAddonInstallPrompt(
                        addonId = extension.id,
                        name = meta.name?.takeIf { it.isNotBlank() } ?: extension.id,
                        version = meta.version?.takeIf { it.isNotBlank() } ?: "1.0",
                        creatorName = meta.creatorName.orEmpty(),
                        permissions = permissions.toList(),
                        origins = origins.toList(),
                        dataCollectionPermissions = dataCollectionPermissions.toList(),
                        defaultAllowPrivateBrowsing = false
                    )
                    return result
                }

                override fun onUpdatePrompt(
                    extension: WebExtension,
                    newPermissions: Array<out String>,
                    newOrigins: Array<out String>,
                    newDataCollectionPermissions: Array<out String>
                ): GeckoResult<AllowOrDeny> {
                    return GeckoResult.fromValue(AllowOrDeny.ALLOW)
                }

                override fun onOptionalPrompt(
                    extension: WebExtension,
                    permissions: Array<out String>,
                    origins: Array<out String>,
                    dataCollectionPermissions: Array<out String>
                ): GeckoResult<AllowOrDeny> {
                    return GeckoResult.fromValue(AllowOrDeny.ALLOW)
                }
            })

            controller.setAddonManagerDelegate(object : WebExtensionController.AddonManagerDelegate {
                override fun onInstalled(extension: WebExtension) {
                    Log.i(TAG, "Add-on installed: ${extension.id}")
                    refreshInstalledAddons()
                }

                override fun onUninstalled(extension: WebExtension) {
                    Log.i(TAG, "Add-on uninstalled: ${extension.id}")
                    refreshInstalledAddons()
                }

                override fun onEnabled(extension: WebExtension) {
                    refreshInstalledAddons()
                }

                override fun onDisabled(extension: WebExtension) {
                    refreshInstalledAddons()
                }

                override fun onReady(extension: WebExtension) {
                    refreshInstalledAddons()
                }
            })

            refreshInstalledAddons { current ->
                if (ensureDefaultUblock && current.none { it.id == UBO_ID }) {
                    installDefaultUblockOrigin()
                }
            }
        }
    }

    private fun installDefaultUblockOrigin() {
        val controller = attachedRuntime?.webExtensionController ?: return
        silentBootstrapIds.add(UBO_ID)
        controller.install(UBO_XPI_URL, WebExtensionController.INSTALLATION_METHOD_ONBOARDING).accept(
            { extension ->
                silentBootstrapIds.remove(UBO_ID)
                if (extension != null) {
                    controller.setAllowedInPrivateBrowsing(extension, true).accept(
                        {
                            emitNotice("uBlock Origin is active")
                            refreshInstalledAddons()
                        },
                        {
                            emitNotice("uBlock Origin is active (normal mode)")
                            refreshInstalledAddons()
                        }
                    )
                } else {
                    refreshInstalledAddons()
                }
            },
            { error ->
                silentBootstrapIds.remove(UBO_ID)
                Log.w(TAG, "Default uBlock Origin install skipped/failed", error)
                emitNotice("uBlock Origin not loaded: ${error?.message ?: "network error"}")
            }
        )
    }

    fun refreshInstalledAddons(onLoaded: ((List<GeckoAddonItem>) -> Unit)? = null) {
        val controller = attachedRuntime?.webExtensionController ?: return
        runOnMain {
            controller.list().accept(
                { extensions ->
                    val mapped = extensions.orEmpty()
                        .filter { !it.isBuiltIn }
                        .map { ext -> ext.toModel() }
                        .sortedBy { it.name.lowercase() }
                    _installedAddons.value = mapped
                    onLoaded?.invoke(mapped)
                },
                { error ->
                    Log.w(TAG, "Failed to list installed Gecko add-ons", error)
                    onLoaded?.invoke(_installedAddons.value)
                }
            )
        }
    }

    fun installFromXpiUrl(
        xpiUrl: String,
        installationMethod: String = WebExtensionController.INSTALLATION_METHOD_MANAGER,
        onComplete: ((Result<String>) -> Unit)? = null
    ) {
        val controller = attachedRuntime?.webExtensionController
        if (controller == null) {
            val msg = "Switch engine to GeckoView (Firefox) to install Firefox add-ons."
            emitNotice(msg)
            onComplete?.invoke(Result.failure(IllegalStateException(msg)))
            return
        }
        val cleanUrl = xpiUrl.trim()
        if (!cleanUrl.startsWith("https://") && !cleanUrl.startsWith("http://") && !cleanUrl.startsWith("file://")) {
            val msg = "Invalid add-on URL"
            emitNotice(msg)
            onComplete?.invoke(Result.failure(IllegalArgumentException(msg)))
            return
        }

        _isBusy.value = true
        runOnMain {
            controller.install(cleanUrl, installationMethod).accept(
                { extension ->
                    _isBusy.value = false
                    val name = extension?.metaData?.name?.takeIf { it.isNotBlank() } ?: extension?.id ?: "Add-on"
                    emitNotice("Installed $name")
                    refreshInstalledAddons()
                    onComplete?.invoke(Result.success(name))
                },
                { error ->
                    _isBusy.value = false
                    val msg = error?.message ?: "Installation cancelled or failed"
                    Log.w(TAG, "Add-on install failed for $cleanUrl", error)
                    emitNotice("Add-on install failed: $msg")
                    onComplete?.invoke(Result.failure(error ?: RuntimeException(msg)))
                }
            )
        }
    }

    fun installFromFileUri(
        context: Context,
        uri: Uri,
        onComplete: ((Result<String>) -> Unit)? = null
    ) {
        if (attachedRuntime == null) {
            val msg = "Switch engine to GeckoView (Firefox) to install .xpi add-ons."
            emitNotice(msg)
            onComplete?.invoke(Result.failure(IllegalStateException(msg)))
            return
        }

        try {
            val dir = File(context.cacheDir, "gecko_xpi").apply { mkdirs() }
            val tempFile = File(dir, "addon_${UUID.randomUUID().toString().take(8)}.xpi")
            context.contentResolver.openInputStream(uri)?.use { input ->
                tempFile.outputStream().use { output -> input.copyTo(output) }
            } ?: throw IllegalArgumentException("Could not open selected .xpi file")

            val fileUri = Uri.fromFile(tempFile).toString()
            installFromXpiUrl(fileUri, WebExtensionController.INSTALLATION_METHOD_FROM_FILE) { result ->
                runCatching { tempFile.delete() }
                onComplete?.invoke(result)
            }
        } catch (e: Exception) {
            emitNotice("Could not read .xpi package: ${e.message}")
            onComplete?.invoke(Result.failure(e))
        }
    }

    fun respondToInstallPrompt(grantPermissions: Boolean, allowPrivateBrowsing: Boolean) {
        val pending = pendingPromptResult
        pendingPromptResult = null
        _pendingInstallPrompt.value = null
        pending?.complete(
            WebExtension.PermissionPromptResponse(
                /* isPermissionsGranted = */ grantPermissions,
                /* isPrivateModeGranted = */ grantPermissions && allowPrivateBrowsing,
                /* isTechnicalAndInteractionDataGranted = */ false
            )
        )
    }

    fun dismissInstallPrompt() {
        respondToInstallPrompt(grantPermissions = false, allowPrivateBrowsing = false)
    }

    fun setEnabled(addonId: String, enabled: Boolean) {
        val controller = attachedRuntime?.webExtensionController ?: return
        val ext = _installedAddons.value.firstOrNull { it.id == addonId }?.extensionRef ?: return
        runOnMain {
            val call = if (enabled) {
                controller.enable(ext, WebExtensionController.EnableSource.USER)
            } else {
                controller.disable(ext, WebExtensionController.EnableSource.USER)
            }
            call.accept(
                { updated ->
                    val name = updated?.metaData?.name ?: addonId
                    emitNotice(if (enabled) "Enabled $name" else "Disabled $name")
                    refreshInstalledAddons()
                },
                { error ->
                    emitNotice("Could not update add-on state: ${error?.message ?: "unknown error"}")
                    refreshInstalledAddons()
                }
            )
        }
    }

    fun setAllowedInPrivateBrowsing(addonId: String, allowed: Boolean) {
        val controller = attachedRuntime?.webExtensionController ?: return
        val ext = _installedAddons.value.firstOrNull { it.id == addonId }?.extensionRef ?: return
        runOnMain {
            controller.setAllowedInPrivateBrowsing(ext, allowed).accept(
                { updated ->
                    val name = updated?.metaData?.name ?: addonId
                    emitNotice(
                        if (allowed) "$name allowed in Private tabs" else "$name restricted from Private tabs"
                    )
                    refreshInstalledAddons()
                },
                { error ->
                    emitNotice("Private browsing setting failed: ${error?.message ?: "unknown error"}")
                    refreshInstalledAddons()
                }
            )
        }
    }

    fun uninstall(addonId: String) {
        val controller = attachedRuntime?.webExtensionController ?: return
        val target = _installedAddons.value.firstOrNull { it.id == addonId } ?: return
        val ext = target.extensionRef ?: return
        _isBusy.value = true
        runOnMain {
            controller.uninstall(ext).accept(
                {
                    _isBusy.value = false
                    emitNotice("Removed ${target.name}")
                    refreshInstalledAddons()
                },
                { error ->
                    _isBusy.value = false
                    emitNotice("Remove failed: ${error?.message ?: "unknown error"}")
                    refreshInstalledAddons()
                }
            )
        }
    }

    fun updateAllAddons() {
        val controller = attachedRuntime?.webExtensionController ?: return
        val current = _installedAddons.value.mapNotNull { it.extensionRef }
        if (current.isEmpty()) {
            emitNotice("No Firefox add-ons installed to update")
            return
        }
        _isBusy.value = true
        var remaining = current.size
        var updatedCount = 0
        runOnMain {
            current.forEach { ext ->
                controller.update(ext).accept(
                    { updated ->
                        if (updated != null) updatedCount++
                        remaining--
                        if (remaining == 0) {
                            _isBusy.value = false
                            emitNotice(
                                if (updatedCount > 0) "Updated $updatedCount add-on(s)" else "All Firefox add-ons are up to date"
                            )
                            refreshInstalledAddons()
                        }
                    },
                    {
                        remaining--
                        if (remaining == 0) {
                            _isBusy.value = false
                            emitNotice("Update check complete ($updatedCount updated)")
                            refreshInstalledAddons()
                        }
                    }
                )
            }
        }
    }

    private fun WebExtension.toModel(): GeckoAddonItem {
        val meta = this.metaData
        return GeckoAddonItem(
            id = this.id,
            name = meta.name?.takeIf { it.isNotBlank() } ?: this.id,
            version = meta.version?.takeIf { it.isNotBlank() } ?: "1.0",
            description = meta.description?.takeIf { it.isNotBlank() } ?: "Mozilla Firefox WebExtension",
            creatorName = meta.creatorName.orEmpty(),
            homepageUrl = meta.homepageUrl?.takeIf { it.isNotBlank() },
            amoListingUrl = meta.amoListingUrl?.takeIf { it.isNotBlank() },
            optionsPageUrl = meta.optionsPageUrl?.takeIf { it.isNotBlank() },
            isEnabled = meta.enabled,
            allowedInPrivateBrowsing = meta.allowedInPrivateBrowsing,
            requiredPermissions = meta.requiredPermissions?.toList().orEmpty(),
            requiredOrigins = meta.requiredOrigins?.toList().orEmpty(),
            isRecommended = meta.isRecommended,
            averageRating = meta.averageRating,
            reviewCount = meta.reviewCount,
            isBuiltIn = this.isBuiltIn,
            updateDate = meta.updateDate?.take(10),
            extensionRef = this
        )
    }
}
```
