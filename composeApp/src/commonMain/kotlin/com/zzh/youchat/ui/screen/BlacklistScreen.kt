package com.zzh.youchat.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zzh.youchat.state.YouChatUiState
import com.zzh.youchat.ui.components.AppIcons
import com.zzh.youchat.ui.components.AvatarCircle
import com.zzh.youchat.ui.components.EmptyStateView
import com.zzh.youchat.ui.components.HairlineDivider
import com.zzh.youchat.ui.components.SectionCard
import com.zzh.youchat.ui.components.YouChatIconButton
import com.zzh.youchat.ui.components.YouChatSecondaryButton
import com.zzh.youchat.ui.components.YouChatTopBar
import com.zzh.youchat.ui.theme.YouChatTheme

@Composable
fun BlacklistScreen(
    state: YouChatUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onUnblock: (String) -> Unit
) {
    val colors = YouChatTheme.colors
    LaunchedEffect(Unit) { onRefresh() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
    ) {
        YouChatTopBar(
            title = "黑名单",
            subtitle = if (state.blacklist.isNotEmpty()) "${state.blacklist.size} 位用户" else null,
            onBack = onBack,
            actions = {
                YouChatIconButton(
                    icon = AppIcons.Refresh,
                    contentDescription = "刷新",
                    size = 34.dp,
                    iconSize = 18.dp,
                    containerColor = Color.Transparent,
                    contentColor = colors.textSecondary,
                    onClick = onRefresh
                )
            }
        )

        if (state.blacklist.isEmpty()) {
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth().navigationBarsPadding(),
                contentAlignment = Alignment.Center
            ) {
                EmptyStateView(
                    icon = AppIcons.Block,
                    title = "黑名单为空",
                    subtitle = "被拉黑的用户将无法向你发送消息或好友申请"
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth().navigationBarsPadding(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)
            ) {
                item(key = "blacklist_card") {
                    SectionCard {
                        state.blacklist.forEachIndexed { idx, item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AvatarCircle(
                                    name = item.displayName,
                                    size = 44.dp,
                                    avatarUrl = item.user?.avatarUrl
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.displayName,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = item.contactId,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                YouChatSecondaryButton(
                                    text = "移出",
                                    height = 34.dp,
                                    onClick = { onUnblock(item.contactId) }
                                )
                            }
                            if (idx < state.blacklist.lastIndex) {
                                HairlineDivider(startIndent = 70.dp)
                            }
                        }
                    }
                }
            }
        }
    }
}
