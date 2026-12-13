package app.rakho.media

import org.junit.Assume.assumeTrue
import java.io.File
import java.util.concurrent.TimeUnit

/** Media produced by tools/fixture (generate.py and rescue_proof.py) for the 270x480 fixture. */
object Fixture {
    val dir = File(System.getProperty("rakho.fixtureDir") ?: "fixtures/dhaka-diaries-small")
    val repo = File(System.getProperty("rakho.repoDir") ?: ".")
    val rescue = File(dir, "rescue")

    fun require() {
        val present = File(rescue, "sections/section-09.mp4").isFile && File(rescue, "mix.m4a").isFile
        if (System.getProperty("rakho.requireFixtures") == "true") {
            check(present) { "fixture media missing in $dir; run tools/fixture/generate.py and rescue_proof.py" }
        }
        assumeTrue("fixture media not generated", present)
    }

    fun section(i: Int) = File(rescue, "sections/section-%02d.mp4".format(i))

    /** Runs the independent Python verifier and returns its exit code and output. */
    fun verify(file: File, vararg args: String): Pair<Int, String> {
        val p = ProcessBuilder("python3", File(repo, "tools/fixture/verify.py").path, file.path, *args)
            .redirectErrorStream(true).start()
        val out = p.inputStream.bufferedReader().readText()
        check(p.waitFor(5, TimeUnit.MINUTES)) { "verifier timed out" }
        return p.exitValue() to out
    }
}
