package com.wordpick.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wordpick.app.vm.ANSWER_CORRECT
import com.wordpick.app.vm.ANSWER_NONE
import com.wordpick.app.vm.ANSWER_WRONG
import com.wordpick.app.vm.FeedViewModel
import kotlinx.coroutines.delay

private val TabLabels = listOf("刷词", "错题本", "词库", "统计与设置")
private val TabMarks = listOf("答", "错", "书", "我")

@Composable
fun AppRoot(vm: FeedViewModel) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val dark = when (vm.themeMode) { "light" -> false; "dark" -> true; else -> isSystemInDarkTheme() }
    val background = if (dark) AppColors.Bg else Color(0xFFF5F6FA)
    val foreground = if (dark) AppColors.TextPrimary else Color(0xFF171821)
    val secondary = if (dark) AppColors.TextSecondary else Color(0xFF626575)

    MaterialTheme {
        Scaffold(
            containerColor = background,
            bottomBar = {
                NavigationBar(
                    containerColor = if (dark) AppColors.BgSoft else Color.White,
                    modifier = Modifier.navigationBarsPadding()
                ) {
                    TabLabels.forEachIndexed { index, label ->
                        NavigationBarItem(
                            selected = selectedTab == index,
                            onClick = { selectedTab = index },
                            icon = { Text(TabMarks[index], fontWeight = FontWeight.Bold) },
                            label = { Text(label) }
                        )
                    }
                }
            }
        ) { contentPadding ->
            Box(Modifier.fillMaxSize().padding(contentPadding)) {
                when {
                    vm.loading -> CenterMessage("正在加载词库…", secondary)
                    vm.error != null -> CenterMessage(vm.error ?: "加载失败", secondary)
                    selectedTab == 0 -> QuizFeed(vm, foreground, secondary)
                    selectedTab == 1 -> WrongBookScreen(vm, foreground, secondary) {
                        vm.startWrongBookReview()
                        selectedTab = 0
                    }
                    selectedTab == 2 -> WordbooksScreen(vm, foreground, secondary)
                    else -> StatsAndSettingsScreen(vm, foreground, secondary)
                }
            }
        }
    }
}

@Composable
private fun QuizFeed(vm: FeedViewModel, foreground: Color, secondary: Color) {
    var index by remember(vm.bankId, vm.sessionId) { mutableIntStateOf(0) }
    val card = vm.cards.getOrNull(index)

    LaunchedEffect(index, vm.cards.size, vm.sessionId) {
        vm.ensureCards(index + 3)
    }

    LaunchedEffect(card?.uid) {
        if (card != null && card.wordKey != "__done__") vm.onPageShown(index)
    }

    LaunchedEffect(card?.uid, card?.answerState, vm.autoNextDelayMs) {
        if (card?.answerState == ANSWER_CORRECT) {
            delay(vm.autoNextDelayMs.coerceAtLeast(0L))
            if (vm.cards.getOrNull(index)?.uid == card.uid) index++
        }
    }

    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("今日刷题", color = foreground, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text("${vm.banks.firstOrNull { it.id == vm.bankId }?.name ?: "当前词书"} · ${vm.todayNew} 个新词", color = secondary, fontSize = 12.sp)
            }
            Text("${index + 1} / ${vm.cards.size}", color = secondary, fontSize = 12.sp)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
            vm.banks.forEach { bank ->
                Pill(bank.name, bank.id == vm.bankId, foreground) { vm.switchBank(bank.id); index = 0 }
            }
        }
        if (card == null || card.wordKey == "__done__") {
            SurfaceCard {
                Column(Modifier.fillMaxWidth().padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("本轮已完成", color = foreground, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    Text("今日新词 ${vm.todayNew} · 复习 ${vm.todayReview} · 熟练 ${vm.todayMastered}", color = secondary, fontSize = 13.sp, textAlign = TextAlign.Center)
                }
            }
        } else {
            SurfaceCard {
                Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text("选择正确释义", color = AppColors.Pink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text(card.word, color = foreground, fontSize = (36 * vm.fontScale).sp, fontWeight = FontWeight.Bold)
                    card.options.forEachIndexed { optionIndex, option ->
                        val answered = card.answerState != ANSWER_NONE
                        val isAnswer = optionIndex == card.correctIndex
                        val isChosenWrong = optionIndex == card.chosen && card.answerState == ANSWER_WRONG
                        val optionWord = vm.cards.getOrNull(index)?.optionWords?.getOrNull(optionIndex)
                        val showEnglish = card.answerState == ANSWER_WRONG && optionIndex != card.correctIndex && !optionWord.isNullOrBlank()
                        QuizOption(
                            title = option,
                            suffix = if (showEnglish) optionWord.orEmpty() else null,
                            selected = isAnswer && answered,
                            wrong = isChosenWrong,
                            enabled = !answered,
                            foreground = foreground,
                            secondary = secondary,
                            fontScale = vm.fontScale
                        ) { vm.onQuizAnswer(index, optionIndex) }
                    }
                    if (card.answerState == ANSWER_CORRECT) {
                        Text("答对了", color = AppColors.Right, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Text("稍后自动进入下一题", color = secondary, fontSize = 12.sp)
                    } else if (card.answerState == ANSWER_WRONG) {
                        Text("正确释义：${card.translation}", color = foreground, fontSize = 14.sp)
                        PrimaryButton("下一题", foreground) {
                            vm.advanceAfterWrong(index)
                            index++
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun WrongBookScreen(vm: FeedViewModel, foreground: Color, secondary: Color, onReview: () -> Unit) {
    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState())
            .padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("独立错词本", color = foreground, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text("错词会保留在这里，可单独开始复习或移除。", color = secondary, fontSize = 13.sp)
        PrimaryButton("开始重刷错题", foreground, onReview)
        if (vm.wrongBookEntries.isEmpty()) {
            SurfaceCard { Text("错词本还是空的", color = secondary, modifier = Modifier.padding(20.dp)) }
        } else {
            vm.wrongBookEntries.forEach { entry ->
                SurfaceCard {
                    Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(entry.word, color = foreground, fontSize = (17 * vm.fontScale).sp, fontWeight = FontWeight.SemiBold)
                            Text(entry.translation, color = secondary, fontSize = (13 * vm.fontScale).sp)
                            Text("${entry.bankName} · 错 ${entry.wrong} 次", color = secondary, fontSize = 11.sp)
                        }
                        Text("移除", color = AppColors.Wrong, modifier = Modifier.clickable { vm.removeWrongBook(entry) }.padding(8.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun WordbooksScreen(vm: FeedViewModel, foreground: Color, secondary: Color) {
    val context = LocalContext.current
    var pasteText by remember { mutableStateOf("") }
    var bookName by remember { mutableStateOf("") }
    var importMessage by remember { mutableStateOf<String?>(null) }
    val documentPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { reader ->
                    pasteText = reader.readText()
                    vm.previewImport(pasteText)
                    importMessage = "已读取文件并生成预览"
                } ?: run { importMessage = "无法读取所选文件" }
            } catch (error: Exception) {
                importMessage = "读取失败：${error.localizedMessage ?: "未知错误"}"
            }
        }
    }

    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("词书与导入", color = foreground, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text("选择词书切换练习内容，也可以新建词书并导入多行词条。", color = secondary, fontSize = 13.sp)
        vm.banks.forEach { bank ->
            SurfaceCard {
                Row(Modifier.fillMaxWidth().clickable { vm.switchBank(bank.id) }.padding(15.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(bank.name, color = foreground, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Text("${bank.count} 个词条 · ${bank.desc}", color = secondary, fontSize = 12.sp)
                        val mastered = vm.masteredCountForBank(bank.id)
                        LinearProgressIndicator(
                            progress = { if (bank.count == 0) 0f else (mastered.toFloat() / bank.count).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth(),
                            color = AppColors.Teal
                        )
                        Text("已掌握 $mastered / ${bank.count}", color = secondary, fontSize = 11.sp)
                    }
                    Text(if (bank.id == vm.bankId) "使用中" else "切换", color = AppColors.Teal, fontSize = 12.sp)
                }
            }
        }
        SurfaceCard {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("新建 / 导入词书", color = foreground, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                InputField(bookName, { bookName = it }, "词书名称", foreground, secondary, singleLine = true)
                InputField(pasteText, { pasteText = it }, "每行一个词条：英文, 中文释义", foreground, secondary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryButton("创建词书", foreground) {
                        vm.addWordbook(bookName)
                        importMessage = "词书已创建"
                    }
                    SecondaryButton("打开 TXT / CSV", foreground) {
                        documentPicker.launch(arrayOf("text/plain", "text/csv", "text/comma-separated-values", "application/vnd.ms-excel"))
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PrimaryButton("预览导入", foreground) {
                        vm.previewImport(pasteText)
                        importMessage = "已更新导入预览"
                    }
                    PrimaryButton("确认导入当前词书", foreground) {
                        vm.confirmImport()
                        importMessage = "导入已提交"
                    }
                }
                if (importMessage != null) Text(importMessage.orEmpty(), color = secondary, fontSize = 12.sp)
                Text("导入目标：${vm.banks.firstOrNull { it.id == vm.bankId }?.name ?: "当前词书"}", color = secondary, fontSize = 12.sp)
                Text("预览：${vm.importPreview.size} 个词条", color = AppColors.Teal, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                vm.importPreview.forEachIndexed { previewIndex, item ->
                    Text("${item.word}  ·  ${if (item.matched) "已匹配" else "未查到释义，可补全或跳过"}", color = if (item.matched) foreground else AppColors.Wrong, fontSize = (12 * vm.fontScale).sp)
                    androidx.compose.material3.OutlinedTextField(
                        value = item.translation,
                        onValueChange = { vm.updateImportTranslation(previewIndex, it) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        placeholder = { Text("中文释义") }
                    )
                }
            }
        }
    }
}

@Composable
private fun StatsAndSettingsScreen(vm: FeedViewModel, foreground: Color, secondary: Color) {
    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("统计与设置", color = foreground, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        StatsPanel(vm, foreground, secondary)
        SettingsPanel(vm, foreground, secondary)
    }
}

@Composable
private fun QuizOption(
    title: String,
    suffix: String?,
    selected: Boolean,
    wrong: Boolean,
    enabled: Boolean,
    foreground: Color,
    secondary: Color,
    fontScale: Float,
    onClick: () -> Unit
) {
    val color = when {
        selected -> AppColors.Right
        wrong -> AppColors.Wrong
        else -> foreground
    }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
            .background(if (selected) AppColors.Right.copy(alpha = 0.12f) else if (wrong) AppColors.Wrong.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.04f))
            .border(1.dp, color.copy(alpha = if (selected || wrong) 0.55f else 0.12f), RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, modifier = Modifier.weight(1f), color = color, fontSize = (14 * fontScale).sp)
        if (!suffix.isNullOrBlank()) Text(suffix, color = secondary, fontSize = (11 * fontScale).sp)
    }
}

@Composable
private fun SurfaceCard(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
            .background(Color.White.copy(alpha = 0.055f))
            .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(18.dp))
    ) { content() }
}

@Composable
private fun Pill(text: String, active: Boolean, foreground: Color, onClick: () -> Unit) {
    Text(
        text,
        modifier = Modifier.clip(RoundedCornerShape(30.dp))
            .background(if (active) AppColors.Pink.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.05f))
            .border(1.dp, if (active) AppColors.Pink.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.12f), RoundedCornerShape(30.dp))
            .clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp),
        color = if (active) AppColors.Pink else foreground,
        fontSize = 12.sp
    )
}

@Composable
private fun PrimaryButton(label: String, foreground: Color, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(12.dp)).background(AppColors.Pink)
            .clickable(onClick = onClick).padding(horizontal = 15.dp, vertical = 11.dp),
        contentAlignment = Alignment.Center
    ) { Text(label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
}

@Composable
private fun SecondaryButton(label: String, foreground: Color, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.06f))
            .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick).padding(horizontal = 13.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) { Text(label, color = foreground, fontSize = 12.sp) }
}

@Composable
private fun InputField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    foreground: Color,
    secondary: Color,
    singleLine: Boolean = false
) {
    androidx.compose.material3.OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = { Text(placeholder, color = secondary, fontSize = 13.sp) },
        modifier = Modifier.fillMaxWidth(),
        singleLine = singleLine,
        minLines = if (singleLine) 1 else 4,
        textStyle = androidx.compose.ui.text.TextStyle(color = foreground, fontSize = 13.sp)
    )
}

@Composable
private fun CenterMessage(message: String, color: Color) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(message, color = color, modifier = Modifier.padding(24.dp), textAlign = TextAlign.Center)
    }
}
