package com.glintschedule.app.engine

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import com.glintschedule.app.R
import com.glintschedule.app.data.prefs.IslandMode
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

enum class IslandBrand(val label: String) {
    ANDROID_16("Android 16 实况通知"),
    XIAOMI_HYPEROS("小米 HyperOS 超级岛/焦点通知"),
    OPPO_COLOROS("OPPO/一加/真我 流体云"),
    VIVO_ORIGINOS("vivo/iQOO 原子岛"),
    MEIZU_FLYME("魅族 Flyme 实况通知"),
    STANDARD("标准通知栏倒计时")
}

object DynamicIslandAdapter {

    fun detectBrand(
        manufacturer: String = Build.MANUFACTURER.orEmpty(),
        sdkInt: Int = Build.VERSION.SDK_INT
    ): IslandBrand {
        val m = manufacturer.lowercase()
        return when {
            m.contains("xiaomi") || m.contains("redmi") || m.contains("poco") -> IslandBrand.XIAOMI_HYPEROS
            m.contains("oppo") || m.contains("oneplus") || m.contains("realme") -> IslandBrand.OPPO_COLOROS
            m.contains("vivo") || m.contains("iqoo") -> IslandBrand.VIVO_ORIGINOS
            m.contains("meizu") -> IslandBrand.MEIZU_FLYME
            sdkInt >= 36 -> IslandBrand.ANDROID_16
            else -> IslandBrand.STANDARD
        }
    }

    /**
     * Checks Android 16+ Promoted Ongoing Notifications (Live Updates) permission.
     */
    fun canPostPromotedNotifications(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < 36) return true
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        return runCatching {
            nm.javaClass.getMethod("canPostPromotedNotifications").invoke(nm) as? Boolean ?: false
        }.getOrDefault(false)
    }

    /**
     * Safely queries Xiaomi HyperOS Focus Notification permission via system ContentProvider.
     * Returns null on non-Xiaomi devices or if the provider is inaccessible.
     */
    fun checkHyperOsFocusPermission(context: Context): Boolean? {
        if (detectBrand() != IslandBrand.XIAOMI_HYPEROS) return null
        return runCatching {
            val uri = Uri.parse("content://miui.statusbar.notification.public")
            val extras = Bundle().apply { putString("package", context.packageName) }
            val result = context.contentResolver.call(uri, "canShowFocus", null, extras)
            result?.getBoolean("canShowFocus", false)
        }.getOrNull()
    }

    /**
     * Opens the Android 16 Live Updates / Promoted Notifications settings page,
     * falling back cleanly to the app's notification settings on older OS or custom ROMs.
     */
    fun openPromotedNotificationSettings(context: Context) {
        val promotedIntent = if (Build.VERSION.SDK_INT >= 36) {
            Intent("android.settings.APP_NOTIFICATION_PROMOTION_SETTINGS").apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else null
        if (promotedIntent != null && runCatching { context.startActivity(promotedIntent) }.isSuccess) {
            return
        }
        val appNotifIntent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (runCatching { context.startActivity(appNotifIntent) }.isSuccess) return
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    /**
     * Generates concise status-bar capsule text (<= 7 chars) suited for Android 16
     * `setShortCriticalText` and OEM Dynamic Island / Live Capsule pills.
     */
    fun formatShortChipText(courseName: String, isOngoing: Boolean): String {
        val clean = courseName.trim().replace(" ", "")
        val prefix = if (isOngoing) "" else "下节"
        val maxNameLen = if (isOngoing) 5 else 4
        val shortName = if (clean.length > maxNameLen) clean.take(maxNameLen) else clean.ifEmpty { "课程" }
        val suffix = if (isOngoing) "上课" else ""
        return "$prefix$shortName$suffix".take(7)
    }

    /**
     * Builds a Xiaomi HyperOS 3.0 `miui.focus.param` (`param_v2` + `param_island`) JSON payload,
     * verified directly against real HyperOS 3 FocusPlugin notifications on Xiaomi 13.
     */
    fun buildHyperOsFocusParamJson(
        title: String,
        subtitle: String,
        shortChip: String,
        room: String,
        notifyId: String = "com.glintschedule.app.island",
        accentHex: String = "#1D63ED",
        isOngoing: Boolean
    ): String {
        val stateLabel = if (isOngoing) "上课中" else "即将上课"
        val root = buildJsonObject {
            putJsonObject("param_v2") {
                put("protocol", 1)
                put("notifyId", notifyId)
                put("business", "schedule")
                put("enableFloat", true)
                put("islandFirstFloat", true)
                put("updatable", true)
                put("timeout", 720)
                put("reopen", "reopen")
                put("filterWhenNoPermission", false)
                put("ticker", shortChip)
                put("tickerPic", PIC_KEY_ISLAND)
                put("aodTitle", "$stateLabel · $title")
                put("aodPic", PIC_KEY_ISLAND)
                putJsonObject("baseInfo") {
                    put("type", 1)
                    put("title", title)
                    put("content", if (room.isNotBlank()) "$subtitle · @$room" else subtitle)
                    put("colorTitle", accentHex)
                }
                putJsonObject("param_island") {
                    put("islandProperty", 1)
                    put("islandPriority", 1)
                    put("islandOrder", true)
                    put("islandTimeout", 30)
                    put("expandedTime", 6)
                    put("highlightColor", accentHex)
                    putJsonObject("smallIslandArea") {
                        putJsonObject("picInfo") {
                            put("type", 1)
                            put("pic", PIC_KEY_ISLAND)
                        }
                    }
                    putJsonObject("bigIslandArea") {
                        putJsonObject("imageTextInfoLeft") {
                            put("type", 1)
                            putJsonObject("picInfo") {
                                put("type", 1)
                                put("pic", PIC_KEY_ISLAND)
                            }
                            putJsonObject("textInfo") {
                                put("title", shortChip)
                                put("content", if (room.isNotBlank()) "@$room" else stateLabel)
                                put("useHighLight", true)
                            }
                        }
                        putJsonObject("textInfo") {
                            put("title", stateLabel)
                            put("content", if (room.isNotBlank()) room else "点击查看")
                        }
                    }
                }
            }
        }
        return root.toString()
    }

    /**
     * Applies Android 16 Promoted Ongoing Live Updates (`setRequestPromotedOngoing` + `setShortCriticalText` +
     * optional `ProgressStyle`) and OEM-specific Dynamic Island extras to a platform `Notification.Builder`.
     */
    fun applyToPlatformBuilder(
        context: Context,
        builder: Notification.Builder,
        mode: IslandMode,
        title: String,
        subtitle: String,
        courseName: String,
        room: String,
        isOngoing: Boolean,
        notificationId: Int = 8001,
        progressPercent: Int? = null
    ) {
        if (mode == IslandMode.STANDARD) return

        val shortChip = formatShortChipText(courseName, isOngoing)
        val detected = detectBrand()

        // 1. Android 16 (API 36+) official Live Updates / Promoted Ongoing API
        if (Build.VERSION.SDK_INT >= 36) {
            runCatching {
                builder.javaClass
                    .getMethod("setRequestPromotedOngoing", Boolean::class.javaPrimitiveType)
                    .invoke(builder, true)
            }
            runCatching {
                builder.javaClass
                    .getMethod("setShortCriticalText", String::class.java)
                    .invoke(builder, shortChip)
            }
            if (progressPercent != null) {
                runCatching {
                    val psClass = Class.forName("android.app.Notification\$ProgressStyle")
                    val ps = psClass.getDeclaredConstructor().newInstance()
                    psClass.getMethod("setProgress", Int::class.javaPrimitiveType)
                        .invoke(ps, progressPercent.coerceIn(0, 100))
                    builder.style = ps as Notification.Style
                }
            }
        }

        val extras = Bundle()
        val injectAll = mode == IslandMode.FORCE_ALL

        // 2. Xiaomi HyperOS 3 Focus Notification & Super Island
        if (injectAll || detected == IslandBrand.XIAOMI_HYPEROS) {
            val json = buildHyperOsFocusParamJson(
                title = title,
                subtitle = subtitle,
                shortChip = shortChip,
                room = room,
                notifyId = "${context.packageName}$notificationId",
                isOngoing = isOngoing
            )
            extras.putString("miui.focus.param", json)
            val icon = Icon.createWithResource(context, R.drawable.ic_notification_schedule)
            val picBundle = Bundle().apply {
                putParcelable(PIC_KEY_ISLAND, icon)
                putParcelable(PIC_KEY_SCHEDULE, icon)
            }
            extras.putBundle("miui.focus.pics", picBundle)
        }

        // 3. OPPO / OnePlus / Realme ColorOS Fluid Cloud (流体云) hints
        if (injectAll || detected == IslandBrand.OPPO_COLOROS) {
            extras.putBoolean("is_live_notification", true)
            extras.putString("capsule_title", shortChip)
            extras.putString("capsule_bg_color", "#1D63ED")
            extras.putBundle(
                "oplus_live_capsule",
                Bundle().apply {
                    putBoolean("enable", true)
                    putString("title", shortChip)
                    putString("content", subtitle)
                    putString("bg_color", "#1D63ED")
                }
            )
        }

        // 4. vivo / iQOO OriginOS Atomic Island (原子岛) hints
        if (injectAll || detected == IslandBrand.VIVO_ORIGINOS) {
            extras.putInt("notification.superx.operation", 1)
            extras.putInt("notification.superx.template", 1)
            extras.putString("notification.superx.capsule_title", shortChip)
            extras.putString("notification.superx.capsule_content", room.ifBlank { subtitle })
        }

        // 5. Meizu Flyme Live Notification hints
        if (injectAll || detected == IslandBrand.MEIZU_FLYME) {
            extras.putBoolean("flyme.live_notification.is_live", true)
            extras.putString("flyme.live_notification.capsule_text", shortChip)
        }

        builder.addExtras(extras)
    }

    const val PIC_KEY_ISLAND = "miui.focus.pic_island"
    const val PIC_KEY_SCHEDULE = "miui.focus.pic_schedule"
}
