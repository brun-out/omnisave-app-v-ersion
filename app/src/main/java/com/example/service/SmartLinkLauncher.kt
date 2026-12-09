package com.example.service

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build

sealed class SmartLaunchResult {
    data object OpenedNativeApp : SmartLaunchResult()
    data object OpenedBrowser : SmartLaunchResult()
    data class Failed(val reason: String) : SmartLaunchResult()
}

object SmartLinkLauncher {

    fun openLink(
        context: Context,
        rawUrl: String,
        preferNativeApps: Boolean
    ): SmartLaunchResult {
        val normalized = normalizeUrl(rawUrl)
        if (normalized.isBlank()) {
            return SmartLaunchResult.Failed("Empty link URL")
        }

        val webUri = Uri.parse(normalized)

        if (preferNativeApps) {
            // 1. Android 11+ non-browser native app launch (YouTube, Pinterest, Facebook, Wikipedia, etc.)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val nativeIntent = Intent(Intent.ACTION_VIEW, webUri).apply {
                    addCategory(Intent.CATEGORY_BROWSABLE)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REQUIRE_NON_BROWSER)
                }
                val launched = runCatching {
                    context.startActivity(nativeIntent)
                    true
                }.getOrDefault(false)
                if (launched) return SmartLaunchResult.OpenedNativeApp
            }

            // 2. Targeted native app packages (declared in AndroidManifest <queries>)
            resolveTargetPackages(normalized).forEach { pkg ->
                val targetedIntent = Intent(Intent.ACTION_VIEW, webUri).apply {
                    setPackage(pkg)
                    addCategory(Intent.CATEGORY_BROWSABLE)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                val launched = runCatching {
                    context.startActivity(targetedIntent)
                    true
                }.getOrDefault(false)
                if (launched) return SmartLaunchResult.OpenedNativeApp
            }

            // 3. Explicit custom scheme deep-link URI helpers (YouTube, Pinterest, Facebook, Wikipedia)
            resolveDeepLinkUri(normalized)?.let { deepUri ->
                val deepIntent = Intent(Intent.ACTION_VIEW, deepUri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                val launched = runCatching {
                    context.startActivity(deepIntent)
                    true
                }.getOrDefault(false)
                if (launched) return SmartLaunchResult.OpenedNativeApp
            }
        }

        // 4. Smooth fallback to default web browser
        return try {
            val browserIntent = Intent(Intent.ACTION_VIEW, webUri).apply {
                addCategory(Intent.CATEGORY_BROWSABLE)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(browserIntent)
            SmartLaunchResult.OpenedBrowser
        } catch (e: ActivityNotFoundException) {
            SmartLaunchResult.Failed("No app or browser available to open link")
        } catch (e: Exception) {
            SmartLaunchResult.Failed(e.message ?: "Unable to open link")
        }
    }

    internal fun normalizeUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return ""
        return if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            trimmed
        } else {
            "https://$trimmed"
        }
    }

    internal fun resolveTargetPackages(url: String): List<String> {
        val host = Uri.parse(url).host?.lowercase().orEmpty()
        return when {
            host.contains("youtube.com") || host.contains("youtu.be") ->
                listOf("com.google.android.youtube")
            host.contains("pinterest.") || host.contains("pin.it") ->
                listOf("com.pinterest")
            host.contains("facebook.com") || host.contains("fb.watch") || host.contains("fb.com") ->
                listOf("com.facebook.katana", "com.facebook.lite")
            host.contains("wikipedia.org") ->
                listOf("org.wikipedia")
            else -> emptyList()
        }
    }

    internal fun resolveDeepLinkUri(url: String): Uri? {
        val ytMatch = listOf(
            Regex("(?:youtube\\.com/watch\\?.*?v=)([A-Za-z0-9_-]{11})"),
            Regex("(?:youtu\\.be/)([A-Za-z0-9_-]{11})"),
            Regex("(?:youtube\\.com/shorts/)([A-Za-z0-9_-]{11})")
        ).firstNotNullOfOrNull { it.find(url)?.groupValues?.getOrNull(1) }
        if (ytMatch != null) {
            return Uri.parse("vnd.youtube:$ytMatch")
        }

        val pinMatch = Regex("pinterest\\.[^/]+/pin/([0-9]+)").find(url)?.groupValues?.getOrNull(1)
        if (pinMatch != null) {
            return Uri.parse("pinterest://pin/$pinMatch")
        }

        val host = Uri.parse(url).host?.lowercase().orEmpty()
        if (host.contains("facebook.com") || host.contains("fb.watch") || host.contains("fb.com")) {
            return Uri.parse("fb://facewebmodal/f?href=${Uri.encode(url)}")
        }

        if (host.contains("wikipedia.org")) {
            val wikiPath = Regex("wikipedia\\.org/wiki/([^?#]+)").find(url)?.groupValues?.getOrNull(1)
            return if (!wikiPath.isNullOrBlank()) {
                Uri.parse("wikipedia://en.wikipedia.org/wiki/$wikiPath")
            } else {
                Uri.parse("wikipedia://")
            }
        }

        return null
    }
}
