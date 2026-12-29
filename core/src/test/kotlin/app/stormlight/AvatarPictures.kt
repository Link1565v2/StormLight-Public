package app.stormlight

import app.stormlight.cinema.Avatar
import app.stormlight.cinema.AvatarHand
import app.stormlight.cinema.AvatarModel
import app.stormlight.cinema.AvatarPart
import app.stormlight.cinema.AvatarPicture
import app.stormlight.cinema.HandPose
import app.stormlight.cinema.Surface
import app.stormlight.cinema.V3
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.random.Random
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Sheets of avatars to look at, made only when asked for: AVATAR_PICTURES is the folder they go in. */
class AvatarPictures {
  private val folder = System.getenv("AVATAR_PICTURES")

  private fun sheet(name: String, columns: Int, w: Int, h: Int, frame: AvatarPicture.Frame, cells: List<Triple<String, Avatar, Float>>, look: (Int) -> AvatarModel.Look = { AvatarModel.Look.Calm }, seated: Boolean = false) {
    val rows = (cells.size + columns - 1) / columns
    val image = BufferedImage(columns * w, rows * (h + 16), BufferedImage.TYPE_INT_RGB)
    val g = image.createGraphics()
    g.color = Color(0x3A4048)
    g.fillRect(0, 0, image.width, image.height)
    cells.withIndex().toList().parallelStream().map { (i, cell) ->
      Triple(i, cell.first, AvatarPicture.draw(AvatarPicture.figures(AvatarModel.of(cell.second), look(i), seated = seated), w, h, frame, cell.third))
    }.toList().forEach { (i, label, pixels) ->
      val one = BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB).also { it.setRGB(0, 0, w, h, pixels, 0, w) }
      g.drawImage(one, i % columns * w, i / columns * (h + 16), null)
      g.color = Color.WHITE
      g.drawString(label, i % columns * w + 4, i / columns * (h + 16) + h + 11)
    }
    ImageIO.write(image, "png", File(folder, "$name.png").also { it.parentFile.mkdirs() })
  }

  /** Each pose of a right hand from its back, its palm and its thumb's side. */
  private fun hands(name: String) {
    val open = FloatArray(15) { if (it == 0) 45f else 0f }
    val point = HandPose.Fist.copyOf().also { it[4] = 4f; it[5] = 6f }
    val pinch = floatArrayOf(30f, 52f, 30f, 2f, 46f, 52f, 0f, 24f, 30f, -4f, 18f, 24f, -10f, 14f, 20f)
    val thumb = HandPose.Fist.copyOf().also { it[0] = 72f; it[1] = -5f; it[2] = 0f }
    val peace = HandPose.Fist.copyOf().also { it[3] = 10f; it[4] = 2f; it[5] = 4f; it[6] = -8f; it[7] = 2f; it[8] = 4f }
    val poses = listOf("Rest" to HandPose.Rest, "Open" to open, "Fist" to HandPose.Fist, "Holding" to HandPose.Holding, "Point" to point, "Pinch" to pinch, "Thumb" to thumb, "Peace" to peace)
    val image = BufferedImage(poses.size * 170, 3 * 186, BufferedImage.TYPE_INT_RGB)
    val g = image.createGraphics()
    g.color = Color(0x3A4048)
    g.fillRect(0, 0, image.width, image.height)
    for ((i, pose) in poses.withIndex()) for ((row, back) in listOf(V3(0f, 0f, 1f), V3(0f, 0f, -1f), V3(1f, 0f, 0f)).withIndex()) {
      val hand = AvatarHand(true).also { it.pose(pose.second, Surface.Skin3) }
      val at = AvatarPicture.figure(hand, HandPose(true, V3(0f, -0.235f, 0f), V3(0f, 1f, 0f), back, pose.second), 2.6f)
      val pixels = AvatarPicture.draw(listOf(at), 170, 170, AvatarPicture.Frame.Half, tilt = 0f)
      g.drawImage(BufferedImage(170, 170, BufferedImage.TYPE_INT_ARGB).also { it.setRGB(0, 0, 170, 170, pixels, 0, 170) }, i * 170, row * 186, null)
      g.color = Color.WHITE
      g.drawString(pose.first, i * 170 + 4, row * 186 + 182)
    }
    ImageIO.write(image, "png", File(folder, "$name.png"))
  }

  @Test
  fun draws() {
    assumeTrue(folder != null)
    val base = Avatar.usual
    fun every(part: AvatarPart, from: Avatar = base, yaw: Float = 0f) = part.options.indices.map { Triple("${part.title}: ${part.options[it]}", from.with(part, it), yaw) }
    val p = AvatarPicture.Frame.Portrait
    sheet("hair", 8, 190, 190, p, listOf(-20f, 90f, 180f).flatMap { every(AvatarPart.Hair, yaw = it) })
    sheet("face", 8, 190, 190, p, every(AvatarPart.Face) + every(AvatarPart.Eyes) + every(AvatarPart.Brows) + every(AvatarPart.Nose, yaw = -30f) + every(AvatarPart.Mouth) + every(AvatarPart.Cheeks))
    sheet("beards", 7, 190, 190, p, every(AvatarPart.Beard) + every(AvatarPart.Beard, yaw = 60f))
    sheet("hats", 11, 170, 170, p, every(AvatarPart.Hat, yaw = -20f) + every(AvatarPart.Hat, yaw = 90f) + every(AvatarPart.Hat, base.with(AvatarPart.Hair, 9), 150f) + every(AvatarPart.Hat, base.with(AvatarPart.Hair, 6), -20f))
    sheet("glasses", 6, 190, 190, p, every(AvatarPart.Glasses) + every(AvatarPart.Glasses, yaw = 60f))
    sheet("tops", 7, 200, 330, AvatarPicture.Frame.Half, every(AvatarPart.Top, yaw = -15f) + every(AvatarPart.Top, yaw = 160f))
    sheet("builds", 5, 200, 420, AvatarPicture.Frame.Whole, every(AvatarPart.Build, yaw = -15f) + every(AvatarPart.Height, yaw = -15f))
    sheet("starters", 8, 170, 360, AvatarPicture.Frame.Whole, List(8) { Triple("Starter $it", Avatar.starter(it), -12f) })
    sheet("looks", 4, 220, 220, p, AvatarModel.Look.entries.map { Triple(it.name, base, 0f) } + AvatarModel.Look.entries.map { Triple(it.name, Avatar.starter(4).with(AvatarPart.Mouth, 5), 20f) }, { AvatarModel.Look.entries[it % 4] })
    hands("hands")
    sheet("skins", 8, 190, 270, AvatarPicture.Frame.Half, (10 until AvatarPart.Skin.options.size).flatMap { skin ->
      val one = base.with(AvatarPart.Skin, skin)
      listOf(Triple(AvatarPart.Skin.options[skin], one.with(AvatarPart.Cheeks, 3).with(AvatarPart.TopColour, 0), -15f), Triple("Closed eyes", one.with(AvatarPart.Eyes, 4).with(AvatarPart.Mouth, 5).with(AvatarPart.Beard, 1).with(AvatarPart.Hair, 0), 25f))
    })
    sheet("seated", 6, 200, 330, AvatarPicture.Frame.Whole, List(6) { Triple("Seated $it", Avatar.starter(it), 60f * it) }, seated = true)
    println("AVATARS " + listOf(0, 5, 6, 9, 13).map { h -> AvatarModel.of(base.with(AvatarPart.Hair, h).with(AvatarPart.Glasses, 1)).let { m -> "$h: head ${m.heads[0].vertexCount}/${m.heads[0].indices.size / 3}" } } +
        AvatarPart.Top.options.indices.map { h -> AvatarModel.of(base.with(AvatarPart.Top, h)).let { m -> "$h: top ${m.body.vertexCount}/${m.body.indices.size / 3} legs ${m.seated.vertexCount}" } } +
        AvatarHand(true).mesh.let { "hand ${it.vertexCount}/${it.indices.size / 3}" })
    println("AVATARS made in ${kotlin.system.measureTimeMillis { repeat(20) { AvatarModel(Avatar.random(Random(it))) } } / 20f} ms each")
    println("AVATARS SEEDS " + listOf(0, 4, 12, 21).map { Avatar.random(Random(it)).toString().take(400) }.joinToString("\n    AVATARS "))
    val worst = (0..15).map { h -> AvatarModel(base.with(AvatarPart.Hair, h)).let { "$h ${it.heads[0].indices.size / 3}>${it.farHead.indices.size / 3}" } }
    println("AVATARS far $worst body ${AvatarPart.Top.options.indices.map { AvatarModel(base.with(AvatarPart.Top, it)).farBody.indices.size / 3 }}")
    // As they are from the next rows: small, with the simpler model.
    val far = BufferedImage(8 * 150, 2 * 230, BufferedImage.TYPE_INT_RGB)
    for (i in 0 until 16) {
      val model = AvatarModel(Avatar.random(Random(i)))
      val near = i < 8
      val m = if (near) model else AvatarModel(Avatar.random(Random(i - 8)))
      val figures = listOf(
          app.stormlight.cinema.Figure("h", if (near) m.heads[0] else m.farHead, V3(0f, 0f, 0f), 0f, 0f),
          app.stormlight.cinema.Figure("b", if (near) m.body else m.farBody, V3(0f, -AvatarModel.SHOULDERS, -AvatarModel.BEHIND), 0f, 0f))
      far.setRGB(i % 8 * 150, i / 8 * 230, 150, 220, AvatarPicture.draw(figures, 150, 220, AvatarPicture.Frame.Half, 20f), 0, 150)
    }
    ImageIO.write(far, "png", File(folder, "far.png"))
    val random = Random(7)
    sheet("random", 8, 190, 270, AvatarPicture.Frame.Half, List(24) { Triple("$it", Avatar.random(random), (it % 5 - 2) * 18f) })
  }
}
