package app.stormlight

import app.stormlight.cinema.Avatar
import app.stormlight.cinema.AvatarColours
import app.stormlight.cinema.AvatarHand
import app.stormlight.cinema.AvatarModel
import app.stormlight.cinema.AvatarPart
import app.stormlight.cinema.FistShape
import app.stormlight.cinema.HandPose
import app.stormlight.cinema.MyAvatar
import app.stormlight.cinema.Surface
import app.stormlight.cinema.V3
import app.stormlight.party.Wire
import java.io.File
import kotlin.math.abs
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AvatarTest {
  private fun message(avatar: ByteArray) = byteArrayOf(Wire.AVATAR.toByte()) + avatar

  @Test
  fun whatIsSentComesBackTheSame() {
    repeat(500) {
      val avatar = Avatar.random(Random(it))
      assertEquals(avatar, Avatar.read(avatar.bytes()))
      assertEquals(avatar, Avatar.read(avatar.key))
      assertTrue(Wire.wellFormed(message(avatar.bytes())))
    }
    assertTrue("small", Avatar.usual.bytes().size < 32)
  }

  @Test
  fun anotherVersionsAvatarIsReadAsFarAsItCanBe() {
    val mine = Avatar.random(Random(3)).with(AvatarPart.Hair, 9)
    val bytes = mine.bytes()
    // A later version: a choice there isn't here, and three more parts.
    val later = (bytes + byteArrayOf(5, 6, 7)).also { it[0] = 2; it[1] = (bytes.size - 2 + 3).toByte(); it[2 + AvatarPart.Hair.ordinal] = -1 }
    assertTrue(Wire.wellFormed(message(later)))
    assertEquals(mine.with(AvatarPart.Hair, AvatarPart.Hair.usual), Avatar.read(later))
    // An earlier one, with only the first four.
    val earlier = Avatar.read(byteArrayOf(1, 4) + bytes.copyOfRange(2, 6))!!
    for (part in AvatarPart.all) assertEquals(if (part.ordinal < 4) mine[part] else part.usual, earlier[part])
  }

  @Test
  fun nonsenseIsNoAvatar() {
    val good = Avatar.usual.bytes()
    for (bad in listOf(byteArrayOf(), byteArrayOf(1), byteArrayOf(0) + good.drop(1), good.copyOf(good.size - 1), good + 0, byteArrayOf(1, 100) + ByteArray(100), byteArrayOf(1, -1))) {
      assertNull(bad.toList().toString(), Avatar.read(bad))
      assertFalse(bad.toList().toString(), Wire.wellFormed(message(bad)))
    }
    for (bad in listOf(null, "", "0", "zz", "01", "-1+2", "0".repeat(1000))) assertNull(bad, Avatar.read(bad))
    // Whatever numbers come, it can be made.
    val random = Random(5)
    repeat(300) {
      val avatar = Avatar.read(byteArrayOf(1, 30) + random.nextBytes(30))!!
      for (part in AvatarPart.all) assertTrue(avatar[part] in part.options.indices)
    }
    assertEquals(Avatar.usual, Avatar.usual.with(AvatarPart.Hat, 99).with(AvatarPart.Hat, -1))
  }

  @Test
  fun eachPersonHasTheirOwn() {
    val kept = HashMap<String, String>()
    var person = "Sam"
    val mine = object : Store {
      override fun get(key: String) = kept["$person/$key"]

      override fun set(key: String, value: String?) {
        if (value == null) kept.remove("$person/$key") else kept["$person/$key"] = value
      }
    }
    val avatar = MyAvatar(mine)
    assertNull(avatar.saved.value)
    val (sams, alexs) = List(2) { Avatar.random(Random(it)) }
    avatar.save(sams)
    person = "Alex"
    avatar.reload()
    assertNull(avatar.saved.value)
    avatar.save(alexs)
    person = "Sam"
    avatar.reload()
    assertEquals(sams, avatar.saved.value)
    // As after a restart.
    assertEquals(sams, MyAvatar(mine).saved.value)
    kept["Sam/avatar"] = "broken"
    assertNull(MyAvatar(mine).saved.value)
  }

  /** Lines, freckles and shadows show on every skin, and being made up at random is mostly to look like people do. */
  @Test
  fun everySkinHasItsOwnShades() {
    for ((choice, skin) in AvatarColours.skin.withIndex()) {
      val tone = AvatarColours.tone(choice)
      if (choice != AvatarColours.NATURAL - 1) for (drawn in listOf(tone.shade, tone.spots)) assertNotEquals(skin.second, skin.first, drawn)
      assertNotEquals(skin.second, skin.first, tone.ink)
      val avatar = Avatar.usual.with(AvatarPart.Skin, choice)
      assertEquals(avatar, Avatar.read(avatar.bytes()))
      assertEquals(skin.first, AvatarModel(avatar).skin)
    }
    val odd = List(1000) { Avatar.random(Random(it))[AvatarPart.Skin] }.count { it >= AvatarColours.NATURAL }
    assertTrue("$odd", odd in 90..220)
  }

  @Test
  fun peopleWithoutOneDontLookAlike() {
    val eight = List(8) { Avatar.starter(it) }
    assertEquals(8, eight.toSet().size)
    assertEquals(eight[0], Avatar.starter(8))
    assertNotEquals(Avatar.random(Random(1)), Avatar.random(Random(2)))
  }

  /** Every choice of every part, for what a Quest 2 must draw: eight people in a room, of whom one sees seven. */
  @Test
  fun everyChoiceMakesSoundMeshesOfAModestSize() {
    val all = AvatarPart.all.filter { it.colours == null }.flatMap { part -> part.options.indices.map { Avatar.usual.with(part, it) } } +
        List(40) { Avatar.random(Random(it)) }
    for (avatar in all) {
      val model = AvatarModel(avatar).prepare()
      val hands = 2 * AvatarHand(true).mesh.indices.size / 3
      for (mesh in model.heads + listOf(model.body, model.farHead, model.farBody, model.standing, model.seated)) {
        assertTrue("$avatar", mesh.colors.isNotEmpty() && mesh.positions.all { it.isFinite() && abs(it) < 1.6f } && mesh.normals.all { it.isFinite() })
        assertTrue("$avatar", mesh.indices.all { it in 0 until mesh.vertexCount } && mesh.vertexCount < 65_536)
        assertTrue("$avatar", (0 until mesh.vertexCount).all { mesh.uvs[it * 2].toInt() in Surface.entries.indices })
      }
      fun size(vararg meshes: app.stormlight.cinema.Mesh3) = meshes.sumOf { it.indices.size / 3 } + hands
      val near = size(model.heads[0], model.body, model.standing)
      val far = size(model.farHead, model.farBody, model.standing)
      System.getenv("AVATAR_PICTURES")?.let { println("AVATARS SIZE $near $far") }
      assertTrue("$near triangles: $avatar", near < 15_000)
      assertTrue("$far of $near triangles from afar: $avatar", far < 11_000 && far < near)
      // Every look of a face fits where another did.
      assertTrue(model.standing.positions.filterIndexed { i, _ -> i % 3 == 1 }.min() in -AvatarModel.LEGS - 0.03f..-AvatarModel.LEGS + 0.03f)
    }
  }

  /** The most that anyone can add up to: every hair with every hat, and the heaviest of all that gets in the way of nothing else. */
  @Test
  fun theHeaviestAvatarIsStillModest() {
    fun size(mesh: app.stormlight.cinema.Mesh3) = mesh.indices.size / 3
    // (Meshes are filled up to a round size with corners that aren't drawn, so what is used is counted.)
    fun used(mesh: app.stormlight.cinema.Mesh3) = mesh.indices.indices.step(3).count { mesh.indices[it] != mesh.indices[it + 1] }
    val rest = listOf(AvatarPart.Cheeks, AvatarPart.Eyes, AvatarPart.Brows, AvatarPart.Nose, AvatarPart.Mouth, AvatarPart.Beard, AvatarPart.Glasses)
    val face = rest.fold(Avatar.usual) { made, part -> part.options.indices.map { made.with(part, it) }.maxBy { used(AvatarModel(it).heads[0]) } }
    val tops = AvatarPart.Top.options.indices.map { AvatarModel(face.with(AvatarPart.Top, it)) }
    val below = size(tops[0].standing) + 2 * size(AvatarHand(true).mesh)
    val heads = AvatarPart.Hair.options.indices.flatMap { hair -> AvatarPart.Hat.options.indices.map { AvatarModel(face.with(AvatarPart.Hair, hair).with(AvatarPart.Hat, it)) } }
    val near = heads.maxBy { size(it.heads[0]) }
    val far = heads.maxBy { size(it.farHead) }
    val most = size(near.heads[0]) + tops.maxOf { size(it.body) } + below
    val mostFar = size(far.farHead) + tops.maxOf { size(it.farBody) } + below
    if (System.getenv("AVATAR_PICTURES") != null) println("AVATARS MOST $most ${near.avatar}\nAVATARS MOSTFAR $mostFar ${far.avatar}")
    assertTrue("$most: ${near.avatar}", most < 15_000)
    assertTrue("$mostFar from afar: ${far.avatar}", mostFar < 11_000)
  }

  @Test
  fun thePicturesHaveTheRoomsColours() {
    val shader = listOf("../quest/src/shaders/theatreLighting.glsl", "quest/src/shaders/theatreLighting.glsl").map(::File).first { it.exists() }
    val text = shader.readText()
    val names = Regex("""vec4\(([\d.]+), ([\d.]+), ([\d.]+), [\d.]+\),?\s*// (\w+)""").findAll(text).associate { it.groupValues[4] to it.groupValues.subList(1, 4).map(String::toFloat) }
    for ((surface, colour) in AvatarColours.shown) {
      val shown = List(3) { (colour ushr (16 - it * 8) and 255) / 255f }
      val linear = names[surface.name] ?: error("$surface isn't in the palette")
      for (k in 0..2) {
        val there = linear[k].let { if (it <= 0.0031308f) it * 12.92f else 1.055f * Math.pow(it.toDouble(), 1 / 2.4).toFloat() - 0.055f }
        assertTrue("$surface: $shown is $linear", abs(there - shown[k]) < 0.02f || abs(linear[k] - shown[k]) < 0.01f)
      }
    }
    assertEquals(Surface.entries.size, Regex("""SURFACES = (\d+)""").find(text)!!.groupValues[1].toInt())
  }

  // ---- Hands ----

  /** A right hand held flat, pointing ahead with its back up, whose fingers bend down by [bend] degrees at the knuckles. */
  private fun joints(bend: Float, right: Boolean = true): FloatArray {
    val out = FloatArray(FistShape.JOINTS * FistShape.STRIDE)
    val mirror = if (right) 1f else -1f
    fun put(j: Int, p: V3) {
      out[j * FistShape.STRIDE] = p.x * mirror
      out[j * FistShape.STRIDE + 1] = p.y
      out[j * FistShape.STRIDE + 2] = p.z
      out[j * FistShape.STRIDE + 3] = 0.01f
    }
    put(0, V3(0f, 0f, 0.05f))
    put(1, V3(0f, 0f, 0f))
    for (k in 0..3) put(2 + k, V3(-0.03f - 0.02f * k, 0f, 0.02f + 0.02f * k))
    val a = Math.toRadians(bend.toDouble())
    val way = V3(0f, -kotlin.math.sin(a).toFloat(), kotlin.math.cos(a).toFloat())
    for (finger in 0..3) {
      val x = -0.03f + 0.02f * finger
      put(6 + finger * 5, V3(x, 0f, 0.03f))
      for (k in 0..3) put(7 + finger * 5 + k, V3(x, 0f, 0.09f) + way * (0.03f * k))
    }
    return out
  }

  @Test
  fun aBareHandsFingersAreFollowed() {
    for (right in listOf(true, false)) {
      val flat = HandPose.of(right, joints(0f, right))!!
      assertTrue("${flat.back.y}", flat.back.y > 0.99f && flat.forward.z > 0.99f)
      assertEquals(0f, flat.fingers[4], 2f)
      val bent = HandPose.of(right, joints(70f, right))!!
      for (finger in 1..4) assertEquals(70f, bent.fingers[finger * 3 + 1], 2f)
    }
    assertNull("nothing seen", HandPose.of(true, FloatArray(FistShape.JOINTS * FistShape.STRIDE)))
    assertNull(HandPose.of(true, FloatArray(FistShape.JOINTS * FistShape.STRIDE) { Float.NaN }))
    // OpenXR's own way, with z behind.
    val behind = joints(70f).also { for (j in 0 until FistShape.JOINTS) it[j * FistShape.STRIDE + 2] *= -1 }
    assertEquals(70f, HandPose.of(true, behind, ahead = -1f)!!.fingers[4], 2f)
  }

  @Test
  fun aHandTrackedInTheRoomIsPutInTheCinema() {
    val hand = HandPose(true, V3(0.2f, 1f, 0.4f), V3(0f, 0f, 1f), V3(0f, 1f, 0f))
    // In the room they look ahead; in the cinema their seat is elsewhere and turned to the right.
    val moved = hand.carried(
        HandPose.Eyes(V3(0f, 1.2f, 0f), V3(0f, 0f, 1f), V3(0f, 1f, 0f)), HandPose.Eyes(V3(5f, 3.2f, 7f), V3(1f, 0f, 0f), V3(0f, 1f, 0f)))
    assertEquals(0f, (moved.at - V3(5.4f, 3f, 6.8f)).length(), 1e-4f)
    assertEquals(1f, moved.forward.x, 1e-4f)
    assertEquals(1f, moved.back.y, 1e-4f)
  }

  @Test
  fun handsStayPossibleWhateverIsSaid() {
    val wild = HandPose.limited(FloatArray(HandPose.FINGERS) { if (it % 2 == 0) Float.NaN else 1e9f })
    assertTrue(wild.all { it in -40f..115f })
    val hand = AvatarHand(false)
    hand.pose(wild, Surface.Skin5)
    assertTrue(hand.mesh.positions.all { it.isFinite() && abs(it) < 0.25f })
    val version = hand.version
    hand.pose(wild, Surface.Skin5)
    assertEquals("nothing to send again", version, hand.version)
    hand.pose(HandPose.Fist, Surface.Skin5)
    assertNotEquals(version, hand.version)
  }

  @Test
  fun onlyWholeHandMessagesAreTaken() {
    fun hands(count: Int, bytes: Int) = byteArrayOf(Wire.HANDS.toByte(), count.toByte()) + ByteArray(bytes)
    val one = 1 + 6 + 6 + 15 + 1
    assertTrue(Wire.wellFormed(hands(1, one)))
    assertTrue(Wire.wellFormed(hands(2, one * 2)))
    for (bad in listOf(hands(0, 0), hands(1, one - 1), hands(2, one), hands(3, one * 3), hands(-1, one), byteArrayOf(Wire.HANDS.toByte()))) assertFalse(Wire.wellFormed(bad))
  }
}
