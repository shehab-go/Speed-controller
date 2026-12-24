package com.shehabgo.speedinternet.core.model

import androidx.compose.runtime.Immutable
import com.shehabgo.speedinternet.core.network.SmartScenario
import com.shehabgo.speedinternet.core.network.SmartScenarioEngine

/**
 * Verified vector icon presets selectable for custom Smart Modes.
 */
enum class SmartModeIcon(val code: String) {
    LEAF("leaf"),
    BOLT("bolt"),
    SHIELD("shield"),
    SPEED("speed"),
    STAR("star"),
    APPS("apps"),
    WIFI("wifi"),
    CELLULAR("cellular"),
    ;

    companion object {
        fun fromCode(code: String?): SmartModeIcon =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: STAR
    }
}

/**
 * Optional network condition that automatically arms and activates a Smart Mode
 * when the device connects to that specific transport.
 */
enum class SmartModeNetworkTrigger {
    NONE,
    CELLULAR,
    WIFI,
}

/**
 * Tracks how the currently active Smart Mode was activated so automation
 * never overrides an explicit manual choice by the user.
 */
enum class SmartModeTriggerSource {
    MANUAL,
    SCHEDULE,
    CELLULAR,
    WIFI,
    ;

    companion object {
        fun fromCode(code: String?): SmartModeTriggerSource =
            entries.firstOrNull { it.name.equals(code, ignoreCase = true) } ?: MANUAL
    }
}

@Immutable
data class SmartModeProfile(
    val id: String,
    val builtInScenario: SmartScenario? = null,
    val customName: String = "",
    val icon: SmartModeIcon = SmartModeIcon.STAR,
    val globalLimit: SpeedLimitConfig = SpeedLimitConfig(
        downloadBytesPerSec = 4L * SpeedUnit.BYTES_PER_MBIT,
        uploadBytesPerSec = 2L * SpeedUnit.BYTES_PER_MBIT,
        presetId = "data_saver",
    ),
    val defaultAppLimit: LimitPair = LimitPair(
        downloadBytesPerSec = 2L * SpeedUnit.BYTES_PER_MBIT,
        uploadBytesPerSec = 1L * SpeedUnit.BYTES_PER_MBIT,
    ),
    val appOverrides: Map<String, LimitPair> = emptyMap(),
    val useCustomApps: Boolean = false,
    val networkScope: AppRuleScope = AppRuleScope.ALL,
    val enableVideoSaver: Boolean = true,
    val scheduleEnabled: Boolean = false,
    val scheduleStartMinute: Int = 0,
    val scheduleEndMinute: Int = 7 * 60,
    val networkTrigger: SmartModeNetworkTrigger = SmartModeNetworkTrigger.NONE,
    val lockManualControls: Boolean = true,
    val isCustomized: Boolean = false,
) {
    val isCustomMode: Boolean
        get() = builtInScenario == null

    val autoTriggerOnCellular: Boolean
        get() = networkTrigger == SmartModeNetworkTrigger.CELLULAR

    val autoTriggerOnWifi: Boolean
        get() = networkTrigger == SmartModeNetworkTrigger.WIFI

    val hasAutomation: Boolean
        get() = scheduleEnabled || networkTrigger != SmartModeNetworkTrigger.NONE

    companion object {
        const val MAX_CUSTOM_MODES = 3
    }
}

@Immutable
data class SmartModesConfig(
    val builtInOverrides: Map<SmartScenario, SmartModeProfile> = emptyMap(),
    val customModes: List<SmartModeProfile> = emptyList(),
) {
    fun profileFor(scenario: SmartScenario): SmartModeProfile =
        builtInOverrides[scenario] ?: SmartScenarioEngine.defaultProfileFor(scenario)

    fun allModes(): List<SmartModeProfile> = buildList(SmartScenario.entries.size + customModes.size) {
        for (scenario in SmartScenario.entries) {
            add(profileFor(scenario))
        }
        addAll(customModes)
    }

    fun findById(id: String?): SmartModeProfile? {
        if (id.isNullOrBlank()) return null
        val scenario = SmartScenario.entries.firstOrNull { it.name == id }
        if (scenario != null) return profileFor(scenario)
        return customModes.firstOrNull { it.id == id }
    }

    val customizedCount: Int
        get() = builtInOverrides.values.count { it.isCustomized } + customModes.size

    val hasAnySchedule: Boolean
        get() = allModes().any { it.scheduleEnabled }

    fun cellularTriggerMode(): SmartModeProfile? =
        allModes().firstOrNull { it.networkTrigger == SmartModeNetworkTrigger.CELLULAR }

    fun wifiTriggerMode(): SmartModeProfile? =
        allModes().firstOrNull { it.networkTrigger == SmartModeNetworkTrigger.WIFI }

    fun triggerModeFor(transport: NetworkTransport): SmartModeProfile? = when (transport) {
        NetworkTransport.CELLULAR -> cellularTriggerMode()
        NetworkTransport.WIFI -> wifiTriggerMode()
        NetworkTransport.OTHER, NetworkTransport.NONE -> null
    }
}

/**
 * Pure Kotlin lossless codec for DataStore persistence (no org.json dependency
 * so local JVM unit tests execute directly without Robolectric).
 *
 * Record format (19 pipe-delimited fields; backward-compatible with legacy 18-field records):
 * id|scenario|encodedName|icon|gDl|gUl|preset|dDl|dUl|useCustom|scope|videoSaver|schedOn|startMin|endMin|networkTrigger|isCust|encodedApps|lockControls
 */
object SmartModesCodec {
    private const val LEGACY_FIELD_COUNT = 18
    private const val FIELD_COUNT = 19

    fun encode(config: SmartModesConfig): Set<String> {
        val records = LinkedHashSet<String>()
        for (profile in config.builtInOverrides.values) {
            records += encodeProfile(profile)
        }
        for (profile in config.customModes.take(SmartModeProfile.MAX_CUSTOM_MODES)) {
            records += encodeProfile(profile)
        }
        return records
    }

    fun decode(rawSet: Set<String>?): SmartModesConfig {
        if (rawSet.isNullOrEmpty()) return SmartModesConfig()
        val builtIns = LinkedHashMap<SmartScenario, SmartModeProfile>()
        val customs = ArrayList<SmartModeProfile>()

        for (entry in rawSet) {
            val profile = decodeProfile(entry) ?: continue
            val scenario = profile.builtInScenario
            if (scenario != null) {
                builtIns[scenario] = profile
            } else if (customs.size < SmartModeProfile.MAX_CUSTOM_MODES) {
                customs += profile
            }
        }
        // Preserve deterministic ordering for custom modes
        customs.sortBy { it.id }
        return SmartModesConfig(
            builtInOverrides = builtIns,
            customModes = customs,
        )
    }

    internal fun encodeProfile(profile: SmartModeProfile): String {
        val encodedName = percentEncode(profile.customName)
        val encodedPreset = percentEncode(profile.globalLimit.presetId ?: "")
        val encodedApps = profile.appOverrides.entries.joinToString(";") { (pkg, pair) ->
            "${percentEncode(pkg)}=${pair.downloadBytesPerSec}:${pair.uploadBytesPerSec}"
        }
        return listOf(
            percentEncode(profile.id),
            profile.builtInScenario?.name ?: "",
            encodedName,
            profile.icon.code,
            profile.globalLimit.downloadBytesPerSec.coerceAtLeast(0L).toString(),
            profile.globalLimit.uploadBytesPerSec.coerceAtLeast(0L).toString(),
            encodedPreset,
            profile.defaultAppLimit.downloadBytesPerSec.coerceAtLeast(0L).toString(),
            profile.defaultAppLimit.uploadBytesPerSec.coerceAtLeast(0L).toString(),
            if (profile.useCustomApps) "1" else "0",
            profile.networkScope.name,
            if (profile.enableVideoSaver) "1" else "0",
            if (profile.scheduleEnabled) "1" else "0",
            profile.scheduleStartMinute.coerceIn(0, 1439).toString(),
            profile.scheduleEndMinute.coerceIn(0, 1439).toString(),
            when (profile.networkTrigger) {
                SmartModeNetworkTrigger.NONE -> "0"
                SmartModeNetworkTrigger.CELLULAR -> "CELLULAR"
                SmartModeNetworkTrigger.WIFI -> "WIFI"
            },
            if (profile.isCustomized) "1" else "0",
            encodedApps,
            if (profile.lockManualControls) "1" else "0",
        ).joinToString("|")
    }

    internal fun decodeProfile(raw: String): SmartModeProfile? {
        val parts = raw.split('|')
        if (parts.size != LEGACY_FIELD_COUNT && parts.size != FIELD_COUNT) return null
        val id = percentDecode(parts[0])
        if (id.isBlank()) return null
        val scenario = parts[1].takeIf { it.isNotEmpty() }?.let { rawScenario ->
            SmartScenario.entries.firstOrNull { it.name == rawScenario }
        }
        val name = percentDecode(parts[2])
        val icon = SmartModeIcon.fromCode(parts[3])
        val gDl = parts[4].toLongOrNull()?.coerceAtLeast(0L) ?: return null
        val gUl = parts[5].toLongOrNull()?.coerceAtLeast(0L) ?: return null
        val presetId = percentDecode(parts[6]).ifEmpty { null }
        val dDl = parts[7].toLongOrNull()?.coerceAtLeast(0L) ?: return null
        val dUl = parts[8].toLongOrNull()?.coerceAtLeast(0L) ?: return null
        val useCustomApps = parts[9] == "1"
        val scope = AppRuleScope.entries.firstOrNull { it.name == parts[10] } ?: AppRuleScope.ALL
        val enableVideoSaver = parts[11] == "1"
        val scheduleEnabled = parts[12] == "1"
        val startMin = parts[13].toIntOrNull()?.coerceIn(0, 1439) ?: 0
        val endMin = parts[14].toIntOrNull()?.coerceIn(0, 1439) ?: (7 * 60)
        val networkTrigger = when (parts[15].uppercase()) {
            "1", "CELLULAR" -> SmartModeNetworkTrigger.CELLULAR
            "WIFI" -> SmartModeNetworkTrigger.WIFI
            else -> SmartModeNetworkTrigger.NONE
        }
        val isCustomized = parts[16] == "1"
        val lockManualControls = parts.getOrNull(18)?.let { it == "1" } ?: true
        val overrides = LinkedHashMap<String, LimitPair>()
        if (parts[17].isNotEmpty()) {
            for (token in parts[17].split(';')) {
                val eqIdx = token.indexOf('=')
                if (eqIdx <= 0) continue
                val pkg = percentDecode(token.substring(0, eqIdx))
                val rates = token.substring(eqIdx + 1).split(':')
                if (pkg.isBlank() || rates.size != 2) continue
                val dl = rates[0].toLongOrNull()?.coerceAtLeast(0L) ?: continue
                val ul = rates[1].toLongOrNull()?.coerceAtLeast(0L) ?: continue
                overrides[pkg] = LimitPair(dl, ul)
            }
        }
        return SmartModeProfile(
            id = id,
            builtInScenario = scenario,
            customName = name,
            icon = icon,
            globalLimit = SpeedLimitConfig(
                downloadBytesPerSec = gDl,
                uploadBytesPerSec = gUl,
                presetId = presetId,
            ),
            defaultAppLimit = LimitPair(dDl, dUl),
            appOverrides = overrides,
            useCustomApps = useCustomApps,
            networkScope = scope,
            enableVideoSaver = enableVideoSaver,
            scheduleEnabled = scheduleEnabled,
            scheduleStartMinute = startMin,
            scheduleEndMinute = endMin,
            networkTrigger = networkTrigger,
            lockManualControls = lockManualControls,
            isCustomized = isCustomized,
        )
    }

    private fun percentEncode(value: String): String {
        if (value.isEmpty()) return ""
        val bytes = value.encodeToByteArray()
        val sb = StringBuilder(bytes.size)
        for (b in bytes) {
            val c = b.toInt() and 0xFF
            val isSafe = (c in 'a'.code..'z'.code) ||
                (c in 'A'.code..'Z'.code) ||
                (c in '0'.code..'9'.code) ||
                c == '.'.code || c == '_'.code || c == '-'.code
            if (isSafe) {
                sb.append(c.toChar())
            } else {
                sb.append('%')
                sb.append(HEX[c ushr 4])
                sb.append(HEX[c and 0x0F])
            }
        }
        return sb.toString()
    }

    private fun percentDecode(value: String): String {
        if (value.isEmpty() || !value.contains('%')) return value
        val out = ArrayList<Byte>(value.length)
        var i = 0
        while (i < value.length) {
            val ch = value[i]
            if (ch == '%' && i + 2 < value.length) {
                val hi = hexDigit(value[i + 1])
                val lo = hexDigit(value[i + 2])
                if (hi >= 0 && lo >= 0) {
                    out.add(((hi shl 4) or lo).toByte())
                    i += 3
                    continue
                }
            }
            for (b in ch.toString().encodeToByteArray()) {
                out.add(b)
            }
            i++
        }
        return out.toByteArray().decodeToString()
    }

    private fun hexDigit(ch: Char): Int = when (ch) {
        in '0'..'9' -> ch - '0'
        in 'A'..'F' -> ch - 'A' + 10
        in 'a'..'f' -> ch - 'a' + 10
        else -> -1
    }

    private const val HEX = "0123456789ABCDEF"
}
