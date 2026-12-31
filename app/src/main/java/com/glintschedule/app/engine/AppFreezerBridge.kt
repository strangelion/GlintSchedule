package com.glintschedule.app.engine

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.glintschedule.app.model.CampusAppPresets
import com.glintschedule.app.model.FreezerBackend
import java.util.concurrent.TimeUnit

enum class FreezerOp {
    UNFREEZE,
    LAUNCH,
    FREEZE,
    UNFREEZE_TAG,
    FREEZE_TAG,
    FREEZE_AUTO,
    FREEZE_NON_WHITELISTED
}

data class FreezerResult(
    val ok: Boolean,
    val backendUsed: FreezerBackend?,
    val message: String
)

/**
 * Multi-freezer linkage bridge supporting:
 * Hail (雹), BlackRoom (小黑屋), IceBox (冰箱), AirFrozen (空调狗),
 * Island (炼妖壶), Thanox (灭霸/Pro), Brevent (黑阈), and Root (pm).
 */
object AppFreezerBridge {
    private val PACKAGE_REGEX = Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z0-9_]+)+$")

    private val AUTO_PRIORITY = listOf(
        FreezerBackend.HAIL,
        FreezerBackend.BLACKROOM,
        FreezerBackend.ICEBOX,
        FreezerBackend.AIRFROZEN,
        FreezerBackend.ISLAND,
        FreezerBackend.THANOX,
        FreezerBackend.BREVENT
    )

    fun isValidAndroidPackageName(pkg: String): Boolean =
        pkg.length in 3..180 && PACKAGE_REGEX.matches(pkg)

    fun isPackageInstalled(context: Context, packageName: String): Boolean = runCatching {
        context.packageManager.getPackageInfo(packageName, 0)
        true
    }.getOrDefault(false)

    private fun thanoxInstalledPackage(context: Context): String? = when {
        isPackageInstalled(context, CampusAppPresets.PKG_THANOX_PRO) -> CampusAppPresets.PKG_THANOX_PRO
        isPackageInstalled(context, CampusAppPresets.PKG_THANOX) -> CampusAppPresets.PKG_THANOX
        else -> null
    }

    fun isBackendInstalled(context: Context, backend: FreezerBackend): Boolean = when (backend) {
        FreezerBackend.AUTO -> detectInstalledFreezers(context).isNotEmpty()
        FreezerBackend.ROOT_SHELL -> true
        FreezerBackend.THANOX -> thanoxInstalledPackage(context) != null
        else -> backend.packageName?.let { isPackageInstalled(context, it) } == true
    }

    fun detectInstalledFreezers(context: Context): List<FreezerBackend> =
        AUTO_PRIORITY.filter { isBackendInstalled(context, it) }

    fun resolveBackend(context: Context, preferred: FreezerBackend): FreezerBackend? {
        if (preferred == FreezerBackend.ROOT_SHELL) return FreezerBackend.ROOT_SHELL
        if (preferred != FreezerBackend.AUTO) {
            return if (isBackendInstalled(context, preferred)) preferred else null
        }
        return detectInstalledFreezers(context).firstOrNull()
    }

    fun execute(
        context: Context,
        preferred: FreezerBackend,
        op: FreezerOp,
        packageName: String? = null,
        tagName: String? = null
    ): FreezerResult {
        val cleanPkg = packageName?.trim()?.takeIf { it.isNotEmpty() }
        val cleanTag = tagName?.trim()?.takeIf { it.isNotEmpty() } ?: "上课"

        // Tag / non-whitelisted operations are Hail-specific; fall back to Hail if installed
        val targetList: List<FreezerBackend> = when {
            op == FreezerOp.UNFREEZE_TAG || op == FreezerOp.FREEZE_TAG || op == FreezerOp.FREEZE_NON_WHITELISTED -> {
                if (isBackendInstalled(context, FreezerBackend.HAIL)) listOf(FreezerBackend.HAIL) else emptyList()
            }
            preferred == FreezerBackend.AUTO -> detectInstalledFreezers(context)
            preferred == FreezerBackend.ROOT_SHELL -> listOf(FreezerBackend.ROOT_SHELL)
            else -> if (isBackendInstalled(context, preferred)) listOf(preferred) else emptyList()
        }

        if (targetList.isEmpty()) {
            val hint = if (preferred == FreezerBackend.AUTO) {
                "未检测到已安装的冻结工具（支持 雹/小黑屋/冰箱/空调狗/炼妖壶/灭霸/黑阈）"
            } else {
                "未检测到 ${preferred.label}，请确认已安装"
            }
            return FreezerResult(ok = false, backendUsed = null, message = hint)
        }

        val needsPkg = op == FreezerOp.UNFREEZE || op == FreezerOp.LAUNCH || op == FreezerOp.FREEZE
        if (needsPkg && cleanPkg == null) {
            return FreezerResult(ok = false, backendUsed = null, message = "未选择目标应用")
        }

        for (backend in targetList) {
            val ok = when (backend) {
                FreezerBackend.HAIL -> dispatchHail(context, op, cleanPkg, cleanTag)
                FreezerBackend.BLACKROOM -> dispatchBlackRoom(context, op, cleanPkg)
                FreezerBackend.ICEBOX -> dispatchIceBox(context, op, cleanPkg)
                FreezerBackend.AIRFROZEN -> dispatchAirFrozen(context, op, cleanPkg)
                FreezerBackend.ISLAND -> dispatchIsland(context, op, cleanPkg)
                FreezerBackend.THANOX -> dispatchThanox(context, op, cleanPkg)
                FreezerBackend.BREVENT -> dispatchBrevent(context, op, cleanPkg)
                FreezerBackend.ROOT_SHELL -> dispatchRootShell(context, op, cleanPkg)
                FreezerBackend.AUTO -> false
            }
            if (ok) {
                return FreezerResult(
                    ok = true,
                    backendUsed = backend,
                    message = buildSuccessMessage(backend, op, cleanPkg, cleanTag)
                )
            }
        }

        val tried = targetList.joinToString("/") { it.label }
        return FreezerResult(
            ok = false,
            backendUsed = targetList.firstOrNull(),
            message = "调用 $tried 失败，请确认已在工具内开启外部调用/快捷方式授权"
        )
    }

    fun launchOrUnfreezeApp(
        context: Context,
        packageName: String,
        preferred: FreezerBackend = FreezerBackend.AUTO
    ): Boolean {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName)
        if (launchIntent != null) {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (runCatching { context.startActivity(launchIntent) }.isSuccess) return true
        }
        return execute(context, preferred, FreezerOp.LAUNCH, packageName = packageName).ok
    }

    private fun buildSuccessMessage(
        backend: FreezerBackend,
        op: FreezerOp,
        pkg: String?,
        tag: String
    ): String = when (op) {
        FreezerOp.UNFREEZE -> "已通过 ${backend.label} 解冻 ${pkg.orEmpty()}"
        FreezerOp.LAUNCH -> "已通过 ${backend.label} 解冻并启动 ${pkg.orEmpty()}"
        FreezerOp.FREEZE -> "已通过 ${backend.label} 冻结 ${pkg.orEmpty()}"
        FreezerOp.UNFREEZE_TAG -> "已通过 ${backend.label} 解冻标签「$tag」"
        FreezerOp.FREEZE_TAG -> "已通过 ${backend.label} 冻结标签「$tag」"
        FreezerOp.FREEZE_AUTO -> "已触发 ${backend.label} 自动冻结"
        FreezerOp.FREEZE_NON_WHITELISTED -> "已通过 ${backend.label} 冻结非白名单应用"
    }

    private fun tryStart(context: Context, intent: Intent): Boolean {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching { context.startActivity(intent) }.isSuccess
    }

    private fun dispatchHail(context: Context, op: FreezerOp, pkg: String?, tag: String): Boolean {
        val (action, extra, uri) = when (op) {
            FreezerOp.UNFREEZE -> Triple("com.aistra.hail.action.UNFREEZE", "package" to (pkg ?: return false), "hail://unfreeze?package=$pkg")
            FreezerOp.LAUNCH -> Triple("com.aistra.hail.action.LAUNCH", "package" to (pkg ?: return false), "hail://launch?package=$pkg")
            FreezerOp.FREEZE -> Triple("com.aistra.hail.action.FREEZE", "package" to (pkg ?: return false), "hail://freeze?package=$pkg")
            FreezerOp.UNFREEZE_TAG -> Triple("com.aistra.hail.action.UNFREEZE_TAG", "tag" to tag, "hail://unfreeze_tag?tag=${Uri.encode(tag)}")
            FreezerOp.FREEZE_TAG -> Triple("com.aistra.hail.action.FREEZE_TAG", "tag" to tag, "hail://freeze_tag?tag=${Uri.encode(tag)}")
            FreezerOp.FREEZE_AUTO -> Triple("com.aistra.hail.action.FREEZE_AUTO", null, "hail://freeze_auto")
            FreezerOp.FREEZE_NON_WHITELISTED -> Triple("com.aistra.hail.action.FREEZE_NON_WHITELISTED", null, "hail://freeze_non_whitelisted")
        }
        val actIntent = Intent(action).apply {
            `package` = CampusAppPresets.PKG_HAIL
            if (extra != null) putExtra(extra.first, extra.second)
        }
        if (tryStart(context, actIntent)) return true
        return tryStart(context, Intent(Intent.ACTION_VIEW, Uri.parse(uri)))
    }

    private fun dispatchBlackRoom(context: Context, op: FreezerOp, pkg: String?): Boolean {
        val brPkg = CampusAppPresets.PKG_BLACKROOM
        return when (op) {
            FreezerOp.LAUNCH -> {
                val p = pkg ?: return false
                tryStart(context, Intent("web1n.stopapp.action.RUN_APP").setPackage(brPkg).putExtra("package", p).putExtra("packageName", p)) ||
                    tryStart(context, Intent().setComponent(ComponentName(brPkg, "web1n.stopapp.shortcut.RunAppShortcutActivity")).putExtra("package", p).putExtra("packageName", p)) ||
                    tryStart(context, Intent(Intent.ACTION_VIEW, Uri.parse("stopapp://run?package=$p")))
            }
            FreezerOp.UNFREEZE -> {
                val p = pkg ?: return false
                tryStart(context, Intent("web1n.stopapp.action.ENABLE_APP").setPackage(brPkg).putExtra("package", p).putExtra("packageName", p)) ||
                    tryStart(context, Intent("web1n.stopapp.action.RUN_APP").setPackage(brPkg).putExtra("package", p))
            }
            FreezerOp.FREEZE -> {
                val p = pkg ?: return false
                tryStart(context, Intent("web1n.stopapp.action.DISABLE_APP").setPackage(brPkg).putExtra("package", p).putExtra("packageName", p)) ||
                    tryStart(context, Intent("web1n.stopapp.action.FREEZE_APP").setPackage(brPkg).putExtra("package", p))
            }
            FreezerOp.FREEZE_AUTO -> {
                tryStart(context, Intent("web1n.stopapp.action.FREEZE_ALL").setPackage(brPkg)) ||
                    tryStart(context, Intent().setComponent(ComponentName(brPkg, "web1n.stopapp.shortcut.FreezeAllActivity"))) ||
                    tryStart(context, Intent(Intent.ACTION_VIEW, Uri.parse("stopapp://freeze_all")))
            }
            else -> false
        }
    }

    private fun dispatchIceBox(context: Context, op: FreezerOp, pkg: String?): Boolean {
        val ibPkg = CampusAppPresets.PKG_ICEBOX
        return when (op) {
            FreezerOp.LAUNCH, FreezerOp.UNFREEZE -> {
                val p = pkg ?: return false
                tryStart(context, Intent("com.catchingnow.icebox.action.LAUNCH").setPackage(ibPkg).putExtra("package", p).putExtra("packageName", p)) ||
                    tryStart(context, Intent().setComponent(ComponentName(ibPkg, "com.catchingnow.icebox.activity.ShortcutLaunchActivity")).putExtra("package", p).putExtra("packageName", p)) ||
                    tryStart(context, Intent(Intent.ACTION_VIEW, Uri.parse("icebox://launch?package=$p")))
            }
            FreezerOp.FREEZE -> {
                val p = pkg ?: return false
                tryStart(context, Intent("com.catchingnow.icebox.action.FREEZE").setPackage(ibPkg).putExtra("package", p).putExtra("packageName", p)) ||
                    tryStart(context, Intent(Intent.ACTION_VIEW, Uri.parse("icebox://freeze?package=$p")))
            }
            FreezerOp.FREEZE_AUTO -> {
                tryStart(context, Intent("com.catchingnow.icebox.action.FREEZE_ALL").setPackage(ibPkg)) ||
                    tryStart(context, Intent().setComponent(ComponentName(ibPkg, "com.catchingnow.icebox.activity.FreezeAllActivity")))
            }
            else -> false
        }
    }

    private fun dispatchAirFrozen(context: Context, op: FreezerOp, pkg: String?): Boolean {
        val afPkg = CampusAppPresets.PKG_AIRFROZEN
        return when (op) {
            FreezerOp.LAUNCH, FreezerOp.UNFREEZE -> {
                val p = pkg ?: return false
                tryStart(context, Intent("me.yourbay.airfrozen.action.LAUNCH").setPackage(afPkg).putExtra("package", p).putExtra("packageName", p)) ||
                    tryStart(context, Intent().setComponent(ComponentName(afPkg, "me.yourbay.airfrozen.shortcut.ShortcutActivity")).putExtra("package", p).putExtra("packageName", p))
            }
            FreezerOp.FREEZE -> {
                val p = pkg ?: return false
                tryStart(context, Intent("me.yourbay.airfrozen.action.FREEZE").setPackage(afPkg).putExtra("package", p).putExtra("packageName", p))
            }
            FreezerOp.FREEZE_AUTO -> {
                tryStart(context, Intent("me.yourbay.airfrozen.action.FREEZE_ALL").setPackage(afPkg)) ||
                    tryStart(context, Intent().setComponent(ComponentName(afPkg, "me.yourbay.airfrozen.shortcut.FreezeAllActivity")))
            }
            else -> false
        }
    }

    private fun dispatchIsland(context: Context, op: FreezerOp, pkg: String?): Boolean {
        val islandPkg = CampusAppPresets.PKG_ISLAND
        val p = pkg ?: return false
        return when (op) {
            FreezerOp.UNFREEZE -> {
                tryStart(context, Intent("com.oasisfeng.island.action.UNFREEZE", Uri.parse("package:$p")).setPackage(islandPkg).putExtra("package", p))
            }
            FreezerOp.LAUNCH -> {
                tryStart(context, Intent("com.oasisfeng.island.action.LAUNCH_APP", Uri.parse("package:$p")).setPackage(islandPkg).putExtra("package", p)) ||
                    tryStart(context, Intent("com.oasisfeng.island.action.UNFREEZE", Uri.parse("package:$p")).setPackage(islandPkg).putExtra("package", p))
            }
            FreezerOp.FREEZE -> {
                tryStart(context, Intent("com.oasisfeng.island.action.FREEZE", Uri.parse("package:$p")).setPackage(islandPkg).putExtra("package", p))
            }
            else -> false
        }
    }

    private fun dispatchThanox(context: Context, op: FreezerOp, pkg: String?): Boolean {
        val thanoxPkg = thanoxInstalledPackage(context) ?: return false
        val p = pkg ?: return false
        return when (op) {
            FreezerOp.UNFREEZE -> {
                tryStart(context, Intent("github.tornaco.android.thanos.action.ENABLE_APP").setPackage(thanoxPkg).putExtra("pkg", p).putExtra("package", p))
            }
            FreezerOp.LAUNCH -> {
                tryStart(context, Intent("github.tornaco.android.thanos.action.LAUNCH_APP").setPackage(thanoxPkg).putExtra("pkg", p).putExtra("package", p)) ||
                    tryStart(context, Intent("github.tornaco.android.thanos.action.ENABLE_APP").setPackage(thanoxPkg).putExtra("pkg", p).putExtra("package", p))
            }
            FreezerOp.FREEZE -> {
                tryStart(context, Intent("github.tornaco.android.thanos.action.DISABLE_APP").setPackage(thanoxPkg).putExtra("pkg", p).putExtra("package", p))
            }
            else -> false
        }
    }

    private fun dispatchBrevent(context: Context, op: FreezerOp, pkg: String?): Boolean {
        val brvPkg = CampusAppPresets.PKG_BREVENT
        return when (op) {
            FreezerOp.FREEZE -> {
                val p = pkg ?: return false
                tryStart(context, Intent("me.piebridge.brevent.intent.action.STOP").setPackage(brvPkg).putExtra("package", p))
            }
            FreezerOp.FREEZE_AUTO -> {
                val launch = context.packageManager.getLaunchIntentForPackage(brvPkg)
                tryStart(context, Intent("me.piebridge.brevent.intent.action.STANDBY").setPackage(brvPkg)) ||
                    (launch != null && tryStart(context, launch))
            }
            else -> false
        }
    }

    private fun dispatchRootShell(context: Context, op: FreezerOp, pkg: String?): Boolean {
        val p = pkg ?: return false
        if (!isValidAndroidPackageName(p)) return false
        val cmd = when (op) {
            FreezerOp.UNFREEZE, FreezerOp.LAUNCH -> "pm enable $p"
            FreezerOp.FREEZE -> "pm disable-user --user 0 $p"
            else -> return false
        }
        val ok = runCatching {
            val proc = ProcessBuilder("su", "-c", cmd)
                .redirectErrorStream(true)
                .start()
            val finished = proc.waitFor(4, TimeUnit.SECONDS)
            if (!finished) {
                proc.destroyForcibly()
                return@runCatching false
            }
            proc.exitValue() == 0
        }.getOrDefault(false)
        if (!ok) return false
        if (op == FreezerOp.LAUNCH) {
            context.packageManager.getLaunchIntentForPackage(p)?.let { tryStart(context, it) }
        }
        return true
    }
}
