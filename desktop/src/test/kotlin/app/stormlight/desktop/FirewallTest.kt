package app.stormlight.desktop

import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import org.junit.Assert.assertEquals
import org.junit.Test

/** With a stand-in for StormLight.exe: the PC's own firewall is neither looked at nor changed. */
class FirewallTest {
  private fun until(what: String, test: () -> Boolean) {
    repeat(1000) {
      if (test()) return
      Thread.sleep(10)
    }
    throw AssertionError("never happened: $what")
  }

  @Test
  fun itAsksOnceAndSaysHowItWent() {
    val asked = CopyOnWriteArrayList<String>()
    val answer = CountDownLatch(1)
    var code = 2
    val firewall = Firewall { what ->
      asked += what
      if (what == "on") answer.await()
      code
    }
    firewall.look()
    until("blocked") { firewall.state.value == Firewall.State.Blocked }
    firewall.flip()
    assertEquals(Firewall.State.Asking, firewall.state.value)
    until("asked") { asked.size == 2 }
    firewall.flip() // Pressed again while Windows asks.
    firewall.look()
    until("looked") { asked.size == 3 }
    Thread.sleep(50)
    assertEquals(Firewall.State.Asking, firewall.state.value)
    code = 0
    answer.countDown()
    until("on") { firewall.state.value == Firewall.State.On }
    code = 1
    firewall.flip()
    until("off") { firewall.state.value == Firewall.State.Off }
    assertEquals(listOf("state", "on", "state", "off"), asked)
  }

  @Test
  fun aNoIsNotAnError() {
    assertEquals(Firewall.State.Declined, Firewall.answer(3))
    assertEquals(Firewall.State.Failed, Firewall.answer(null))
    assertEquals(Firewall.State.Failed, Firewall.answer(-1))
  }
}
