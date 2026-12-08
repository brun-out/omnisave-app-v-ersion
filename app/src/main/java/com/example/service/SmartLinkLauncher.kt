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
            // 1. Android 11+ zero-permission non-browser native app launch (handles YouTube, Pinterest, Reddit, Spotify, etc.)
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
            } else {
                // 2. Pre-Android 11 deep-link URI scheme helpers for YouTube & Pinterest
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
        }

        // 3. Fallback (or user preference): Open in external browser window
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

    private fun normalizeUrl(rawUrl: String): String {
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

    private fun resolveDeepLinkUri(url: String): Uri? {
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

        return null
    }
}
