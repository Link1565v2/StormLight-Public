package app.stormlight.cinema

import app.stormlight.Store
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** What the person watching looks like to others in a room, kept in [mine] for each person apart. */
class MyAvatar(private val mine: Store) {
  private val _saved = MutableStateFlow(Avatar.read(mine.get(KEY)))

  /** Null until they make one: a room then gives them one of its own (see [Avatar.starter]). */
  val saved: StateFlow<Avatar?> = _saved.asStateFlow()

  fun save(avatar: Avatar) {
    mine.set(KEY, avatar.key)
    _saved.value = avatar
  }

  /** Someone else is watching. */
  internal fun reload() {
    _saved.value = Avatar.read(mine.get(KEY))
  }

  private companion object {
    const val KEY = "avatar"
  }
}
