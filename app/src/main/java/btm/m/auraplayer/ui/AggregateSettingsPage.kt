// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import btm.m.auraplayer.AuraViewModel
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 设置 → 聚合页：自动收录开关、本地资料统计、一键导入与清空。 */
@Composable
internal fun AggregateSettingsPage(model: AuraViewModel, padding: PaddingValues) {
    val settings = model.settings.value
    val revision = model.aggregate.revision
    val data = remember(revision) { model.aggregate.snapshot() }
    var confirmClear by remember { mutableStateOf(false) }

    WheelLazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = padding,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "aggregate_stats") {
            Group(tr("aggregate_local_data", "聚合页本地数据")) {
                Preference(
                    title = tr("aggregate_local_favorites", "本地收藏"),
                    summary = "${data.favoriteSongs.size} ${tr("songs", "首")}",
                    onClick = {},
                )
                Preference(
                    title = tr("created_playlists", "自建歌单"),
                    summary = "${data.createdPlaylists.size} ${tr("aggregate_playlist_unit", "个")}",
                    onClick = {},
                )
                Preference(
                    title = tr("collected_playlists", "收藏歌单"),
                    summary = "${data.collectedPlaylists.size} ${tr("aggregate_playlist_unit", "个")}",
                    onClick = {},
                )
                Preference(
                    title = tr("saved_albums", "收藏专辑"),
                    summary = "${data.collectedAlbums.size} ${tr("aggregate_album_unit", "张")}",
                    onClick = {},
                )
            }
        }
        item(key = "aggregate_auto") {
            Group(tr("aggregate_auto_collect", "星标自动收录")) {
                SwitchPreference(
                    title = tr("aggregate_auto_songs", "点击歌曲星标时加入本地收藏"),
                    summary = tr("aggregate_auto_songs_summary", "无论音源是否支持官方收藏同步，点星标都会保存到聚合页"),
                    checked = settings.aggregateAutoCollectSongs,
                    onCheckedChange = { checked -> model.updateSettings { it.copy(aggregateAutoCollectSongs = checked) } },
                )
                SwitchPreference(
                    title = tr("aggregate_auto_playlists", "收藏歌单时加入收藏歌单"),
                    summary = tr("aggregate_auto_playlists_summary", "收藏的他人歌单本地保存，不跟随云端取消"),
                    checked = settings.aggregateAutoCollectPlaylists,
                    onCheckedChange = { checked -> model.updateSettings { it.copy(aggregateAutoCollectPlaylists = checked) } },
                )
                SwitchPreference(
                    title = tr("aggregate_auto_albums", "收藏专辑时加入收藏专辑"),
                    summary = tr("aggregate_auto_albums_summary", "专辑资料与已加载曲目本地保存，不跟随云端取消"),
                    checked = settings.aggregateAutoCollectAlbums,
                    onCheckedChange = { checked -> model.updateSettings { it.copy(aggregateAutoCollectAlbums = checked) } },
                )
            }
        }
        item(key = "aggregate_actions") {
            Group(tr("aggregate_import_and_clean", "导入与清理")) {
                Preference(
                    title = if (model.aggregateImportRunning) {
                        tr("aggregate_importing", "正在整理各音源收藏…")
                    } else {
                        tr("aggregate_import_from_favorites", "从收藏页一键导入")
                    },
                    summary = model.aggregateImportStatus.ifBlank {
                        tr("aggregate_import_summary", "把各音源的收藏歌曲、歌单、专辑合并到聚合页本地资料库")
                    },
                    enabled = !model.aggregateImportRunning,
                    onClick = { model.importFavoritesIntoAggregate() },
                )
                Preference(
                    title = tr("aggregate_clear_all", "清空聚合页本地数据"),
                    summary = tr("aggregate_clear_all_summary", "仅清除聚合页保存的歌曲、歌单与专辑，不影响收藏页和云端数据"),
                    onClick = { confirmClear = true },
                )
            }
        }
    }

    WindowDialog(confirmClear, title = tr("aggregate_clear_all", "清空聚合页本地数据"), onDismissRequest = { confirmClear = false }) {
        Text(
            tr("aggregate_clear_all_confirm", "将移除聚合页里的本地收藏、自建歌单、收藏歌单和收藏专辑。收藏页与云端数据不会受影响，确定继续吗？"),
            style = MiuixTheme.textStyles.body2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
        androidx.compose.foundation.layout.Row(
            Modifier.fillMaxWidth().padding(top = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            GlassDialogButton({ confirmClear = false }, Modifier.weight(1f)) { Text(tr("cancel", "取消")) }
            GlassDialogButton({
                model.aggregate.clearAll()
                confirmClear = false
            }, Modifier.weight(1f)) { Text(tr("aggregate_clear", "清空")) }
        }
    }
}
