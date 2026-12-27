package app.stormlight

import java.io.File
import java.net.URLClassLoader
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The stored light of the places has to match their shapes and lamps. To make the files again after a change, run
 * the tests with STORMLIGHT_BAKE set to 1: `./gradlew :core:test --tests '*BakedTest' --rerun-tasks`
 */
class BakedTest {
  private val files = File("src/main/resources/baked")

  /** Worked out anew, by classes of their own: places remember what they have built. */
  private fun everything(every: Int): Map<String, ByteArray> {
    val paths = System.getProperty("java.class.path").split(File.pathSeparator).map { File(it).toURI().toURL() }
    URLClassLoader(paths.toTypedArray(), ClassLoader.getPlatformClassLoader()).use { own ->
      val baked = own.loadClass("app.stormlight.cinema.Baked")
      @Suppress("UNCHECKED_CAST")
      return baked.getMethod("everything", Int::class.java).invoke(null, every) as Map<String, ByteArray>
    }
  }

  /** Neighbours stored as their differences. The same as Baked.packed. */
  private fun packed(bytes: ByteArray) =
      ByteArray(bytes.size) { i -> if (i < 4) bytes[i] else (bytes[i] - bytes[i - 4]).toByte() }

  @Test
  fun `the stored light belongs to the places as they are`() {
    val baking = System.getenv("STORMLIGHT_BAKE") == "1"
    // One corner in 41 is enough to notice a change.
    val every = if (baking) 1 else 41
    val fresh = everything(every)
    if (baking) {
      files.mkdirs()
      files.listFiles().orEmpty().forEach { it.delete() }
      for ((place, parts) in fresh.entries.groupBy { it.key.substringBefore('/') }) {
        ZipOutputStream(File(files, "$place.zip").outputStream()).use { zip ->
          zip.setLevel(9)
          for ((name, bytes) in parts) {
            zip.putNextEntry(ZipEntry(name.substringAfter('/')).apply { time = 315_532_800_000 })
            zip.write(packed(bytes))
            zip.closeEntry()
          }
        }
      }
    }
    val stored = HashMap<String, ByteArray>()
    for (file in files.listFiles().orEmpty()) ZipInputStream(file.inputStream()).use { zip ->
      while (true) stored["${file.nameWithoutExtension}/${(zip.nextEntry ?: break).name}"] = zip.readBytes()
    }
    assertEquals("Make the stored light again, as this test's comment says", fresh.keys, stored.keys)
    for ((name, bytes) in fresh) {
      val old = stored.getValue(name).also { for (i in 4 until it.size) it[i] = (it[i] + it[i - 4]).toByte() }
      assertEquals("$name has another shape now", bytes.size, old.size)
      // Another processor may round a few rays the other way.
      val channels = if (name.endsWith("/all")) 4 else 2
      val checked = bytes.indices.filter { it / channels % every == 0 }
      val off = checked.count { abs((bytes[it].toInt() and 255) - (old[it].toInt() and 255)) > 6 }
      assertTrue("$name is out of date: $off of ${checked.size}", off < checked.size / 100 + 1)
    }
  }
}
