package app.stormlight.desktop

import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Whether Windows Firewall lets headsets, phones and friends reach this StormLight. StormLight.exe looks and changes it
 * (Firewall.cs), as Windows lets only an administrator change it and asks the person first.
 */
internal class Firewall(private val run: (what: String) -> Int?) {
  enum class State {
    Unknown,
    /** Windows is asking the person, on the monitor. */
    Asking,
    On,
    Off,
    /** Windows was told to keep others out, which wins over everything. */
    Blocked,
    /** Asked, and the person said no. */
    Declined,
    Failed,
  }

  private val _state = MutableStateFlow(State.Unknown)
  val state: StateFlow<State> = _state.asStateFlow()

  /** How many times it was flipped: a look from before the last one is out of date. */
  private var flips = 0

  /** Looks again, for a change made elsewhere. */
  fun look() {
    val before = synchronized(this) { flips }
    thread(name = "firewall", isDaemon = true) {
      val found = answer(run("state"))
      synchronized(this) { if (flips == before && _state.value != State.Asking) _state.value = found }
    }
  }

  fun flip() {
    val on =
        synchronized(this) {
          if (_state.value == State.Asking) return
          flips++
          (_state.value != State.On).also { _state.value = State.Asking }
        }
    thread(name = "firewall", isDaemon = true) {
      val found = answer(run(if (on) "on" else "off"))
      synchronized(this) { _state.value = found }
    }
  }

  companion object {
    /** Null where there's nothing to offer: on Linux, or not started from StormLight.exe. */
    fun offered(): Firewall? {
      if (PcSystem.current !== WindowsSystem) return null
      val exe = System.getProperty("stormlight.exe")?.let(::File)?.takeIf { it.isFile } ?: return null
      return Firewall { what ->
        runCatching {
              val process = ProcessBuilder(exe.path, "--firewall", what).directory(exe.parentFile).start()
              // (the person may take their time to answer Windows)
              if (what != "state") process.waitFor() else if (process.waitFor(20, TimeUnit.SECONDS)) process.exitValue() else null
            }
            .getOrNull()
      }
    }

    /** Firewall.cs has the same numbers. */
    internal fun answer(code: Int?) =
        when (code) {
          0 -> State.On
          1 -> State.Off
          2 -> State.Blocked
          3 -> State.Declined
          else -> State.Failed
        }
  }
}
