package app.stormlight.desktop

import app.stormlight.TestBuild
import app.stormlight.discord.HouseDiscord
import app.stormlight.discord.HouseReceiver
import app.stormlight.discord.HouseReceiver.Pairing
import app.stormlight.discord.PcDiscord
import java.awt.BorderLayout
import java.awt.Color
import java.awt.Cursor
import java.awt.Dimension
import java.awt.FlowLayout
import java.awt.Font
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.RenderingHints
import java.awt.event.KeyEvent
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import java.io.File
import java.io.IOException
import javax.swing.BorderFactory
import javax.swing.JButton
import javax.swing.JComponent
import javax.swing.JDialog
import javax.swing.JLabel
import javax.swing.JPanel
import javax.swing.JTextArea
import javax.swing.KeyStroke
import javax.swing.SwingUtilities
import javax.swing.Timer
import javax.swing.WindowConstants
import javax.swing.plaf.basic.BasicButtonUI

/**
 * Show on Discord for the headsets and phones in the house: the tray hears what they play ([HouseReceiver]) and tells
 * the Discord on this PC. Each is let in once, in a small window of the tray's own, so the cinema needn't be open.
 * Being let in also lets the PC pass friends on to the rooms a device hosts ([roomKeys]).
 */
internal class DevicesDiscord(private val options: Options) : AutoCloseable {
  private val link =
      DiscordLink(if (options.discord != null) "1" else DISCORD_APP_ID, { if (options.discordOff) emptySequence() else PcSystem.current.discord(options.discord) })
  private var receiver: HouseReceiver? = null
  private var window: Window? = null

  /** Starts listening, unless it does already. */
  @Synchronized
  fun start(): HouseReceiver? {
    receiver?.let { return it }
    receiver =
        try {
          // In a file of its own: the cinema writes its settings whole.
          HouseReceiver(
              store(options), link,
              {
                when (link.state.value) {
                  DiscordState.Connected -> PcDiscord.Connected
                  is DiscordState.Refused -> PcDiscord.Refused
                  else -> PcDiscord.Waiting
                }
              },
              Integer.getInteger("stormlight.discord.port", HouseDiscord.PORT))
        } catch (_: IOException) {
          null // The port is taken.
        }
    return receiver
  }

  /** What the devices let in sign their rooms with. */
  fun roomKeys(): List<ByteArray> = start()?.roomKeys().orEmpty()

  /** Opens the window that lets a device in. */
  fun connect() {
    val to = start()
    SwingUtilities.invokeLater {
      window?.dispose()
      window = Window(to).apply { isVisible = true; toFront() }
    }
  }

  @Synchronized
  override fun close() {
    receiver?.close()
    receiver = null
    link.close()
  }

  companion object {
    private fun store(options: Options) = FileStore(File(options.data, "discord-devices"), PcSystem.current.vault(options))

    /** The same as the tray's, for a cinema without one, which passes rooms on itself. */
    fun roomKeys(options: Options): List<ByteArray> = HouseReceiver.roomKeys(store(options))
  }

  /** In the setup's colours, whatever the system's own look: large enough to read from the sofa with a headset half on. */
  private class Window(private val receiver: HouseReceiver?) : JDialog(null as java.awt.Frame?, "Connect a headset or phone") {
    private val heading = JLabel().apply {
      font = Font(FACE, Font.BOLD, 20)
      foreground = Color.WHITE
      putClientProperty("html.disable", true) // Names come from the network.
    }
    private val text = JTextArea().apply {
      font = Font(FACE, Font.PLAIN, 15)
      foreground = TEXT
      isOpaque = false
      isEditable = false
      isFocusable = false
      highlighter = null
      lineWrap = true
      wrapStyleWord = true
      border = BorderFactory.createEmptyBorder(10, 0, 0, 20) // Lines come out a little wider than Java reckons.
    }
    private val code = JLabel(" ", JLabel.CENTER).apply {
      font = Font(FACE, Font.BOLD, 46)
      foreground = GOLD
      background = RAISED
      isOpaque = true
      border = BorderFactory.createEmptyBorder(8, 0, 12, 0)
    }
    private val codeSpace = JPanel(BorderLayout()).apply {
      isOpaque = false
      border = BorderFactory.createEmptyBorder(18, 0, 0, 0)
      add(code)
    }
    private val yes = Choice("Yes, it's the same", main = true) { receiver?.allow() }
    private val no = Choice("No") { receiver?.pair() }
    private val forget = Choice("Disconnect all") { receiver?.forgetAll(); receiver?.pair() }
    private val done = Choice("Close") { dispose() }
    private var shown: Any? = null
    private val timer = Timer(200) { refresh() }

    init {
      defaultCloseOperation = WindowConstants.DISPOSE_ON_CLOSE
      Brand.trayIcon(32)?.let { setIconImage(it) }
      isAlwaysOnTop = true // Over a cinema that fills the screen.
      isResizable = false
      contentPane =
          JPanel(BorderLayout()).apply {
            background = BACKGROUND
            border = BorderFactory.createEmptyBorder(22, 26, 20, 26)
            add(heading, BorderLayout.NORTH)
            add(JPanel(BorderLayout()).apply { isOpaque = false; add(text, BorderLayout.NORTH); add(codeSpace, BorderLayout.SOUTH) }, BorderLayout.CENTER)
            add(
                JPanel(FlowLayout(FlowLayout.RIGHT, 0, 0)).apply {
                  isOpaque = false
                  border = BorderFactory.createEmptyBorder(22, 0, 0, 0)
                  listOf(forget, no, yes, done).forEach(::add)
                },
                BorderLayout.SOUTH)
          }
      rootPane.registerKeyboardAction({ dispose() }, KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_IN_FOCUSED_WINDOW)
      addWindowListener(object : WindowAdapter() {
        override fun windowClosed(e: WindowEvent) {
          timer.stop()
          receiver?.stopPairing()
        }
      })
      receiver?.pair()
      refresh()
      setLocationRelativeTo(null)
      timer.start()
    }

    private fun refresh() {
      val now = receiver?.pairing?.value
      val devices = receiver?.connected ?: 0
      if (now to devices == shown) return
      shown = now to devices
      show(now, devices)
    }

    private fun show(now: Pairing?, devices: Int) {
      val matching = now as? Pairing.Matching
      heading.text =
          when (now) {
            null -> "Can't connect right now"
            is Pairing.Matching -> "Is it the same number?"
            is Pairing.Allowed -> if (now.done) "${now.name} is connected" else "One more press"
            else -> "Connect a headset or phone"
          }
      text.text =
          when (now) {
            null -> "Another program is using the port this needs (${HouseDiscord.PORT}). Close it and try again."
            is Pairing.Matching -> "${now.name} wants to connect. Say yes only if it shows this number too."
            is Pairing.Allowed ->
                if (now.done) "What you play there from Plex and StormAmp shows on this PC's Discord, and friends who reach this PC are " +
                    "passed on to rooms it hosts.\n\nShow on Discord can be switched off there again: rooms still work."
                else "On ${now.name}, press Show on Discord once more to say the number is the same."
            else ->
                "1.  On the headset or phone, open ${TestBuild.appName}.\n" +
                    "2.  Go to Settings and switch on Show on Discord.\n\n" +
                    "A number then shows here and there, to check it's yours. Both must be on the same home network."
          }
      code.text = matching?.code ?: (now as? Pairing.Allowed)?.takeIf { !it.done }?.code ?: ""
      codeSpace.isVisible = code.text.isNotEmpty()
      yes.isVisible = matching != null
      no.isVisible = matching != null
      done.isVisible = matching == null
      forget.isVisible = matching == null && now !is Pairing.Allowed && devices > 0
      // As tall as the words need at this width.
      heading.preferredSize = null
      heading.preferredSize = Dimension(WIDE, heading.preferredSize.height)
      text.preferredSize = null
      text.setSize(WIDE, Short.MAX_VALUE.toInt())
      text.preferredSize = Dimension(WIDE, text.preferredSize.height)
      pack()
    }
  }

  /** A button as in the setup: gold for the one that goes on. */
  private class Choice(label: String, main: Boolean = false, press: () -> Unit) : JButton(label) {
    private val plain = if (main) GOLD else RAISED

    init {
      setUI(BasicButtonUI())
      font = Font(FACE, Font.BOLD, 14)
      foreground = if (main) BACKGROUND else Color.WHITE
      isContentAreaFilled = false
      isFocusPainted = false
      isOpaque = false
      cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
      border = BorderFactory.createEmptyBorder(9, 28, 10, 18) // (the first 10 are the space between two)
      addActionListener { press() }
    }

    override fun paintComponent(g: Graphics) {
      (g.create() as Graphics2D).apply {
        setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        color = if (model.isPressed) plain.darker() else if (model.isRollover) plain.brighter() else plain
        fillRoundRect(10, 0, width - 10, height, 12, 12)
        if (isFocusOwner) {
          color = MUTED
          drawRoundRect(11, 1, width - 13, height - 3, 11, 11)
        }
        dispose()
      }
      super.paintComponent(g)
    }
  }
}

private const val WIDE = 420
private val FACE = if (PcSystem.current === WindowsSystem) "Segoe UI" else Font.SANS_SERIF
private val BACKGROUND = Color(0x1A, 0x14, 0x10)
private val RAISED = Color(0x3A, 0x30, 0x28)
private val GOLD = Color(0xF2, 0xC1, 0x4E)
private val TEXT = Color(0xE4, 0xDC, 0xD2)
private val MUTED = Color(0xB8, 0xAA, 0x98)
