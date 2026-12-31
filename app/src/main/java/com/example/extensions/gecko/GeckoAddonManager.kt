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
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.WebExtension
import org.mozilla.geckoview.WebExtensionController
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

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
    private var openTabListener: ((String) -> Unit)? = null

    @Volatile
    private var silentBootstrapIds: MutableSet<String> = mutableSetOf()

    /** Set when a duplicate install was declined, so no "install failed" message is shown. */
    @Volatile
    private var suppressNextInstallError = false

    @Volatile
    private var pendingPromptResult: GeckoResult<WebExtension.PermissionPromptResponse>? = null

    private val defaultActions = ConcurrentHashMap<String, WebExtension.Action>()
    private val delegatesAttachedIds = ConcurrentHashMap.newKeySet<String>()
    private var extensionProcessRestartCount = 0

    private val _installedAddons = MutableStateFlow<List<GeckoAddonItem>>(emptyList())
    val installedAddons: StateFlow<List<GeckoAddonItem>> = _installedAddons.asStateFlow()

    private val _pendingInstallPrompt = MutableStateFlow<PendingAddonInstallPrompt?>(null)
    val pendingInstallPrompt: StateFlow<PendingAddonInstallPrompt?> = _pendingInstallPrompt.asStateFlow()

    private val _activePopup = MutableStateFlow<GeckoAddonPopupState?>(null)
    val activePopup: StateFlow<GeckoAddonPopupState?> = _activePopup.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    fun setNoticeListener(listener: ((String) -> Unit)?) {
        noticeListener = listener
    }

    fun setOpenTabListener(listener: ((String) -> Unit)?) {
        openTabListener = listener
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

    fun attachRuntime(runtime: GeckoRuntime, ensureDefaultUblock: Boolean = true) {
        if (attachedRuntime === runtime) {
            refreshInstalledAddons()
            return
        }
        attachedRuntime = runtime
        val controller = runtime.webExtensionController
        runCatching { controller.enableExtensionProcessSpawning() }

        runOnMain {
            controller.setExtensionProcessDelegate(object : WebExtensionController.ExtensionProcessDelegate {
                override fun onDisabledProcessSpawning() {
                    Log.w(TAG, "Extension process spawning disabled by Gecko (restarts=$extensionProcessRestartCount)")
                    if (extensionProcessRestartCount < 3) {
                        extensionProcessRestartCount += 1
                        mainHandler.postDelayed({
                            runCatching { controller.enableExtensionProcessSpawning() }
                        }, 1500L)
                    } else {
                        emitNotice("Wallet extension background process crashed repeatedly. Tap Reload or restart BeeSurf.")
                    }
                }
            })
            controller.setPromptDelegate(object : WebExtensionController.PromptDelegate {
                override fun onInstallPromptRequest(
                    extension: WebExtension,
                    permissions: Array<out String>,
                    origins: Array<out String>,
                    dataCollectionPermissions: Array<out String>
                ): GeckoResult<WebExtension.PermissionPromptResponse> {
                    val meta = extension.metaData
                    if (silentBootstrapIds.remove(extension.id) || (silentBootstrapIds.remove(UBO_ID) && extension.id == UBO_ID)) {
                        return GeckoResult.fromValue(
                            WebExtension.PermissionPromptResponse(true, true, false)
                        )
                    }

                    pendingPromptResult?.complete(
                        WebExtension.PermissionPromptResponse(false, false, false)
                    )

                    val result = GeckoResult<WebExtension.PermissionPromptResponse>()
                    pendingPromptResult = result
                    val prompt = PendingAddonInstallPrompt(
                        addonId = extension.id,
                        name = meta.name?.takeIf { it.isNotBlank() } ?: extension.id,
                        version = meta.version?.takeIf { it.isNotBlank() } ?: "1.0",
                        creatorName = meta.creatorName.orEmpty(),
                        permissions = permissions.toList(),
                        origins = origins.toList(),
                        dataCollectionPermissions = dataCollectionPermissions.toList(),
                        defaultAllowPrivateBrowsing = false
                    )
                    // Ask only if this exact version is not installed already
                    controller.list().accept(
                        { installed ->
                            val duplicate = installed.orEmpty().any {
                                it.id == extension.id && it.metaData.version == meta.version
                            }
                            if (duplicate) {
                                suppressNextInstallError = true
                                pendingPromptResult = null
                                result.complete(WebExtension.PermissionPromptResponse(false, false, false))
                            } else {
                                _pendingInstallPrompt.value = prompt
                            }
                        },
                        { _pendingInstallPrompt.value = prompt }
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
                    attachExtensionDelegates(extension)
                    refreshInstalledAddons()
                }

                override fun onUninstalled(extension: WebExtension) {
                    Log.i(TAG, "Add-on uninstalled: ${extension.id}")
                    defaultActions.remove(extension.id)
                    delegatesAttachedIds.remove(extension.id)
                    if (_activePopup.value?.addonId == extension.id) {
                        closeActivePopup()
                    }
                    refreshInstalledAddons()
                }

                override fun onEnabled(extension: WebExtension) {
                    attachExtensionDelegates(extension)
                    refreshInstalledAddons()
                }

                override fun onDisabled(extension: WebExtension) {
                    refreshInstalledAddons()
                }

                override fun onReady(extension: WebExtension) {
                    attachExtensionDelegates(extension)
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

    /**
     * Registers [WebExtension.ActionDelegate] and [WebExtension.TabDelegate] on an extension so
     * tapping it opens its real popup window (e.g. MetaMask wallet popup, uBlock Origin dashboard)
     * and `tabs.create(...)` calls open cleanly inside BeeSurf.
     */
    private fun attachExtensionDelegates(extension: WebExtension) {
        if (extension.isBuiltIn) return
        if (!delegatesAttachedIds.add(extension.id)) return

        runOnMain {
            extension.setActionDelegate(object : WebExtension.ActionDelegate {
                override fun onBrowserAction(
                    ext: WebExtension,
                    session: GeckoSession?,
                    action: WebExtension.Action
                ) {
                    if (session == null) {
                        defaultActions[ext.id] = action
                        updateHasActionFlag(ext.id, true)
                    } else {
                        val merged = defaultActions[ext.id]?.let { action.withDefault(it) } ?: action
                        defaultActions[ext.id] = merged
                        updateHasActionFlag(ext.id, true)
                    }
                }

                override fun onPageAction(
                    ext: WebExtension,
                    session: GeckoSession?,
                    action: WebExtension.Action
                ) {
                    if (!defaultActions.containsKey(ext.id)) {
                        defaultActions[ext.id] = action
                        updateHasActionFlag(ext.id, true)
                    }
                }

                override fun onOpenPopup(
                    ext: WebExtension,
                    action: WebExtension.Action
                ): GeckoResult<GeckoSession> {
                    return openPopupSession(ext)
                }

                override fun onTogglePopup(
                    ext: WebExtension,
                    action: WebExtension.Action
                ): GeckoResult<GeckoSession> {
                    val current = _activePopup.value
                    if (current != null && current.addonId == ext.id) {
                        closeActivePopup()
                        return GeckoResult.fromValue(null)
                    }
                    return openPopupSession(ext)
                }
            })

            extension.setTabDelegate(object : WebExtension.TabDelegate {
                override fun onNewTab(
                    source: WebExtension,
                    createDetails: WebExtension.CreateTabDetails
                ): GeckoResult<GeckoSession>? {
                    val uri = createDetails.url
                    if (!uri.isNullOrBlank()) {
                        closeActivePopup()
                        openTabListener?.invoke(uri)
                    }
                    return null
                }

                override fun onOpenOptionsPage(source: WebExtension) {
                    val optionsUrl = source.metaData.optionsPageUrl
                    if (!optionsUrl.isNullOrBlank()) {
                        closeActivePopup()
                        openTabListener?.invoke(optionsUrl)
                    }
                }
            })
        }
    }

    private fun openPopupSession(extension: WebExtension, initialUrl: String? = null): GeckoResult<GeckoSession> {
        val runtime = attachedRuntime ?: return GeckoResult.fromValue(null)
        closeActivePopup()

        val name = extension.metaData.name?.takeIf { it.isNotBlank() } ?: extension.id
        val session = GeckoSession(
            GeckoSessionSettings.Builder()
                .usePrivateMode(false)
                .build()
        )
        session.setContentDelegate(object : GeckoSession.ContentDelegate {
            override fun onCloseRequest(s: GeckoSession) {
                if (_activePopup.value?.session === s) {
                    closeActivePopup()
                }
            }
        })
        session.setNavigationDelegate(object : GeckoSession.NavigationDelegate {
            override fun onLocationChange(
                s: GeckoSession,
                url: String?,
                perms: MutableList<GeckoSession.PermissionDelegate.ContentPermission>,
                hasUserGesture: Boolean
            ) {
                val cur = _activePopup.value
                if (cur != null && cur.session === s && !url.isNullOrBlank()) {
                    _activePopup.value = cur.copy(popupUrl = url)
                }
            }

            override fun onNewSession(s: GeckoSession, uri: String): GeckoResult<GeckoSession>? {
                if (uri.isNotBlank() && !uri.startsWith("javascript:", ignoreCase = true)) {
                    closeActivePopup()
                    openTabListener?.invoke(uri)
                }
                return null
            }
        })
        session.open(runtime)
        runCatching { runtime.webExtensionController.setTabActive(session, true) }
        if (!initialUrl.isNullOrBlank()) {
            session.loadUri(initialUrl)
        }
        _activePopup.value = GeckoAddonPopupState(
            addonId = extension.id,
            name = name,
            session = session,
            popupUrl = initialUrl
        )
        return GeckoResult.fromValue(session)
    }

    /**
     * Triggers an installed Firefox extension's popup window (e.g. MetaMask, uBlock Origin).
     * Falls back to opening its options page or notifying if the extension has no popup UI.
     */
    /**
     * Attaches session-level ActionDelegates for all installed extensions so popup requests
     * fired against the active tab session (like MetaMask & uBlock Origin) are always captured.
     */
    fun attachSession(session: GeckoSession) {
        val current = _installedAddons.value
        if (current.isEmpty()) return
        runOnMain {
            current.forEach { item ->
                val ext = item.extensionRef ?: return@forEach
                attachSessionDelegate(session, ext)
            }
        }
    }

    private fun attachSessionDelegate(session: GeckoSession, extension: WebExtension) {
        if (extension.isBuiltIn) return
        runCatching {
            session.webExtensionController.setActionDelegate(
                extension,
                object : WebExtension.ActionDelegate {
                    override fun onBrowserAction(
                        ext: WebExtension,
                        s: GeckoSession?,
                        action: WebExtension.Action
                    ) {
                        val merged = defaultActions[ext.id]?.let { action.withDefault(it) } ?: action
                        defaultActions[ext.id] = merged
                        updateHasActionFlag(ext.id, true)
                    }

                    override fun onPageAction(
                        ext: WebExtension,
                        s: GeckoSession?,
                        action: WebExtension.Action
                    ) {
                        if (!defaultActions.containsKey(ext.id)) {
                            defaultActions[ext.id] = action
                            updateHasActionFlag(ext.id, true)
                        }
                    }

                    override fun onOpenPopup(
                        ext: WebExtension,
                        action: WebExtension.Action
                    ): GeckoResult<GeckoSession> {
                        return openPopupSession(ext)
                    }

                    override fun onTogglePopup(
                        ext: WebExtension,
                        action: WebExtension.Action
                    ): GeckoResult<GeckoSession> {
                        val cur = _activePopup.value
                        if (cur != null && cur.addonId == ext.id) {
                            closeActivePopup()
                            return GeckoResult.fromValue(null)
                        }
                        return openPopupSession(ext)
                    }
                }
            )
        }
    }

    private fun resolveFallbackPopupUrl(item: GeckoAddonItem): String? {
        val base = item.baseUrl?.takeIf { it.isNotBlank() }?.let {
            if (it.endsWith("/")) it else "$it/"
        }
        val idLower = item.id.lowercase()
        val nameLower = item.name.lowercase()
        if (base != null) {
            return when {
                idLower.contains("metamask") || nameLower.contains("metamask") -> "${base}home.html"
                idLower.contains("ublock") || nameLower.contains("ublock") -> "${base}popup-fenix.html"
                else -> item.optionsPageUrl ?: "${base}popup.html"
            }
        }
        return item.optionsPageUrl ?: item.amoListingUrl
    }

    fun openExtensionPopup(addonId: String) {
        val item = _installedAddons.value.firstOrNull { it.id == addonId }
        if (item == null) {
            emitNotice("Extension not found")
            return
        }
        if (!item.isEnabled) {
            emitNotice("Enable ${item.name} first to open its popup")
            return
        }
        val runtime = attachedRuntime
        if (runtime == null) {
            emitNotice("Switch engine to GeckoView (Firefox) first")
            return
        }

        item.extensionRef?.let { attachExtensionDelegates(it) }

        val ext = item.extensionRef
        val action = defaultActions[addonId]
        val popupBefore = _activePopup.value
        runOnMain {
            if (action != null) {
                runCatching { action.click() }
                // Safety fallback: if GeckoView did not invoke onOpenPopup within 350ms,
                // directly load the extension's real moz-extension:// popup page in the dialog.
                mainHandler.postDelayed({
                    val stillSame = _activePopup.value === popupBefore || _activePopup.value?.addonId != addonId
                    if (stillSame && ext != null) {
                        val fallbackUrl = resolveFallbackPopupUrl(item)
                        if (!fallbackUrl.isNullOrBlank()) {
                            openPopupSession(ext, initialUrl = fallbackUrl)
                        }
                    }
                }, 3500L)
            } else if (ext != null) {
                val fallbackUrl = resolveFallbackPopupUrl(item)
                if (!fallbackUrl.isNullOrBlank()) {
                    openPopupSession(ext, initialUrl = fallbackUrl)
                } else {
                    emitNotice("${item.name} has no popup window available")
                }
            }
        }
    }

    fun closeActivePopup() {
        val current = _activePopup.value ?: return
        _activePopup.value = null
        runOnMain {
            runCatching { current.session.close() }
        }
    }

    private fun updateHasActionFlag(addonId: String, hasAction: Boolean) {
        _installedAddons.value = _installedAddons.value.map { item ->
            if (item.id == addonId && item.hasAction != hasAction) item.copy(hasAction = hasAction) else item
        }
    }

    private fun installDefaultUblockOrigin() {
        val controller = attachedRuntime?.webExtensionController ?: return
        silentBootstrapIds.add(UBO_ID)
        controller.install(UBO_XPI_URL, WebExtensionController.INSTALLATION_METHOD_ONBOARDING).accept(
            { extension ->
                silentBootstrapIds.remove(UBO_ID)
                if (extension != null) {
                    attachExtensionDelegates(extension)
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
                    val list = extensions.orEmpty().filter { !it.isBuiltIn }
                    list.forEach { attachExtensionDelegates(it) }
                    val mapped = list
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
                    extension?.let { attachExtensionDelegates(it) }
                    val name = extension?.metaData?.name?.takeIf { it.isNotBlank() } ?: extension?.id ?: "Add-on"
                    emitNotice("Installed $name")
                    refreshInstalledAddons()
                    onComplete?.invoke(Result.success(name))
                },
                { error ->
                    _isBusy.value = false
                    val msg = error?.message ?: "Installation cancelled or failed"
                    Log.w(TAG, "Add-on install failed for $cleanUrl", error)
                    if (suppressNextInstallError) {
                        suppressNextInstallError = false
                    } else {
                        emitNotice("Add-on install failed: $msg")
                    }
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
                grantPermissions,
                grantPermissions && allowPrivateBrowsing,
                false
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
                    defaultActions.remove(addonId)
                    delegatesAttachedIds.remove(addonId)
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
            baseUrl = meta.baseUrl?.takeIf { it.isNotBlank() },
            isEnabled = meta.enabled,
            allowedInPrivateBrowsing = meta.allowedInPrivateBrowsing,
            requiredPermissions = meta.requiredPermissions?.toList().orEmpty(),
            requiredOrigins = meta.requiredOrigins?.toList().orEmpty(),
            isRecommended = meta.isRecommended,
            averageRating = meta.averageRating,
            reviewCount = meta.reviewCount,
            isBuiltIn = this.isBuiltIn,
            hasAction = defaultActions.containsKey(this.id),
            updateDate = meta.updateDate?.take(10),
            extensionRef = this
        )
    }
}
