package com.example.roadsignai

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed class OnlineChatMessage {
    data class User(val text: String) : OnlineChatMessage()
    data class Bot(val text: String) : OnlineChatMessage()
}

@Composable
fun OnlineChatScreen(navController: NavController, isRussian: Boolean) {
    val strings = if (isRussian) StringsRu else StringsEn
    val context = LocalContext.current
    val speaker = remember { SignSpeaker(context) }
    val db = remember { AppDatabase.getDatabase(context) }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var inputText by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }

    val gptClient = remember {
        GigaChatClient(
            authKey = BuildConfig.GIGACHAT_AUTH_KEY,
            model = "GigaChat-3-Ultra"
        )
    }

    val labelsEn = remember {
        try { context.assets.open("labels.txt").bufferedReader().readLines().filter { it.isNotBlank() } }
        catch (e: Exception) { emptyList() }
    }
    val labelsRu = remember {
        try {
            val ru = context.assets.open("labels_ru.txt").bufferedReader().readLines().filter { it.isNotBlank() }
            if (ru.size == labelsEn.size) ru else labelsEn
        } catch (e: Exception) { labelsEn }
    }

    val dbMessages by db.chatMessageDao().getMessages("online")
        .collectAsStateWithLifecycle(initialValue = emptyList())

    val messages = remember(dbMessages) {
        dbMessages.map { entity ->
            if (entity.sender == "user") OnlineChatMessage.User(entity.text)
            else OnlineChatMessage.Bot(entity.text)
        }
    }

    LaunchedEffect(isRussian) { speaker.setLanguage(isRussian) }
    DisposableEffect(Unit) { onDispose { speaker.shutdown() } }

    LaunchedEffect(messages.size, isLoading) {
        val total = messages.size + if (isLoading) 1 else 0
        if (total > 0) listState.animateScrollToItem(total - 1)
    }

    fun localAnswer(question: String): String {
        val q = question.lowercase()
        val keywords = mapOf(
            "скорост" to listOf("forb_speed_over_"),
            "speed" to listOf("forb_speed_over_"),
            "пешеход" to listOf("warn_crosswalk", "info_crosswalk"),
            "crosswalk" to listOf("warn_crosswalk", "info_crosswalk"),
            "дети" to listOf("warn_children"),
            "children" to listOf("warn_children"),
            "парков" to listOf("forb_no_parking", "info_parking"),
            "parking" to listOf("forb_no_parking", "info_parking"),
            "обгон" to listOf("forb_overtake_"),
            "overtake" to listOf("forb_overtake_"),
            "стоп" to listOf("prio_stop"),
            "stop" to listOf("prio_stop"),
            "уступ" to listOf("prio_give_way"),
            "give way" to listOf("prio_give_way"),
            "главн" to listOf("prio_priority_road"),
            "priority" to listOf("prio_priority_road"),
            "кирпич" to listOf("forb_no_entry"),
            "въезд" to listOf("forb_no_entry"),
            "no entry" to listOf("forb_no_entry"),
            "велосипед" to listOf("mand_bike_lane", "warn_cyclists"),
            "bicycle" to listOf("mand_bike_lane", "warn_cyclists"),
            "светофор" to listOf("warn_traffic_light"),
            "traffic light" to listOf("warn_traffic_light"),
            "разворот" to listOf("forb_u_turn"),
            "u-turn" to listOf("forb_u_turn"),
            "поворот" to listOf("forb_turn_left", "forb_turn_right", "warn_left_curve", "warn_right_curve"),
            "turn" to listOf("forb_turn_left", "forb_turn_right", "warn_left_curve", "warn_right_curve")
        )

        val matchedPrefixes = keywords.entries.filter { q.contains(it.key) }.flatMap { it.value }.distinct()
        val matchedLabels = labelsEn.filter { label -> matchedPrefixes.any { label.startsWith(it) } }.take(5)

        if (matchedLabels.isEmpty()) {
            return if (isRussian)
                "Я работаю в офлайн-режиме (GigaChat API не подключён).\n" +
                        "Могу рассказать о знаках: скорость, пешеходный переход, дети, парковка, обгон, стоп, уступи дорогу, главная дорога, въезд запрещён, велосипед, светофор, разворот, поворот.\n" +
                        "Спросите, например: «Что значит ограничение скорости 50?»"
            else
                "I'm running in offline mode (GigaChat API is not configured).\n" +
                        "I can tell you about: speed limits, crosswalks, children, parking, overtaking, stop, give way, priority road, no entry, bicycle, traffic light, U-turn, turns.\n" +
                        "Ask e.g. «What does speed limit 50 mean?»"
        }

        val header = if (isRussian) "Офлайн-справка:" else "Offline reference:"
        val lines = matchedLabels.map { label ->
            val idx = labelsEn.indexOf(label)
            val name = if (isRussian) labelsRu.getOrElse(idx) { label } else label
            "• $name — ${signDescription(label, isRussian)}"
        }
        return "$header\n${lines.joinToString("\n")}"
    }

    fun sendMessage() {
        val q = inputText.trim()
        if (q.isEmpty() || isLoading) return

        inputText = ""
        isLoading = true

        scope.launch {
            db.chatMessageDao().insert(
                ChatMessageEntity(chatType = "online", sender = "user", text = q)
            )

            try {
                val answer = if (gptClient.isConfigured) {
                    val systemPrompt = if (isRussian)
                        "Ты — автомобильный помощник и эксперт по ПДД. Отвечай кратко, понятно и по делу на русском языке."
                    else
                        "You are a driving assistant and traffic rules expert. Answer briefly and clearly in English."

                    withContext(Dispatchers.IO) { gptClient.ask(systemPrompt, q) }
                } else {
                    withContext(Dispatchers.Default) { localAnswer(q) }
                }

                db.chatMessageDao().insert(
                    ChatMessageEntity(chatType = "online", sender = "bot", text = answer)
                )
                // Автоозвучка убрана — теперь по кнопке в пузыре
            } catch (e: Exception) {
                val err = if (isRussian) "Ошибка: ${e.message}" else "Error: ${e.message}"
                db.chatMessageDao().insert(
                    ChatMessageEntity(chatType = "online", sender = "bot", text = err)
                )
            } finally {
                isLoading = false
            }
        }
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = { navController.popBackStack() }) {
                Text(strings.btnBack, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
            }
            Text(
                strings.titleOnlineChat,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                modifier = Modifier.weight(1f).padding(start = 4.dp)
            )
            if (messages.isNotEmpty()) {
                TextButton(onClick = {
                    scope.launch { db.chatMessageDao().clearChat("online") }
                }) {
                    Text(
                        text = if (isRussian) "Очистить" else "Clear",
                        color = DromRed,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        HorizontalDivider(color = Color.DarkGray.copy(alpha = 0.5f))

        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(vertical = 12.dp)
        ) {
            if (messages.isEmpty() && !isLoading) {
                item {
                    Box(Modifier.fillMaxWidth().padding(top = 60.dp, start = 16.dp, end = 16.dp), contentAlignment = Alignment.Center) {
                        Text(
                            text = if (gptClient.isConfigured) strings.hintOnlineChat
                            else if (isRussian) "Онлайн-ИИ не подключён (нет API-ключа), но я работаю в офлайн-режиме."
                            else "Online AI is not configured, but I work offline.",
                            color = Color.LightGray,
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                }
            }

            items(messages) { msg ->
                when (msg) {
                    is OnlineChatMessage.User -> OnlineUserBubble(msg.text)
                    is OnlineChatMessage.Bot -> OnlineBotBubble(
                        text = msg.text,
                        onSpeak = { speaker.speak(msg.text.replace("\n", ". ")) },
                        isRussian = isRussian
                    )
                }
            }

            if (isLoading) {
                item {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
                        Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(16.dp)) {
                            Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(Modifier.size(18.dp), color = MaterialTheme.colorScheme.primary, strokeWidth = 2.dp)
                                Spacer(Modifier.width(10.dp))
                                Text(if (isRussian) "ИИ думает..." else "AI is thinking...", color = Color.White)
                            }
                        }
                    }
                }
            }
        }

        Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 4.dp) {
            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text(if (isRussian) "Задать вопрос ИИ..." else "Ask AI...") },
                    enabled = !isLoading,
                    maxLines = 3,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        cursorColor = DromRed,
                        focusedBorderColor = DromRed,
                        unfocusedBorderColor = Color.Gray
                    )
                )
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = { sendMessage() },
                    enabled = inputText.isNotBlank() && !isLoading,
                    colors = ButtonDefaults.buttonColors(containerColor = DromRed),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(if (isRussian) "Отправить" else "Send", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun OnlineUserBubble(text: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        Surface(color = DromRed.copy(alpha = 0.75f), shape = RoundedCornerShape(16.dp)) {
            Text(
                text,
                color = Color.White,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.widthIn(max = 280.dp).padding(horizontal = 14.dp, vertical = 10.dp)
            )
        }
    }
}

@Composable
private fun OnlineBotBubble(
    text: String,
    onSpeak: () -> Unit,
    isRussian: Boolean
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
        Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                Text(
                    text,
                    color = Color.White,
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(6.dp))
                TextButton(
                    onClick = onSpeak,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier.height(28.dp)
                ) {
                    Text(
                        text = if (isRussian) "🎤 Озвучить" else "🎤 Speak",
                        color = DromRed,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}