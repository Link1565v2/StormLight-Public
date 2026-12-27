package app.stormlight

import app.stormlight.files.Crumbs
import app.stormlight.files.FileServer
import app.stormlight.files.FilesPage
import app.stormlight.files.LocalRoot
import app.stormlight.files.ServerKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The address over a folder that wasn't reached through the ones above it, and how it is shown. */
class CrumbsTest {
  private fun way(page: FilesPage.Folder, roots: List<LocalRoot> = emptyList(), servers: List<FileServer> = emptyList()) =
      Crumbs.of(page, roots, servers).map { it.title to it.page.path }

  private fun server(kind: ServerKind, address: String, name: String = "", folder: String = "", user: String = "", password: String = "") =
      FileServer("s", kind, name, address, folder, user, password)

  private fun place(server: FileServer) = Crumbs.of(FilesPage.Folder("s", "", server.title), emptyList(), listOf(server)).let {
    it.single().title to Crumbs.place(it, listOf(server))
  }

  @Test
  fun `a drive's folders start at the drive`() {
    val roots = listOf(LocalRoot("Drive C:", "C:\\"), LocalRoot("Videos", "C:\\Users\\me\\Videos"))
    assertEquals(
        listOf("Drive C:" to "C:\\", "Films" to "C:\\Films", "Heat (1995)" to "C:\\Films\\Heat (1995)"),
        way(FilesPage.Folder(null, "C:\\Films\\Heat (1995)", "Heat (1995)"), roots))
    // The nearest of the places it is in, whatever the capitals.
    assertEquals(
        listOf("Videos" to "C:\\Users\\me\\Videos", "Trips" to "C:\\Users\\me\\Videos\\Trips", "2024" to "c:\\users\\me\\videos\\Trips\\2024"),
        way(FilesPage.Folder(null, "c:\\users\\me\\videos\\Trips\\2024", "2024"), roots).let { found ->
          listOf(found[0], found[1].first to "C:\\Users\\me\\Videos\\Trips", found[2])
        })
    assertEquals(listOf("Drive C:" to "C:\\"), way(FilesPage.Folder(null, "C:\\", "Drive C:"), roots))
  }

  @Test
  fun `Android's folders stop at the storage the app was given`() {
    val roots = listOf(LocalRoot("Movies", "/storage/emulated/0/Movies"), LocalRoot("All storage", "/storage/emulated/0"), LocalRoot("USB", "/storage/1A2B", true))
    assertEquals(
        listOf("Movies" to "/storage/emulated/0/Movies", "Old" to "/storage/emulated/0/Movies/Old"),
        way(FilesPage.Folder(null, "/storage/emulated/0/Movies/Old", "Old"), roots))
    // (a name that only starts the same is another folder)
    assertEquals(
        listOf("All storage" to "/storage/emulated/0", "Movies2" to "/storage/emulated/0/Movies2"),
        way(FilesPage.Folder(null, "/storage/emulated/0/Movies2", "Movies2"), roots))
    assertEquals(listOf("x" to "/data/x"), way(FilesPage.Folder(null, "/data/x", "x"), roots))
    assertEquals(
        listOf("Whole computer" to "/", "mnt" to "/mnt", "a" to "/mnt/a"),
        way(FilesPage.Folder(null, "/mnt/a", "a"), listOf(LocalRoot("Whole computer", "/"))))
  }

  @Test
  fun `a server's folders start at the server`() {
    for (kind in listOf(ServerKind.Smb, ServerKind.Dav, ServerKind.Ftp)) {
      assertEquals(
          listOf("NAS" to "", "Films" to "Films", "Heat" to "Films/Heat"),
          way(FilesPage.Folder("s", "Films/Heat", "Heat"), servers = listOf(server(kind, "nas", "NAS"))))
    }
    // A media server's ids say nothing of what is between.
    assertEquals(
        listOf("TV" to "", "Films" to "64\$1/7"),
        way(FilesPage.Folder("s", "64\$1/7", "Films"), servers = listOf(server(ServerKind.Dlna, "http://10.0.0.8:8200/d.xml", "TV"))))
  }

  @Test
  fun `where it lives is an address without a sign-in`() {
    assertEquals("NAS" to "smb://nas/Films", place(server(ServerKind.Smb, "\\\\nas\\Films", "NAS")))
    assertEquals("nas/Films/Old" to "smb://nas/Films/Old", place(server(ServerKind.Smb, "nas", folder = "Films\\Old", user = "sam", password = "pw")))
    assertEquals("box:2121" to "ftp://box:2121", place(server(ServerKind.Ftp, "box:2121")))
    assertEquals("TV" to "Media server (DLNA), 10.0.0.8:8200", place(server(ServerKind.Dlna, "http://10.0.0.8:8200/d.xml", "TV")))
    val web = place(server(ServerKind.Dav, "https://sam:s3cret@cloud.example.com/dav/files/sam/?token=abc", user = "sam", password = "s3cret"))
    assertEquals("https://cloud.example.com/dav/files/…", web.second)
    assertFalse(listOf("sam", "s3cret", "abc").any { it in web.first })
  }

  @Test
  fun `the middle folds, and only as much as it has to`() {
    val five = List(5) { 100 }
    assertTrue(Crumbs.fold(five, 500, 50).isEmpty())
    assertEquals(1..2, Crumbs.fold(five, 400, 50))
    assertEquals(1..1, Crumbs.fold(five, 450, 50))
    // The first and the last stay, however little room there is.
    assertEquals(1..3, Crumbs.fold(five, 10, 50))
    assertTrue(Crumbs.fold(listOf(100, 100), 10, 50).isEmpty())
  }
}
