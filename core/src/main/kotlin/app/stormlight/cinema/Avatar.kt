package app.stormlight.cinema

import kotlin.random.Random

/** The tabs of the avatar editor. */
enum class AvatarGroup(val title: String) {
  Face("Face"),
  Eyes("Eyes"),
  Mouth("Nose and mouth"),
  Hair("Hair"),
  Extras("Glasses and hats"),
  Body("Body and clothes"),
}

/**
 * One thing to choose about an avatar. Friends are sent the number of each choice in this order, so parts and
 * [options] are only ever added at the end. [colours]: for a part that is a colour, each one's.
 */
enum class AvatarPart(
    val title: String,
    val group: AvatarGroup,
    val options: List<String>,
    val usual: Int = 0,
    val colours: List<Surface>? = null,
) {
  Skin("Skin", AvatarGroup.Face, AvatarColours.skin.map { it.second }, 2, AvatarColours.skin.map { it.first }),
  Face("Face shape", AvatarGroup.Face, listOf("Round", "Oval", "Square", "Heart", "Long", "Full"), 1),
  Cheeks("Cheeks", AvatarGroup.Face, listOf("Plain", "Rosy", "Freckles", "Both", "Beauty spot")),
  Eyes("Eyes", AvatarGroup.Eyes, listOf("Bright", "Dots", "Almond", "Sleepy", "Smiling", "Big", "Lashes", "Narrow"), 0),
  EyeColour("Eye colour", AvatarGroup.Eyes, AvatarColours.iris.map { it.second }, 0, AvatarColours.iris.map { it.first }),
  EyeGap("Set apart", AvatarGroup.Eyes, listOf("Closest", "Close", "Usual", "Wide", "Widest"), 2),
  Brows("Eyebrows", AvatarGroup.Eyes, listOf("Soft", "Arched", "Straight", "Thick", "Stern", "Worried", "None")),
  Nose("Nose", AvatarGroup.Mouth, listOf("Button", "Round", "Long", "Wide", "Pointed", "Tiny")),
  Mouth("Mouth", AvatarGroup.Mouth, listOf("Smile", "Grin", "Lopsided", "Straight", "Small", "Lips", "Open")),
  Beard("Facial hair", AvatarGroup.Hair, listOf("None", "Stubble", "Moustache", "Handlebar", "Goatee", "Short beard", "Full beard")),
  Hair(
      "Hair", AvatarGroup.Hair,
      listOf(
          "None", "Cropped", "Side part", "Swept up", "Spiky", "Curls", "Afro", "Fringe", "Bob", "Long", "Wavy", "Ponytail", "Bun", "Pigtails",
          "Braids", "Mohawk"), 2),
  HairColour("Hair colour", AvatarGroup.Hair, AvatarColours.hair.map { it.second }, 2, AvatarColours.hair.map { it.first }),
  Glasses("Glasses", AvatarGroup.Extras, listOf("None", "Round", "Square", "Half rim", "Sunglasses", "3D glasses")),
  GlassesColour("Glasses colour", AvatarGroup.Extras, AvatarColours.cloth.map { it.second }, 1, AvatarColours.cloth.map { it.first }),
  Hat(
      "Headwear", AvatarGroup.Extras,
      listOf("None", "Cap", "Beanie", "Sun hat", "Top hat", "Headband", "Headphones", "Headscarf", "Turban", "Crown", "Party hat")),
  HatColour("Headwear colour", AvatarGroup.Extras, AvatarColours.cloth.map { it.second }, 3, AvatarColours.cloth.map { it.first }),
  Height("Height", AvatarGroup.Body, listOf("Shortest", "Short", "Medium", "Tall", "Tallest"), 2),
  Build("Build", AvatarGroup.Body, listOf("Slim", "Light", "Medium", "Sturdy", "Broad"), 2),
  Top("Top", AvatarGroup.Body, listOf("T-shirt", "Hoodie", "Shirt", "Stripes", "Jacket", "Dress", "Dungarees")),
  TopColour("Top colour", AvatarGroup.Body, AvatarColours.cloth.map { it.second }, 9, AvatarColours.cloth.map { it.first }),
  LegColour("Trouser colour", AvatarGroup.Body, AvatarColours.cloth.map { it.second }, 12, AvatarColours.cloth.map { it.first });

  companion object {
    val all = entries.toList()
  }
}

/** The colours avatars come in, each a [Surface] of its own so that every version lights them as it does the rest. */
object AvatarColours {
  val skin =
      listOf(
          Surface.Skin1 to "Porcelain", Surface.Skin2 to "Fair", Surface.Skin3 to "Light", Surface.Skin4 to "Beige", Surface.Skin5 to "Tan",
          Surface.Skin6 to "Caramel", Surface.Skin7 to "Brown", Surface.Skin8 to "Chestnut", Surface.Skin9 to "Deep", Surface.Skin10 to "Ebony",
          // And for those who'd rather be an alien, a robot or a snowman.
          Surface.ClothRed to "Red", Surface.ClothOrange to "Orange", Surface.ClothYellow to "Yellow", Surface.ClothGreen to "Green",
          Surface.ClothTeal to "Teal", Surface.ClothSky to "Sky blue", Surface.ClothBlue to "Blue", Surface.ClothPurple to "Purple",
          Surface.ClothPink to "Pink", Surface.ClothWhite to "Snow white", Surface.ClothGrey to "Silver", Surface.ClothBlack to "Coal black")
  /** How many of [skin] are colours people come in, lightest first. */
  const val NATURAL = 10

  /** What is drawn on a skin in a shade of it: [shade] in the ears and under stubble, [spots] for freckles, [ink] for lines. */
  class Tone(val shade: Surface, val spots: Surface, val ink: Surface, val darkBlush: Boolean, val darkLips: Boolean)

  fun tone(choice: Int): Tone {
    if (choice < NATURAL)
        return Tone(
            skin[minOf(choice + 1, NATURAL - 1)].first, if (choice in 6..8) Surface.Skin10 else skin[minOf(choice + 3, NATURAL - 1)].first,
            if (choice >= 7) Surface.HairBlack else Surface.MouthInside, choice >= 6, choice >= 5)
    fun of(shade: Surface, spots: Surface, dark: Boolean, ink: Surface = if (dark) Surface.HairBlack else Surface.MouthInside) = Tone(shade, spots, ink, dark, dark)
    return when (skin[choice].first) {
      Surface.ClothRed -> of(Surface.LipDark, Surface.LipDark, true)
      Surface.ClothOrange -> of(Surface.HairGinger, Surface.HairAuburn, true)
      Surface.ClothYellow -> of(Surface.HairBlond, Surface.HairGinger, false)
      Surface.ClothGreen -> of(Surface.IrisGreen, Surface.ClothNavy, true)
      Surface.ClothTeal -> of(Surface.IrisGrey, Surface.ClothNavy, true)
      Surface.ClothSky -> of(Surface.IrisBlue, Surface.ClothBlue, false)
      Surface.ClothBlue -> of(Surface.ClothNavy, Surface.ClothNavy, true)
      Surface.ClothPurple -> of(Surface.ClothNavy, Surface.ClothNavy, true)
      Surface.ClothPink -> of(Surface.LipLight, Surface.LipLight, false)
      Surface.ClothWhite -> of(Surface.HairGrey, Surface.HairGrey, false)
      Surface.ClothGrey -> of(Surface.ClothBlack, Surface.ClothBlack, true)
      // Lines in black wouldn't show.
      else -> of(Surface.ClothGrey, Surface.ClothGrey, false, Surface.ClothGrey)
    }
  }

  val cloth =
      listOf(
          Surface.ClothWhite to "White", Surface.ClothBlack to "Black", Surface.ClothGrey to "Grey", Surface.ClothRed to "Red",
          Surface.ClothOrange to "Orange", Surface.ClothYellow to "Yellow", Surface.ClothGreen to "Green", Surface.ClothTeal to "Teal",
          Surface.ClothSky to "Sky blue", Surface.ClothBlue to "Blue", Surface.ClothPurple to "Purple", Surface.ClothPink to "Pink",
          Surface.ClothNavy to "Navy", Surface.ClothBrown to "Brown")
  val hair =
      listOf(
          Surface.HairBlack to "Black", Surface.HairDark to "Dark brown", Surface.HairBrown to "Brown", Surface.HairChestnut to "Chestnut",
          Surface.HairAuburn to "Auburn", Surface.HairGinger to "Ginger", Surface.HairBlond to "Blond", Surface.HairPale to "Pale blond",
          Surface.HairGrey to "Grey", Surface.HairWhite to "White", Surface.ClothPink to "Pink", Surface.ClothPurple to "Purple",
          Surface.ClothBlue to "Blue", Surface.ClothTeal to "Teal", Surface.ClothGreen to "Green")
  val iris =
      listOf(
          Surface.IrisBrown to "Brown", Surface.IrisHazel to "Hazel", Surface.IrisGreen to "Green", Surface.IrisBlue to "Blue",
          Surface.IrisGrey to "Grey")

  /** Each colour as people see it, as RRGGBB. The shaders' palette holds the same (a test compares them). */
  val shown: Map<Surface, Int> =
      mapOf(
          Surface.Skin1 to 0xF9DCC4, Surface.Skin2 to 0xF2C9A5, Surface.Skin3 to 0xE8B48A, Surface.Skin4 to 0xD99E70,
          Surface.Skin5 to 0xC58551, Surface.Skin6 to 0xA96A3C, Surface.Skin7 to 0x8B5230, Surface.Skin8 to 0x6E3F25,
          Surface.Skin9 to 0x52301E, Surface.Skin10 to 0x3B2318,
          Surface.HairBlack to 0x1B1818, Surface.HairDark to 0x3A241A, Surface.HairBrown to 0x5E3A22, Surface.HairChestnut to 0x86512A,
          Surface.HairAuburn to 0x8E3B1F, Surface.HairGinger to 0xC4622A, Surface.HairBlond to 0xD9AE62, Surface.HairPale to 0xF0DCA0,
          Surface.HairGrey to 0x9A9A9A, Surface.HairWhite to 0xEDEBE6,
          Surface.ClothWhite to 0xF0EEE8, Surface.ClothBlack to 0x25252A, Surface.ClothGrey to 0x83868C, Surface.ClothRed to 0xD23B3B,
          Surface.ClothOrange to 0xE8802F, Surface.ClothYellow to 0xF0C53A, Surface.ClothGreen to 0x3FA35A, Surface.ClothTeal to 0x2AA6A1,
          Surface.ClothSky to 0x57AEEA, Surface.ClothBlue to 0x3563C9, Surface.ClothPurple to 0x8450C4, Surface.ClothPink to 0xF07FB0,
          Surface.ClothNavy to 0x22335E, Surface.ClothBrown to 0x7A5236,
          Surface.IrisBrown to 0x5A3518, Surface.IrisHazel to 0x94682C, Surface.IrisGreen to 0x4B8A4C, Surface.IrisBlue to 0x3F7FC4,
          Surface.IrisGrey to 0x74848F,
          Surface.LipLight to 0xC95A58, Surface.LipDark to 0x7C3034, Surface.BlushLight to 0xEE9A8A, Surface.BlushDark to 0xA04A3C,
          Surface.MouthInside to 0x5A1A1E,
      )

  fun argb(surface: Surface): Int = (0xFF shl 24) or (shown[surface] ?: 0x808080)
}

/** What a person in a room looks like: a number for each [AvatarPart]. Never changes. */
class Avatar private constructor(private val chosen: IntArray) {
  operator fun get(part: AvatarPart): Int = chosen[part.ordinal]

  fun colour(part: AvatarPart): Surface = part.colours!![this[part]]

  /** The same with another choice for [part]. One there isn't changes nothing. */
  fun with(part: AvatarPart, choice: Int): Avatar =
      if (choice !in part.options.indices || choice == this[part]) this else Avatar(chosen.copyOf().also { it[part.ordinal] = choice })

  /** As it is sent and kept: the format, how many choices follow, and each in a byte. */
  fun bytes(): ByteArray = byteArrayOf(FORMAT.toByte(), chosen.size.toByte()) + ByteArray(chosen.size) { chosen[it].toByte() }

  /** The same as text, which also names its meshes. */
  val key: String by lazy { bytes().joinToString("") { "%02x".format(it) } }

  override fun equals(other: Any?) = other is Avatar && other.chosen.contentEquals(chosen)

  override fun hashCode() = chosen.contentHashCode()

  override fun toString() = AvatarPart.all.joinToString { "${it.title}: ${it.options[this[it]]}" }

  companion object {
    const val FORMAT = 1
    /** The longest description that is taken, with room for parts that later versions add. */
    const val MOST = 66

    val usual = Avatar(IntArray(AvatarPart.all.size) { AvatarPart.all[it].usual })

    private fun of(vararg choices: Pair<AvatarPart, Int>) = choices.fold(usual) { made, (part, choice) -> made.with(part, choice) }

    /**
     * Reads what [bytes] gave. Later versions may have more parts, which are left out, and more choices, which become the
     * usual one; parts an earlier version didn't have are the usual ones too. Null when it isn't an avatar at all.
     */
    fun read(bytes: ByteArray): Avatar? {
      if (bytes.size < 2 || bytes.size > MOST || bytes[0].toInt() < FORMAT || bytes[1].toInt() != bytes.size - 2) return null
      return Avatar(IntArray(AvatarPart.all.size) { i ->
        val part = AvatarPart.all[i]
        bytes.getOrNull(i + 2)?.let { it.toInt() and 0xFF }?.takeIf { it in part.options.indices } ?: part.usual
      })
    }

    /** Reads [key]. */
    fun read(text: String?): Avatar? {
      if (text == null || text.length % 2 != 0 || text.length > MOST * 2) return null
      return read(ByteArray(text.length / 2) { (text.substring(it * 2, it * 2 + 2).toIntOrNull(16) ?: return null).toByte() })
    }

    /** For someone who hasn't made one: one of eight, in the [colour] the room gave them, so that no two are alike. */
    fun starter(colour: Int): Avatar = starters[colour.mod(starters.size)]

    private val starters: List<Avatar> by lazy {
      fun one(skin: Int, face: Int, eyes: Int, iris: Int, brows: Int, nose: Int, mouth: Int, hair: Int, colour: Int, top: Int, shirt: Int, legs: Int) =
          of(
              AvatarPart.Skin to skin, AvatarPart.Face to face, AvatarPart.Eyes to eyes, AvatarPart.EyeColour to iris, AvatarPart.Brows to brows,
              AvatarPart.Nose to nose, AvatarPart.Mouth to mouth, AvatarPart.Hair to hair, AvatarPart.HairColour to colour,
              AvatarPart.Top to top, AvatarPart.TopColour to shirt, AvatarPart.LegColour to legs)
      listOf(
          one(2, 1, 0, 0, 0, 0, 0, 2, 2, 0, 9, 12), one(6, 0, 0, 0, 1, 1, 1, 5, 0, 1, 3, 1), one(1, 4, 2, 2, 0, 2, 0, 9, 5, 0, 6, 13),
          one(4, 5, 0, 1, 3, 3, 2, 1, 0, 2, 5, 12), one(8, 1, 6, 0, 1, 0, 0, 6, 0, 0, 10, 1), one(3, 3, 2, 0, 0, 5, 0, 8, 0, 3, 0, 9),
          one(0, 1, 0, 3, 0, 4, 0, 11, 6, 1, 7, 2), one(5, 2, 0, 1, 2, 1, 0, 3, 1, 4, 5, 12))
    }

    /** Anything goes with anything, though most people have no hat, glasses or beard, and hair is mostly a colour hair comes in. */
    fun random(random: Random = Random.Default): Avatar =
        Avatar(IntArray(AvatarPart.all.size) { i ->
          val part = AvatarPart.all[i]
          fun some(often: Float) = if (random.nextFloat() < often) random.nextInt(1, part.options.size) else 0
          when (part) {
            AvatarPart.Skin -> if (random.nextFloat() < 0.85f) random.nextInt(AvatarColours.NATURAL) else random.nextInt(AvatarColours.NATURAL, part.options.size)
            AvatarPart.Glasses -> some(0.3f)
            AvatarPart.Hat -> some(0.25f)
            AvatarPart.Beard -> some(0.22f)
            AvatarPart.Cheeks -> some(0.4f)
            AvatarPart.Hair -> some(0.95f)
            AvatarPart.HairColour -> random.nextInt(if (random.nextFloat() < 0.8f) 10 else part.options.size)
            AvatarPart.Brows -> random.nextInt(part.options.size - 1)
            else -> random.nextInt(part.options.size)
          }
        })
  }
}
