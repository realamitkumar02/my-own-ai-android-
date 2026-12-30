package com.myownai.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MyOwnAIApp() }
    }
}

@Composable
fun MyOwnAIApp() {
    var message by remember { mutableStateOf("") }
    val chats = remember { mutableStateListOf<Pair<String, Boolean>>() }

    MaterialTheme {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF090B10))
                .padding(16.dp)
        ) {
            Text(
                "MY OWN AI",
                color = Color(0xFFFF3046),
                fontSize = 26.sp
            )
            Text(
                "Your Personal AI Assistant",
                color = Color(0xFF00D9FF),
                fontSize = 13.sp
            )

            Spacer(Modifier.height(20.dp))

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(chats) { chat ->
                    Text(
                        chat.first,
                        color = Color.White,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                if (chat.second) Color(0xFF263344)
                                else Color(0xFF20232B),
                                RoundedCornerShape(12.dp)
                            )
                            .padding(14.dp)
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = message,
                    onValueChange = { message = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("Ask anything...") },
                    singleLine = true
                )

                Spacer(Modifier.width(8.dp))

                Button(onClick = {
                    if (message.isNotBlank()) {
                        chats.add(message to true)
                        chats.add(
                            "Python Brain connection will be added next."
                                to false
                        )
                        message = ""
                    }
                }) {
                    Text("Send")
                }
            }
        }
    }
}
