package freedomhub.core

import android.webkit.WebView
import androidx.webkit.Profile
import androidx.webkit.ProfileStore
import androidx.webkit.WebStorageCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature

/** One separate, permanent browser profile for each service. */
object Profiles {
    /** Old versions of the system browser cannot keep sign-ins apart. Then the app opens nothing. */
    val supported: Boolean by lazy {
        runCatching { WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE) }.getOrDefault(false)
    }

    /** Must be the first thing done with a new web view. */
    fun attach(view: WebView, service: Service) = WebViewCompat.setProfile(view, service.storeID)

    fun of(service: Service): Profile = ProfileStore.getInstance().getOrCreateProfile(service.storeID)

    /** Cookies are written to the disk with a delay; this does it now. */
    fun flush() {
        if (!supported) return
        ProfileStore.getInstance().run { allProfileNames.forEach { getProfile(it)?.cookieManager?.flush() } }
    }

    /** Signs out of one service and forgets everything its site saved. */
    fun clear(service: Service, done: () -> Unit) {
        val profile = (if (supported) ProfileStore.getInstance().getProfile(service.storeID) else null) ?: return done()
        profile.geolocationPermissions.clearAll()
        profile.cookieManager.removeAllCookies {
            profile.cookieManager.flush()
            if (WebViewFeature.isFeatureSupported(WebViewFeature.DELETE_BROWSING_DATA)) {
                WebStorageCompat.deleteBrowsingData(profile.webStorage) { done() }
            } else {
                profile.webStorage.deleteAllData()
                done()
            }
        }
    }

    /** Removes profiles of sites that are no longer in the app. Works only before they are used. */
    fun forgetAllExcept(services: List<Service>) {
        if (!supported) return
        val known = services.map { it.storeID } + Profile.DEFAULT_PROFILE_NAME
        ProfileStore.getInstance().run {
            (allProfileNames - known.toSet()).forEach { name -> runCatching { deleteProfile(name) } }
        }
    }
}
