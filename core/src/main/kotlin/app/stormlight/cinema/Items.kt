package app.stormlight.cinema

import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow

/**
 * How a kind of thing flies, lands and goes away. To add an item: a line in [Snack], a [Motion] in [of], a model in
 * [ItemModels] and a line in [Items.all].
 */
class Motion(
    /** How much the air slows it, for each metre a second. */
    val drag: Float,
    /** How much of the usual pull downwards it feels: light things full of air float. */
    val gravity: Float = 1f,
    /** How much of its speed comes back off a surface, and how much is left along it. */
    val bounce: Float = 0.25f,
    val slide: Float = 0.7f,
    /** What a hand's flick adds to its own speed. */
    val boost: Float = 1.25f,
    /** How many come at once, and how far apart they spread, against their speed. */
    val handful: Int = 1,
    val scatter: Float = 0f,
    /** The mark it leaves where it hits at [breaks] metres a second or more, and then it is gone. */
    val mark: Snack? = null,
    val breaks: Float = Float.MAX_VALUE,
    /** How big that mark is, against a tomato's. */
    val markSize: Float = 1f,
    /** Drops that fly off when it breaks. */
    val drops: Int = 0,
    /** How long it lies about, in seconds, and how many there may be. */
    val life: Float = 90f,
    val most: Int = 12,
    /** The fastest a mouse or a helped throw sends it, in metres a second. */
    val fastest: Float = 30f,
    /** Flies on its own wings. */
    val glides: Boolean = false,
    /** Sways from side to side as it falls. */
    val flutters: Boolean = false,
    /** Held the right way up and forwards, and comes to lie that way. Otherwise it turns up any way. */
    val posed: Boolean = false,
    /** A ball, which rolls along what it lies on. */
    val rolls: Boolean = false,
    /** Clothing, which hangs, folds and drapes, and cuffs on their chain: see [Cloth]. */
    val cloth: Boolean = false,
) {
  /** Whether a throw is given the speed to get to the film. */
  val reaches
    get() = !glides && !flutters

  companion object {
    private val all: Array<Motion> = Array(Snack.entries.size) { made(Snack.entries[it]) }

    fun of(kind: Snack): Motion = all[kind.ordinal]

    private fun made(kind: Snack): Motion =
        when (kind) {
          // (As they have always been.)
          Snack.Tomato -> Motion(0.02f, mark = Snack.Splat, breaks = 4.2f, most = Snacks.MAX_TOMATOES)
          Snack.Popcorn -> Motion(0.1f, bounce = 0.35f, boost = 1.1f, handful = 7, scatter = 0.12f, life = 120f, most = Snacks.MAX_POPCORN)
          Snack.FoamBall -> Motion(0.05f, bounce = 0.78f, slide = 0.94f, rolls = true)
          Snack.PaperPlane -> Motion(0.035f, bounce = 0.05f, slide = 0.5f, fastest = 12f, glides = true, posed = true)
          Snack.BeachBall -> Motion(0.15f, gravity = 0.22f, bounce = 0.62f, slide = 0.95f, most = 6, rolls = true)
          Snack.Duck -> Motion(0.04f, bounce = 0.42f, slide = 0.75f, posed = true)
          Snack.Cushion -> Motion(0.06f, bounce = 0.08f, slide = 0.45f, posed = true, most = 8)
          Snack.Pie -> Motion(0.03f, bounce = 0.05f, slide = 0.3f, mark = Snack.Cream, breaks = 2.6f, markSize = 2.8f, posed = true, most = 8)
          Snack.WaterBalloon -> Motion(0.03f, bounce = 0.4f, slide = 0.8f, mark = Snack.Wet, breaks = 2.4f, markSize = 1.5f, drops = 7)
          Snack.Confetti ->
              Motion(2.6f, bounce = 0f, slide = 0f, boost = 1.5f, handful = 14, scatter = 0.4f, life = 30f, most = 42, fastest = 11f, flutters = true)
          Snack.GlowStick -> Motion(0.03f, bounce = 0.45f, slide = 0.7f, life = 150f, posed = true)
          Snack.Cup -> Motion(0.09f, bounce = 0.3f, slide = 0.65f, posed = true)
          Snack.Bra -> Motion(0.06f, gravity = 0.8f, bounce = 0.04f, slide = 0.35f, cloth = true, most = 8)
          Snack.Panties -> Motion(0.07f, gravity = 0.55f, bounce = 0.02f, slide = 0.3f, cloth = true, most = 8)
          Snack.Dildo -> Motion(0.12f, bounce = 0.33f, slide = 0.57f, posed = true)
          Snack.PocketPussy -> Motion(0.16f, bounce = 0.19f, slide = 0.52f, posed = true)
          Snack.SuctionDildo -> Motion(0.12f, bounce = 0f)
          Snack.InflatableDoll -> Motion(0.24f, gravity = 0.67f, bounce = 0.66f, slide = 0.68f, posed = true, most = 4)
          Snack.CreamCan -> Motion(0.08f, bounce = 0.26f, posed = true)
          Snack.PinkCuffs -> Motion(0.05f, bounce = 0.15f, slide = 0.42f, cloth = true, most = 6)
          Snack.CreamPuff -> Motion(0.06f, mark = Snack.Cream, breaks = 0f, markSize = 0.38f, life = 1.8f, most = 24)
          Snack.Splat -> Motion(0f, life = 12f)
          Snack.Cream -> Motion(0f, life = 15f)
          Snack.Wet -> Motion(0f, life = 5f)
          Snack.Drop -> Motion(0.1f, bounce = 0f, life = 1.5f, most = 28)
          Snack.Basket, Snack.Tub -> Motion(0f)
        }
  }
}

/** Something to choose in the Items menu. [adult]: only while Hide NSFW is off, also what friends throw. */
class Item(val kind: Snack, val name: String, val about: String, val adult: Boolean = false)

/** What the Items menu offers, in its order. */
object Items {
  val all =
      listOf(
          Item(Snack.Tomato, "Tomato", "Splats"),
          Item(Snack.Popcorn, "Popcorn", "A handful"),
          Item(Snack.FoamBall, "Foam ball", "Bounces about"),
          Item(Snack.PaperPlane, "Paper plane", "Glides"),
          Item(Snack.BeachBall, "Beach ball", "Floats down"),
          Item(Snack.Duck, "Rubber duck", "Lands on its feet"),
          Item(Snack.Cushion, "Cushion", "Lands softly"),
          Item(Snack.Pie, "Cream pie", "Makes a mess"),
          Item(Snack.WaterBalloon, "Water balloon", "Bursts"),
          Item(Snack.Confetti, "Confetti", "Flutters down"),
          Item(Snack.GlowStick, "Glow stick", "Shines in the dark"),
          Item(Snack.Cup, "Empty cup", "Tumbles"),
          Item(Snack.Bra, "Bra", "Dangles and drapes", adult = true),
          Item(Snack.Panties, "Panties", "Drifts and drapes", adult = true),
          Item(Snack.Dildo, "Dildo", "Soft bounce", adult = true),
          Item(Snack.PocketPussy, "Pocket Pussy", "Short, soft bounce", adult = true),
          Item(Snack.SuctionDildo, "Suction-cup dildo", "Sticks where it lands", adult = true),
          Item(Snack.InflatableDoll, "Inflatable doll", "Tumbles and bounces", adult = true),
          Item(Snack.CreamCan, "Whipped cream can", "Hold trigger or mouse to spray", adult = true),
          Item(Snack.PinkCuffs, "Furry pink cuffs", "Linked by a swinging chain", adult = true),
      )

  private val kinds = all.map { it.kind }.toSet()

  /** Whether [kind] is something people hold and throw, rather than a mark, a drop or a bowl. */
  fun throwable(kind: Snack?) = kind in kinds

  private val sizes = HashMap<Snack, Float>()

  /** How far [kind] reaches from its middle, in metres: wider than it is thick, for a pie or a cushion. */
  fun reach(kind: Snack): Float =
      sizes.getOrPut(kind) {
        val at = SnackModels.of(kind).positions
        (at.indices step 3).maxOf { V3(at[it], at[it + 1], at[it + 2]).length() }
      }

  fun of(kind: Snack?): Item? = all.find { it.kind == kind }

  /** Whether [kind] is one that Hide NSFW hides. */
  fun adult(kind: Snack?) = of(kind)?.adult == true
}

/**
 * The Items menu, between the menus, which ask for things, and the picture, which puts them in a hand ([follow]). [saved]:
 * whether another one comes after each throw, as [save] kept it. [hides]: Hide NSFW is on.
 */
class ItemMenu(saved: String? = null, private val hides: () -> Boolean = { false }, private val save: (String) -> Unit = {}) {
  /** [again]: whatever was thrown last, into [hand]. */
  private class Ask(val kind: Snack?, val once: Boolean, val again: Boolean = false, val hand: Int? = null)

  private val asked = AtomicReference<Ask?>()

  private val _again = MutableStateFlow(saved != "once")
  /** Whether another of the same comes into the hand after each throw, until it is put away. */
  val again: StateFlow<Boolean> = _again.asStateFlow()

  private val _held = MutableStateFlow<Snack?>(null)
  /** What was chosen and is in a hand now, or about to be. */
  val held: StateFlow<Snack?> = _held.asStateFlow()

  private val _last = MutableStateFlow<Snack?>(null)
  /** What was chosen last, to get another of. */
  val last: StateFlow<Snack?> = _last.asStateFlow()

  /** A key asked for the picker: in the main menu, or over the player bar. Kept until that panel is there to open it. */
  private val menuAsks = Channel<Unit>(Channel.CONFLATED)
  private val barAsks = Channel<Unit>(Channel.CONFLATED)
  val askedInMenu = menuAsks.receiveAsFlow()
  val askedOnBar = barAsks.receiveAsFlow()

  /** Opens the picker, or closes it where it is open: over the player bar ([bar]), or in the main menu. */
  fun ask(bar: Boolean) {
    (if (bar) barAsks else menuAsks).trySend(Unit)
  }

  fun setAgain(on: Boolean) {
    _again.value = on
    save(if (on) "again" else "once")
  }

  /** Puts [kind] in the hand that chooses it. [once]: only one, whatever [again] says, as the keys for a tomato and popcorn do. */
  fun choose(kind: Snack, once: Boolean = false) {
    if (!Items.throwable(kind) || hides() && Items.adult(kind)) return
    if (!once) _last.value = kind
    asked.set(Ask(kind, once))
  }

  /** Brings what was thrown last, or else chosen last, into [hand], unless that holds something already. */
  fun reload(hand: Int) {
    asked.set(Ask(null, false, again = true, hand = hand))
  }

  /** Whatever was chosen is gone from the hand, unthrown. */
  fun putAway() {
    asked.set(Ask(null, true))
  }

  // ---- The rest is for the thread that draws the picture ----

  private var kind: Snack? = null
  private var once = false
  private var hand: Int? = null
  private var wait = 0f
  /** The next one is only another of the same: a hand that caught something meanwhile keeps that. */
  private var next = false
  /** The hand it is meant for: the one that chose it, and then keeps throwing. And how long that hasn't been seen. */
  private var home: Int? = null
  private var homeIsMouse = false
  private var unseen = 0f

  /** True while something is to come into a hand: a mouse holds one out for it. */
  val wanting: Boolean
    get() = asked.get()?.kind != null || (kind != null && hand == null)

  /** True while there is something to put away. */
  val busy: Boolean
    get() = kind != null || asked.get()?.kind != null

  /**
   * Once a frame, before [Snacks.step]. [chooser] is the hand that points at the menus: what is asked for goes there, and so
   * does each one after it, whichever hand points by then. A hand is often lost from sight as it throws, so the other one
   * gets it only once that has lasted. [on]: things can be thrown here now.
   */
  fun follow(snacks: Snacks, hands: List<Hand>, chooser: Int?, on: Boolean, seconds: Float) {
    val ask = asked.getAndSet(null)?.let { one ->
      if (!one.again) return@let one
      val kind = snacks.lastThrown?.takeIf(Items::throwable) ?: _last.value
      if (kind == null || hides() && Items.adult(kind) || one.hand?.let(snacks::holding) != null) null else Ask(kind, false, hand = one.hand)
    }
    if (!on) {
      if (kind != null || ask != null) stop(snacks)
      return
    }
    if (ask != null) {
      stop(snacks)
      kind = ask.kind
      once = ask.once
      next = false
      home = ask.hand ?: chooser
      homeIsMouse = hands.any { it.id == home && !it.solid }
      unseen = 0f
    }
    if (hides() && Items.adult(kind)) stop(snacks)
    val held = hand
    if (held != null && snacks.holding(held) == null) {
      // Thrown, or let go of. Something only put down isn't followed by another.
      val speed = snacks.lastThrow
      hand = null
      if (once || !_again.value || speed < REAL) kind = null
      else {
        wait = PAUSE
        next = true
      }
    }
    val wanted = kind
    if (wanted != null && hand == null) {
      wait -= seconds
      if (wait <= 0f) {
        val to = find(hands, chooser, seconds)
        if (to != null && next && snacks.holding(to.id) != null) wait = PAUSE
        else if (to != null) {
          snacks.give(wanted, to)
          hand = to.id
          home = to.id
          homeIsMouse = !to.solid
          wait = 0f
        }
      }
    }
    if (_held.value != kind) _held.value = kind
  }

  /** The hand it goes to: not one that holds on to something else. */
  private fun find(hands: List<Hand>, chooser: Int?, seconds: Float): Hand? {
    hands.find { it.id == home }?.let {
      unseen = 0f
      return it
    }
    val other = hands.find { it.id == chooser } ?: hands.firstOrNull() ?: return null
    unseen += seconds
    // (A headset put on or taken off swaps the mouse for hands.)
    val swapped = homeIsMouse == other.solid
    return other.takeIf { home == null || swapped || unseen > if (next) GONE else MISSING }
  }

  private fun stop(snacks: Snacks) {
    hand?.let(snacks::takeAway)
    kind = null
    hand = null
    wait = 0f
    _held.value = null
  }

  private companion object {
    /** The next one comes this long after a throw, in seconds. */
    const val PAUSE = 0.35f
    /** How long the other hand waits for the one that chose it, and for the one that threw the last, in seconds. */
    const val MISSING = 1f
    const val GONE = 20f
    /** Slower than this, in metres a second, it was put down rather than thrown. */
    const val REAL = 1.2f
  }
}
