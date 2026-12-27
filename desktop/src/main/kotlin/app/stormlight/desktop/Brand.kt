package app.stormlight.desktop

import app.stormlight.TestBuild
import java.awt.Color
import java.awt.Dimension
import java.awt.Image
import java.awt.TrayIcon
import java.awt.Window
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import java.awt.image.BaseMultiResolutionImage
import java.awt.image.BufferedImage
import javax.imageio.ImageIO
import org.lwjgl.glfw.GLFW.glfwSetWindowIcon
import org.lwjgl.glfw.GLFWImage
import org.lwjgl.system.MemoryUtil

/**
 * StormLight's icon, which tools/MakeBrand.java draws into resources/brand from branding/stormlight-mark.svg.
 * The tray and the window always show it tiny, so up to 64 pixels theirs is the screen and the S without the seats.
 */
internal object Brand {
  private val SIZES = intArrayOf(16, 20, 22, 24, 32, 40, 48, 64, 128, 256)

  /**
   * Windows' taskbar is light: the small icons are then the dark screen with a white S, where on a dark taskbar they
   * are the white screen with a dark S. Read once, so a change of theme shows the next time StormLight starts.
   */
  private val lightTaskbar: Boolean by lazy {
    System.getProperty("os.name").startsWith("Windows") &&
        runCatching {
              val key = "HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Themes\\Personalize"
              val reg = ProcessBuilder("reg", "query", key, "/v", "SystemUsesLightTheme").redirectErrorStream(true).start()
              val said = reg.inputStream.bufferedReader().readText()
              reg.waitFor()
              Regex("REG_DWORD\\s+0x0*1\\b").containsMatchIn(said)
            }
            .getOrDefault(false)
  }

  /** (icon-16 to icon-48 have no seats and no tile already; the large ones are the same on light and dark) */
  private fun image(size: Int): BufferedImage? {
    val test = if (TestBuild.on) "test-" else ""
    val rest = "${if (size in 41..64) "small-" else ""}icon-$size.png"
    fun read(name: String) =
        Brand::class.java.getResourceAsStream("/brand/$name")?.use { runCatching { ImageIO.read(it) }.getOrNull() }
    return (if (lightTaskbar) read("${test}light-$rest") else null) ?: read("$test$rest")
  }

  /**
   * The picture for a tray that says its icons are this many pixels across. On a scaled monitor Windows draws
   * more pixels than it says, so this carries every small size and Java takes the one that fits.
   */
  fun trayIcon(size: Int): Image? {
    val images = SIZES.filter { it <= 64 }.mapNotNull(::image)
    if (images.isEmpty()) return null
    val base = images.indexOfFirst { it.width >= size }.takeIf { it >= 0 } ?: images.lastIndex
    return BaseMultiResolutionImage(base, *images.toTypedArray())
  }

  /**
   * For Linux, once [icon] is in the tray. Java draws it 24 pixels across whatever room the panel gives it (22 is
   * usual), which cuts off two sides or leaves a gap, and paints white where it is see-through. So it gets a picture
   * that fills the room it really has, square to the corners.
   */
  fun fitTray(icon: TrayIcon) {
    val place = Window.getWindows().lastOrNull { it.javaClass.name.endsWith("XTrayIconEmbeddedFrame") } ?: return
    var fitted = Dimension()
    fun fit() {
      val size = place.size
      if (size == fitted) return
      icon.image = squareTile(size.width, size.height) ?: return
      icon.isImageAutoSize = false
      fitted = size
    }
    place.addComponentListener(
        object : ComponentAdapter() {
          override fun componentResized(e: ComponentEvent) = fit()
        })
    fit()
  }

  /** The tiny icon with its round corners filled in: the largest picture that fits, with the tile's colour around it. */
  private fun squareTile(width: Int, height: Int): BufferedImage? {
    val picture = image(SIZES.lastOrNull { it <= minOf(width, height) } ?: return null) ?: return null
    return BufferedImage(width, height, BufferedImage.TYPE_INT_RGB).apply {
      createGraphics().apply {
        color = if (TestBuild.on) Color(0x1F, 0x5C, 0x99) else Color(0x1E, 0x1D, 0x19) // (the tile's colour: the small pictures have none)
        fillRect(0, 0, width, height)
        drawImage(picture, (width - picture.width) / 2, (height - picture.height) / 2, null)
        dispose()
      }
    }
  }

  /**
   * Gives the cinema's window its icon. The window belongs to the Java runtime, not to StormLight.exe,
   * so without this the taskbar and Alt+Tab show Windows' blank placeholder.
   */
  fun setWindowIcon(window: Long) {
    val images = SIZES.toList().mapNotNull(::image)
    if (images.isEmpty()) return
    val list = GLFWImage.malloc(images.size)
    val buffers =
        images.mapIndexed { i, image ->
          val pixels = MemoryUtil.memAlloc(image.width * image.height * 4)
          for (y in 0 until image.height) for (x in 0 until image.width) {
            val argb = image.getRGB(x, y)
            pixels.put((argb shr 16).toByte()).put((argb shr 8).toByte()).put(argb.toByte()).put((argb ushr 24).toByte())
          }
          pixels.flip()
          list[i].set(image.width, image.height, pixels)
          pixels
        }
    glfwSetWindowIcon(window, list)
    buffers.forEach { MemoryUtil.memFree(it) }
    MemoryUtil.memFree(list)
  }
}
