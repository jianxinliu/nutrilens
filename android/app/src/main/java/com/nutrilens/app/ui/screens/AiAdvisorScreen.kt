package com.nutrilens.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nutrilens.app.ai.AiChatState
import com.nutrilens.app.ai.AiMessage
import com.nutrilens.app.ui.theme.Bad
import com.nutrilens.app.ui.theme.CardBorder
import com.nutrilens.app.ui.theme.Muted
import com.nutrilens.app.ui.theme.Teal700

@Composable
fun AiAdvisorScreen(
    ai: AiChatState,
    configured: Boolean,
    providerLabel: String,
    title: String = "AI 健康顾问",
    onBack: () -> Unit,
    onSend: (String) -> Unit,
    onRetry: () -> Unit,
    onOpenSettings: () -> Unit,
    onClear: () -> Unit
) {
    var input by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(ai.messages.size, ai.loading) {
        val count = listState.layoutInfo.totalItemsCount
        if (count > 0) listState.animateScrollToItem(count - 1)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Filled.ArrowBack, contentDescription = "返回")
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                if (configured) Text("Provider：$providerLabel", fontSize = 11.sp, color = Muted)
            }
            if (ai.messages.isNotEmpty()) {
                TextButton(onClick = onClear) { Text("清空", fontSize = 12.sp) }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFFFFFBEB)),
            border = BorderStroke(1.dp, Color(0xFFFDE68A))
        ) {
            Text(
                "AI 生成内容仅供参考，不能替代医生或注册营养师。所有观点应有权威出处，请核对「参考来源」；如信息不足，请咨询专业人员。",
                fontSize = 11.sp,
                color = Color(0xFF92400E),
                modifier = Modifier.padding(10.dp)
            )
        }

        if (!configured) {
            Column(
                modifier = Modifier.fillMaxSize().padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text("尚未配置 AI Provider", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Spacer(Modifier.height(8.dp))
                Text(
                    "去「设置」选择 OpenAI / DeepSeek / 通义千问 / Kimi 或自定义 OpenAI 兼容服务，并填写 API Key 与模型后即可使用。",
                    fontSize = 13.sp,
                    color = Muted
                )
                Spacer(Modifier.height(16.dp))
                Button(onClick = onOpenSettings) { Text("去设置") }
            }
            return@Column
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            state = listState,
            contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(ai.messages) { msg ->
                MessageBubble(msg)
            }
            if (ai.loading) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.width(18.dp).height(18.dp))
                        Spacer(Modifier.width(10.dp))
                        Text("正在查阅资料并生成解读…", fontSize = 13.sp, color = Muted)
                    }
                }
            }
            ai.error?.let { err ->
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFFEF2F2)),
                        border = BorderStroke(1.dp, Color(0xFFFCA5A5))
                    ) {
                        Column(Modifier.padding(12.dp)) {
                            Text(err, fontSize = 13.sp, color = Bad)
                            Spacer(Modifier.height(6.dp))
                            TextButton(onClick = onRetry, enabled = !ai.loading) { Text("重试") }
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(10.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                placeholder = { Text("继续追问…") },
                modifier = Modifier.weight(1f),
                maxLines = 4
            )
            Spacer(Modifier.width(8.dp))
            IconButton(
                onClick = {
                    val q = input.trim()
                    if (q.isNotEmpty()) {
                        input = ""
                        onSend(q)
                    }
                },
                enabled = !ai.loading && input.isNotBlank()
            ) {
                Icon(Icons.Filled.Send, contentDescription = "发送", tint = Teal700)
            }
        }
    }
}

@Composable
private fun MessageBubble(msg: AiMessage) {
    val isUser = msg.role == "user"
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(if (isUser) 0.86f else 0.96f),
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (isUser) Teal700.copy(alpha = 0.10f) else Color.White
            ),
            border = if (isUser) null else BorderStroke(1.dp, CardBorder)
        ) {
            Column(Modifier.padding(12.dp)) {
                if (!isUser) {
                    Text("健康顾问", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Teal700)
                    Spacer(Modifier.height(4.dp))
                    SelectionContainer {
                        Text(msg.content, fontSize = 14.sp, lineHeight = 21.sp)
                    }
                } else {
                    Text(msg.content, fontSize = 14.sp, lineHeight = 21.sp)
                }
            }
        }
    }
}
