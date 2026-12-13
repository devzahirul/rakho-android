package app.rakho.media

import android.media.MediaCodecList
import android.media.MediaFormat
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Measures the real AAC encoder on the device under test and checks the result is plausible. */
@RunWith(AndroidJUnit4::class)
class AacPrimingDeviceTest {
    @Test
    fun measuresTheDefaultAacEncoder() {
        val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, AacPriming.SAMPLE_RATE, 2)
            .apply { setInteger(MediaFormat.KEY_BIT_RATE, 192_000) }
        val name = MediaCodecList(MediaCodecList.REGULAR_CODECS).findEncoderForFormat(format)
        assertNotNull("no AAC encoder", name)
        val delay = AacPriming.measure(name!!, 2, 192_000)
        Log.i("AacPriming", "encoder=$name delay=$delay samples")
        assertNotNull("could not measure $name", delay)
        assertTrue("implausible delay $delay for $name", delay!! in 256..4096)
    }
}
