package app.rakho.media

import android.media.MediaCodecInfo
import android.media.MediaCodecList
import app.rakho.domain.model.SourceInfo
import app.rakho.domain.render.OutputProfile

data class CodecReport(
    val encoderName: String?,
    val encoderSupportsProfile: Boolean,
    /** Sources whose video cannot be decoded at their size on this device. */
    val undecodable: List<SourceInfo>,
    val hardwareEncoder: Boolean,
)

/** Queries the device's codecs before export. Results feed Preflight and the rescue capability flag. */
class Capabilities(private val list: MediaCodecList = MediaCodecList(MediaCodecList.REGULAR_CODECS)) {

    fun check(profile: OutputProfile, sources: Collection<SourceInfo>): CodecReport {
        val fps = profile.rate.numerator.toDouble() / profile.rate.denominator
        val encoder = list.codecInfos.firstOrNull { info ->
            info.isEncoder && info.supportedTypes.any { it.equals(profile.videoMime, ignoreCase = true) } &&
                info.getCapabilitiesForType(profile.videoMime).videoCapabilities
                    ?.areSizeAndRateSupported(profile.width, profile.height, fps) == true
        }
        val undecodable = sources.filter { it.hasVideo }.filterNot { s ->
            val mime = s.videoMime ?: return@filterNot false
            list.codecInfos.any { info ->
                !info.isEncoder && info.supportedTypes.any { it.equals(mime, ignoreCase = true) } &&
                    info.getCapabilitiesForType(mime).videoCapabilities?.isSizeSupported(s.width, s.height) == true
            }
        }
        return CodecReport(
            encoderName = encoder?.name,
            encoderSupportsProfile = encoder != null,
            undecodable = undecodable,
            hardwareEncoder = encoder?.let(::isHardware) ?: false,
        )
    }

    private fun isHardware(info: MediaCodecInfo): Boolean = info.isHardwareAccelerated
}
