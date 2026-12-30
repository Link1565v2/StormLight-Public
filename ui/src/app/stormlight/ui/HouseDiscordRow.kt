package app.stormlight.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Forum
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import app.stormlight.AppModel
import app.stormlight.discord.DiscordStatus
import app.stormlight.discord.HouseSender
import app.stormlight.discord.HouseState
import app.stormlight.discord.PcDiscord

/** "Show on Discord" on a headset or phone, which goes through StormLight on a PC. */
fun houseDiscord(model: AppModel, status: DiscordStatus, sender: HouseSender) =
    PcSettings(
        discord =
            PcRow(
                "Show on Discord",
                Icons.Default.Forum,
                about = {
                  val on by status.on.collectAsState()
                  val incognito by model.incognito.collectAsState()
                  val state by sender.state.collectAsState()
                  when {
                    !on -> "Off: can show what you play from Plex and StormAmp, through StormLight on your PC"
                    else ->
                        when (val now = state) {
                          is HouseState.Matching ->
                              if (now.yes) "${now.code}: now say yes on your PC too" else "${now.code}: press here if your PC shows the same number"
                          HouseState.Lost -> "Your PC doesn't answer. StormLight must be running there, on this network"
                          is HouseState.Connected ->
                              if (incognito) "Connected to your PC. Nothing is shown while incognito is on"
                              else when (now.discord) {
                                PcDiscord.Connected -> "Connected through your PC. Never shows your own files"
                                PcDiscord.Waiting -> "Connected to your PC, waiting for Discord there"
                                PcDiscord.Refused -> "Connected to your PC, but Discord there said no"
                              }
                          else -> "Next, on your PC: Settings, Connect a headset or phone"
                        }
                  }
                },
                on = { status.on.collectAsState().value },
            ) {
              // While a number waits to be compared, pressing says it's the same. (It goes by itself if the PC gives up.)
              val now = sender.state.value
              if (status.on.value && now is HouseState.Matching && !now.yes) sender.matches() else status.set(!status.on.value)
            })
