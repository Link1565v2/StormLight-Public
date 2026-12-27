package app.stormlight

import app.stormlight.playback.PlayerLog
import org.junit.Assert.assertEquals
import org.junit.Test

class PlayerLogTest {
  private val url = "http://127.0.0.1:9/0a1b/Made%20Up%20Film%20%2B%20More.mkv"

  @Test
  fun `an address goes, and what went wrong stays`() {
    assertEquals("Failed to open (address)", PlayerLog.clean("Failed to open $url.", url))
    assertEquals("Failed to open (address)", PlayerLog.clean("Failed to open $url.")) // (one from before)
    assertEquals("Can not open external file (address)", PlayerLog.clean("Can not open external file https://plex.example/library/streams/4?a=b"))
  }

  @Test
  fun `a name goes however it is written`() {
    assertEquals("(name): bad index", PlayerLog.clean("Made Up Film + More.mkv: bad index", url))
    assertEquals("(name): bad index", PlayerLog.clean("Made%20Up%20Film%20%2B%20More.mkv: bad index", url))
    assertEquals("Title (name) is odd", PlayerLog.clean("Title made up film + more is odd", url))
    assertEquals("Playing (name)", PlayerLog.clean("Playing A Plex Film", "http://plex.example/library/parts/7/file.mkv", "A Plex Film"))
  }

  @Test
  fun `a path on the PC goes`() {
    assertEquals("Cannot open file '(file)': No such file", PlayerLog.clean("""Cannot open file 'D:\My Films\Made Up.mkv': No such file"""))
  }

  @Test
  fun `a path on Linux or a share goes, folders and all`() {
    for (path in listOf("/home/someone/My Films/Made Up?.mkv", """\\nas\My Films\Made Up.mkv""")) {
      assertEquals("Failed to open (file).", PlayerLog.clean("Failed to open $path.", path))
      assertEquals("(name): bad index", PlayerLog.clean(path.substringAfterLast('/').substringAfterLast('\\') + ": bad index", path))
    }
  }

  @Test
  fun `other messages are left alone`() {
    for (text in listOf("Could not connect to server", "Audio/Video desynchronisation detected!", "HTTP error 404: Not Found")) {
      assertEquals(text, PlayerLog.clean(text, url, "Up"))
    }
    assertEquals("odd name", PlayerLog.clean("odd name", "http://127.0.0.1:9/0a1b/100%.mkv"))
  }
}
