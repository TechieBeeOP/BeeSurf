package com.example.engine

import android.net.Uri
import com.example.data.db.FilterRuleEntity
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicReference

data class FilterMatchResult(
    val blocked: Boolean,
    val matchedRuleId: Long? = null,
    val matchedPattern: String? = null
)

/**
 * 1DM+ grade multi-layer Ad, Tracker, Pop-Under, Notification and Overlay Filter Engine.
 * Now also counts how many requests each rule has blocked, so the UI can show live numbers.
 */
class AdFilterEngine {

    private data class RuleSnapshot(
        val blockRules: List<FilterRuleEntity> = emptyList(),
        val allowHosts: Set<String> = emptySet()
    )

    private val snapshot = AtomicReference(RuleSnapshot())
    private var localRules: List<FilterRuleEntity> = emptyList()
    private var downloadedRules: List<FilterRuleEntity> = emptyList()

    /** pattern (lowercase) -> number of requests blocked by that rule */
    private val hitCounts = ConcurrentHashMap<String, Int>()

    fun updateRules(rules: List<FilterRuleEntity>) {
        localRules = rules
        rebuildSnapshot()
    }

    fun updateDownloadedRules(rules: List<FilterRuleEntity>) {
        downloadedRules = rules
        rebuildSnapshot()
    }

    private fun rebuildSnapshot() {
        val merged = (localRules + downloadedRules).filter { it.isEnabled }
        val allow = merged
            .filter { it.category == "ALLOWLIST" }
            .map { it.pattern.lowercase().trim() }
            .toSet()
        val blocks = merged.filter { it.category != "ALLOWLIST" }
        snapshot.set(RuleSnapshot(blockRules = blocks, allowHosts = allow))
    }

    /** Returns how many requests were blocked by the rule with this pattern. */
    fun getHitCount(pattern: String): Int {
        return hitCounts[pattern.lowercase().trim()] ?: 0
    }

    /** Clears all per-rule counters (for example when the user taps Reset). */
    fun resetHitCounts() {
        hitCounts.clear()
    }

    private fun recordHit(pattern: String) {
        val key = pattern.lowercase().trim()
        hitCounts.merge(key, 1) { old, inc -> old + inc }
    }

    fun isHostAllowlisted(pageHost: String?): Boolean {
        val normalized = pageHost?.lowercase()?.removePrefix("www.") ?: return false
        if (normalized.isEmpty()) return false
        return snapshot.get().allowHosts.any {
            normalized == it || normalized.endsWith(".$it")
        }
    }

    fun evaluate(requestUrl: String, pageHost: String?): FilterMatchResult {
        if (isHostAllowlisted(pageHost)) return FilterMatchResult(blocked = false)

        val uri = try {
            Uri.parse(requestUrl)
        } catch (_: Exception) {
            return FilterMatchResult(blocked = false)
        }
        val reqHost = uri.host?.lowercase()?.removePrefix("www.") ?: return FilterMatchResult(blocked = false)
        val fullLower = requestUrl.lowercase()

        for (domain in BUILTIN_AD_AND_POPUP_DOMAINS) {
            if (reqHost == domain || reqHost.endsWith(".$domain")) {
                recordHit(domain)
                return FilterMatchResult(blocked = true, matchedRuleId = null, matchedPattern = domain)
            }
        }
        for (keyword in BUILTIN_GAMBLING_HOST_KEYWORDS) {
            if (reqHost.contains(keyword)) {
                recordHit(keyword)
                return FilterMatchResult(blocked = true, matchedRuleId = null, matchedPattern = keyword)
            }
        }

        val current = snapshot.get()
        for (rule in current.blockRules) {
            val pat = rule.pattern.lowercase()
            if (pat.isBlank()) continue
            val matchesHost = reqHost == pat || reqHost.endsWith(".$pat")
            val matchesPath = pat.contains("/") && fullLower.contains(pat)
            if (matchesHost || matchesPath) {
                recordHit(pat)
                return FilterMatchResult(blocked = true, matchedRuleId = rule.id, matchedPattern = rule.pattern)
            }
        }
        return FilterMatchResult(blocked = false)
    }

    fun isGamblingOrPopupRedirect(
        targetUrl: String,
        originHost: String?,
        hasUserGesture: Boolean
    ): Boolean {
        if (isHostAllowlisted(originHost)) return false
        val uri = runCatching { Uri.parse(targetUrl) }.getOrNull() ?: return false
        val targetHost = uri.host?.lowercase()?.removePrefix("www.") ?: return false
        val origin = originHost?.lowercase()?.removePrefix("www.").orEmpty()
        val lowerUrl = targetUrl.lowercase()

        if (AUTH_AND_CAPTCHA_SAFE_HOSTS.any { targetHost == it || targetHost.endsWith(".$it") }) {
            return false
        }

        val isCrossDomain = origin.isNotBlank() && targetHost != origin && !targetHost.endsWith(".$origin")

        if (POPUP_AND_GAMBLING_DOMAINS.any { targetHost == it || targetHost.endsWith(".$it") }) {
            recordHit(targetHost)
            return true
        }
        if (isCrossDomain && BUILTIN_GAMBLING_HOST_KEYWORDS.any { targetHost.contains(it) }) {
            recordHit(targetHost)
            return true
        }
        if (isCrossDomain && REDIRECT_TRAP_PATH_MARKERS.any { lowerUrl.contains(it) }) {
            recordHit(targetHost)
            return true
        }
        if (!hasUserGesture && isCrossDomain && evaluate(targetUrl, originHost).blocked) {
            return true
        }
        return false
    }

    companion object {
        private val AUTH_AND_CAPTCHA_SAFE_HOSTS = setOf(
            "accounts.google.com", "google.com", "gstatic.com", "recaptcha.net",
            "hcaptcha.com", "challenges.cloudflare.com", "cloudflare.com",
            "appleid.apple.com", "login.microsoftonline.com", "github.com", "oauth.telegram.org"
        )

        private val POPUP_AND_GAMBLING_DOMAINS = setOf(
            "1xbet.com", "1xbit.com", "melbet.com", "betwinner.com", "mostbet.com",
            "parimatch.com", "bet365.com", "1win.pro", "1win.xyz", "pin-up.bet",
            "stake.com", "bc.game", "linebet.com", "22bet.com", "megapari.com",
            "popads.net", "popcash.net", "propellerads.com", "propellerclick.com",
            "exoclick.com", "exosrv.com", "juicyads.com", "adsterra.com",
            "highperformanceformat.com", "profitablecpmrate.com", "hilltopads.net",
            "clickadu.com", "clickadilla.com", "admaven.com", "monetag.com",
            "onclkds.com", "oclasrv.com", "deloplen.com", "onclickalgo.com",
            "pproops.com", "tsyndicate.com", "trafficjunky.net", "trafficstars.com",
            "plugrush.com", "ero-advertising.com", "pushame.com", "notifpush.com",
            "propu.sh", "realsrv.com", "magsrv.com", "adskeeper.co.uk"
        )

        private val BUILTIN_GAMBLING_HOST_KEYWORDS = listOf(
            "1xbet", "melbet", "betwinner", "mostbet", "parimatch", "linebet",
            "22bet", "megapari", "1win", "popads", "popcash", "propellerads",
            "exoclick", "juicyads", "adsterra", "hilltopads", "clickadu", "monetag"
        )

        private val REDIRECT_TRAP_PATH_MARKERS = listOf(
            "/afu.php", "/popunder", "/pop.php", "/clickunder", "/redirect.php?",
            "ad_domain=", "zoneid=", "pop_id=", "bannerid="
        )

        private val BUILTIN_AD_AND_POPUP_DOMAINS = setOf(
            "doubleclick.net", "googlesyndication.com", "googleadservices.com",
            "adservice.google.com", "pagead2.googlesyndication.com", "tpc.googlesyndication.com",
            "amazon-adsystem.com", "adnxs.com", "adsrvr.org", "criteo.com", "criteo.net",
            "taboola.com", "outbrain.com", "mgid.com", "revcontent.com", "zergnet.com",
            "pubmatic.com", "rubiconproject.com", "openx.net", "casalemedia.com",
            "smartadserver.com", "yieldmo.com", "sharethrough.com", "media.net",
            "bidswitch.net", "lijit.com", "teads.tv", "adroll.com", "unityads.unity3d.com",
            "applovin.com", "vungle.com", "inmobi.com", "smaato.net", "flurry.com",
            "scorecardresearch.com", "quantserve.com", "hotjar.com", "fullstory.com",
            "moatads.com", "adsafeprotected.com", "doubleverify.com", "adform.net",
            "zedo.com", "undertone.com", "gumgum.com", "33across.com", "triplelift.com",
            "spotxchange.com", "adcolony.com", "chartboost.com", "ironsrc.com",
            "popads.net", "popcash.net", "propellerads.com", "propellerclick.com",
            "exoclick.com", "exosrv.com", "juicyads.com", "adsterra.com",
            "highperformanceformat.com", "profitablecpmrate.com", "hilltopads.net",
            "clickadu.com", "clickadilla.com", "admaven.com", "monetag.com",
            "onclkds.com", "oclasrv.com", "deloplen.com", "onclickalgo.com",
            "tsyndicate.com", "trafficjunky.net", "trafficstars.com", "realsrv.com",
            "magsrv.com", "adskeeper.co.uk", "propu.sh"
        )

        /**
         * Early shield injected at onPageStarted when Master AdBlocker is ON.
         * 1) Blocks unrequested window.open() popups and pop-unders
         * 2) Blocks website push-notification permission requests and fake notification popups
         * 3) Removes full-screen floating video/overlay ads (CLOSE-button style overlays)
         * 4) Defuses invisible full-screen click-hijack overlays
         * 5) Anti-adblock defuser stubs
         */
        val ANTI_POPUP_AND_HIJACK_JS = """
            (function() {
              try {
                if (window.__beesurfAdShieldActive) return;
                window.__beesurfAdShieldActive = true;

                try {
                  Object.defineProperty(window, 'canRunAds', { get: function() { return true; }, configurable: true });
                  Object.defineProperty(window, 'isAdBlockActive', { get: function() { return false; }, configurable: true });
                  Object.defineProperty(window, 'adblockDetected', { get: function() { return false; }, configurable: true });
                } catch (e) {}

                var badKeywords = [
                  '1xbet','melbet','betwinner','mostbet','parimatch','1win','linebet','22bet',
                  'popads','popcash','propeller','exoclick','juicyads','adsterra','hilltopads',
                  'clickadu','monetag','admaven','afu.php','popunder','clickunder'
                ];
                var safeAuthHosts = [
                  'accounts.google.com','recaptcha.net','hcaptcha.com','challenges.cloudflare.com',
                  'appleid.apple.com','login.microsoftonline.com','oauth.telegram.org'
                ];

                function isSuspiciousPopupUrl(url) {
                  if (!url) return true;
                  var u = String(url).toLowerCase();
                  for (var s = 0; s < safeAuthHosts.length; s++) {
                    if (u.indexOf(safeAuthHosts[s]) !== -1) return false;
                  }
                  for (var i = 0; i < badKeywords.length; i++) {
                    if (u.indexOf(badKeywords[i]) !== -1) return true;
                  }
                  return false;
                }

                var origOpen = window.open;
                window.open = function(url, name, specs) {
                  var u = url ? String(url) : '';
                  var hasActivation = (navigator.userActivation && navigator.userActivation.isActive);
                  if (!hasActivation || u === '' || u === 'about:blank' || isSuspiciousPopupUrl(u)) {
                    return { closed: true, focus: function(){}, blur: function(){}, close: function(){}, location: { href: '' } };
                  }
                  try {
                    var parsed = new URL(u, window.location.href);
                    var sameOrigin = parsed.hostname === window.location.hostname;
                    var isSafeAuth = false;
                    for (var s = 0; s < safeAuthHosts.length; s++) {
                      if (parsed.hostname.indexOf(safeAuthHosts[s]) !== -1) isSafeAuth = true;
                    }
                    if (!sameOrigin && !isSafeAuth) {
                      return { closed: true, focus: function(){}, blur: function(){}, close: function(){}, location: { href: '' } };
                    }
                  } catch (e) {}
                  return origOpen.apply(window, arguments);
                };

                try {
                  if ('Notification' in window) {
                    try {
                      Object.defineProperty(Notification, 'permission', { get: function() { return 'denied'; }, configurable: true });
                    } catch (e) {}
                    Notification.requestPermission = function(cb) {
                      if (typeof cb === 'function') { try { cb('denied'); } catch (e) {} }
                      return Promise.resolve('denied');
                    };
                  }
                  if (navigator.permissions && navigator.permissions.query) {
                    var origQuery = navigator.permissions.query.bind(navigator.permissions);
                    navigator.permissions.query = function(desc) {
                      if (desc && desc.name === 'notifications') {
                        return Promise.resolve({ state: 'denied', onchange: null });
                      }
                      return origQuery(desc);
                    };
                  }
                  if (window.PushManager) {
                    try { window.PushManager.prototype.subscribe = function() { return Promise.reject(new Error('blocked')); }; } catch (e) {}
                  }
                } catch (e) {}

                function removeFloatingAdOverlays() {
                  try {
                    var nodes = document.querySelectorAll('div, section, aside, iframe, video');
                    for (var i = 0; i < nodes.length && i < 400; i++) {
                      var el = nodes[i];
                      
                      var cs = window.getComputedStyle(el);
                      if (!cs) continue;
                      var isFixedOrAbs = cs.position === 'fixed' || cs.position === 'absolute' || cs.position === 'sticky';
                      if (!isFixedOrAbs) continue;
                      var z = parseInt(cs.zIndex, 10) || 0;
                      var rect = el.getBoundingClientRect();
                      var bigOverlay = rect.width >= window.innerWidth * 0.5 && rect.height >= window.innerHeight * 0.25;
                      var isVideoAd = el.tagName === 'VIDEO' || el.tagName === 'IFRAME' || el.querySelector('video, iframe');
                      var hasCloseText = /close|skip|×|✕|x\s*$/i.test((el.innerText || '').trim());
                      var narrowVideoAd = isVideoAd && z >= 500 && rect.width >= window.innerWidth * 0.3 && rect.height >= window.innerHeight * 0.2;
                      if ((z >= 500 && bigOverlay && isVideoAd) || narrowVideoAd || (hasCloseText && z >= 500 && bigOverlay)) {
                        el.style.setProperty('display', 'none', 'important');
                        el.style.setProperty('pointer-events', 'none', 'important');
                      }
                      
                    }
                  } catch (e) {}
                }
                removeFloatingAdOverlays();
                if (!window.__beesurfOverlayObserver && typeof MutationObserver !== 'undefined') {
                  window.__beesurfOverlayObserver = new MutationObserver(function() {
                    removeFloatingAdOverlays();
                  });
                  window.__beesurfOverlayObserver.observe(document.documentElement, {
                    childList: true,
                    subtree: true
                  });
                }

                document.addEventListener('click', function(ev) {
                  try {
                    var el = ev.target;
                    if (!el || el.tagName === 'VIDEO' || el.tagName === 'AUDIO' || el.tagName === 'INPUT' || el.tagName === 'BUTTON') return;
                    var cs = window.getComputedStyle(el);
                    var rect = el.getBoundingClientRect();
                    var coversScreen = rect.width >= window.innerWidth * 0.72 && rect.height >= window.innerHeight * 0.55;
                    var z = parseInt(cs.zIndex, 10) || 0;
                    var isInvisibleOverlay = (cs.position === 'fixed' || cs.position === 'absolute') &&
                      coversScreen && z >= 999 &&
                      (parseFloat(cs.opacity) < 0.08 || cs.backgroundColor === 'rgba(0, 0, 0, 0)' || cs.backgroundColor === 'transparent') &&
                      ((el.innerText || '').trim().length === 0);
                    if (isInvisibleOverlay) {
                      ev.preventDefault();
                      ev.stopPropagation();
                      ev.stopImmediatePropagation();
                      el.style.setProperty('display', 'none', 'important');
                      el.style.setProperty('pointer-events', 'none', 'important');
                      return;
                    }
                    var anchor = el.closest ? el.closest('a[href]') : null;
                    if (anchor && anchor.href && isSuspiciousPopupUrl(anchor.href)) {
                      ev.preventDefault();
                      ev.stopPropagation();
                    }
                  } catch (e) {}
                }, true);
              } catch (e) {}
            })();
        """.trimIndent()

        val COSMETIC_AD_HIDE_CSS_JS = """
            (function() {
              try {
                var styleId = 'beesurf-cosmetic-adblock';
                var el = document.getElementById(styleId);
                if (!el) {
                  el = document.createElement('style');
                  el.id = styleId;
                  (document.head || document.documentElement).appendChild(el);
                }
                el.textContent = [
                  'ins.adsbygoogle',
                  'iframe[src*="doubleclick.net"]',
                  'iframe[src*="googlesyndication.com"]',
                  'iframe[src*="exoclick"]',
                  'iframe[src*="adsterra"]',
                  'iframe[src*="propeller"]',
                  'iframe[src*="popads"]',
                  'iframe[id^="google_ads_iframe"]',
                  'div[id^="div-gpt-ad"]',
                  'div[id^="google_ads_"]',
                  'div[class*="adsbygoogle"]',
                  'div[class*="ad-banner"]',
                  'div[class*="sticky-ad"]',
                  'div[class*="ad-sticky"]',
                  'div[class*="floating-ad"]',
                  'div[class*="bottom-ad"]',
                  'div[class*="sponsored-ad"]',
                  'div[data-ad-slot]',
                  'aside[class*="ad-"]',
                  '.taboola-widget, #taboola-below-article-thumbnails, .trc_rbox_container',
                  '.OUTBRAIN, .ob-widget, [data-widget-id*="outbrain"]',
                  '[id*="MarketGid"], [class*="mgbox"]',
                  'a[href*="1xbet"], a[href*="melbet"], a[href*="betwinner"], a[href*="mostbet"], a[href*="1win"]'
                ].join(', ') + ' { display: none !important; visibility: hidden !important; height: 0 !important; min-height: 0 !important; pointer-events: none !important; }';
              } catch (e) {}
            })();
        """.trimIndent()
    }
}
