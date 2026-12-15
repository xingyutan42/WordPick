package com.wordpick.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wordpick.app.vm.FeedViewModel

@Composable
fun StatsPanel(vm: FeedViewModel, foreground: Color, secondary: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        PanelCard {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("学习统计", color = foreground, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Text("今日答题 ${vm.todayAnswers}    正确率 ${(vm.todayAccuracy * 100).toInt()}%", color = secondary, fontSize = 13.sp)
                Text("今日新词 ${vm.todayNew}    今日复习 ${vm.todayReview}    今日熟练 ${vm.todayMastered}", color = secondary, fontSize = 13.sp)
                Text("累计熟练 ${vm.totalMastered}    连续学习 ${vm.studyStreakDays} 天    错题 ${vm.wrongBookEntries.size}", color = secondary, fontSize = 13.sp)
            }
        }
        PanelCard {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("词书掌握进度", color = foreground, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                vm.stats.forEach { stat ->
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text("${stat.name}    ${stat.mastered} / ${stat.total}", color = secondary, fontSize = 12.sp)
                        LinearProgressIndicator(
                            progress = { if (stat.total == 0) 0f else (stat.mastered.toFloat() / stat.total).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)),
                            color = AppColors.Teal,
                            trackColor = Color.White.copy(alpha = 0.10f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsPanel(vm: FeedViewModel, foreground: Color, secondary: Color) {
    var confirmReset by remember { mutableStateOf(false) }
    var resetTarget by remember(vm.bankId) { mutableStateOf(vm.bankId) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        PanelCard {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(13.dp)) {
                Text("练习设置", color = foreground, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Text("答对后自动下一题：${"%.1f".format(vm.autoNextDelayMs / 1000f)} 秒", color = secondary, fontSize = 12.sp)
                Slider(
                    value = vm.autoNextDelayMs.toFloat(),
                    onValueChange = { vm.updateAutoNextDelayMs(it.toLong()) },
                    valueRange = 500f..3000f,
                    steps = 24
                )
                PanelChoice("新词连续答对", listOf("2 次" to 2, "3 次" to 3), vm.masteryStreak, { vm.updateMasteryStreak(it) }, foreground, secondary)
                PanelChoice("错题回流间隔", (2..8).map { "$it 题" to it }, vm.reinsertionDistance, { vm.updateReinsertionDistance(it) }, foreground, secondary)
                PanelChoice("字体大小", listOf("0.85×" to 0.85f, "1.0×" to 1f, "1.15×" to 1.15f, "1.3×" to 1.3f, "1.45×" to 1.45f), vm.fontScale, { vm.updateFontScale(it) }, foreground, secondary)
                PanelChoice("主题", listOf("跟随系统" to "system", "浅色" to "light", "深色" to "dark"), vm.themeMode, { vm.updateThemeMode(it) }, foreground, secondary)
                PanelChoice("错题本自动移出", listOf("答对 1 次" to "once", "连续答对 2 次" to "streak", "仅手动" to "manual"), vm.wrongBookRemovalMode, { vm.updateWrongBookRemovalMode(it) }, foreground, secondary)
                PanelChoice("选择要重置的词书", vm.banks.map { it.name to it.id }, resetTarget, { resetTarget = it }, foreground, secondary)
                PanelAction("重置被选词书学习进度", foreground) { confirmReset = true }
            }
        }
    }
    if (confirmReset) {
        val targetName = vm.banks.firstOrNull { it.id == resetTarget }?.name ?: resetTarget
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("重置「$targetName」？") },
            text = { Text("这会清除该词书的答题和掌握进度，此操作不可撤销。") },
            confirmButton = {
                TextButton(onClick = { vm.resetBank(resetTarget); confirmReset = false }) { Text("重置") }
            },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("取消") } }
        )
    }
}

@Composable
private fun <T> PanelChoice(
    label: String,
    values: List<Pair<String, T>>,
    selected: T,
    onSelect: (T) -> Unit,
    foreground: Color,
    secondary: Color
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, color = secondary, fontSize = 12.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
            values.forEach { (title, value) ->
                val active = selected == value
                Text(
                    title,
                    modifier = Modifier.clip(RoundedCornerShape(30.dp))
                        .background(if (active) AppColors.Pink.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.05f))
                        .border(1.dp, if (active) AppColors.Pink.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.12f), RoundedCornerShape(30.dp))
                        .clickable { onSelect(value) }
                        .padding(horizontal = 9.dp, vertical = 8.dp),
                    color = if (active) AppColors.Pink else foreground,
                    fontSize = 10.sp
                )
            }
        }
    }
}

@Composable
private fun PanelAction(label: String, foreground: Color, onClick: () -> Unit) {
    Text(
        label,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick).padding(12.dp),
        color = foreground,
        fontSize = 12.sp
    )
}

@Composable
private fun PanelCard(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
            .background(Color.White.copy(alpha = 0.055f))
            .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(18.dp))
    ) { content() }
}
