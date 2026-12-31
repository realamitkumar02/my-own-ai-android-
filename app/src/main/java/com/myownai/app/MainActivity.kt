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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

private const val API_URL =
    "https://discover-rambling-spotlight.ngrok-free.dev"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MyOwnAIApp()
        }
    }
}

suspend fun askPythonBrain(
    question: String,
    apiKey: String
): String = withContext(Dispatchers.IO) {

    val connection = URL("$API_URL/chat")
        .openConnection() as HttpURLConnection

    try {
        connection.requestMethod = "POST"
        connection.connectTimeout = 20000
        connection.readTimeout = 60000
        connection.doOutput = true

        connection.setRequestProperty(
            "Authorization",
            "Bearer $apiKey"
        )

        connection.setRequestProperty(
            "Content-Type",
            "application/json"
        )

        connection.setRequestProperty(
            "ngrok-skip-browser-warning",
            "true"
        )

        val payload = JSONObject()
            .put("message", question)
            .toString()

        connection.outputStream.use {
            it.write(payload.toByteArray(Charsets.UTF_8))
        }

        val status = connection.responseCode

        val stream = if (status in 200..299) {
            connection.inputStream
        } else {
            connection.errorStream
        }

        val result = stream.bufferedReader().use {
            it.readText()
        }

        val json = JSONObject(result)

        if (status in 200..299) {
            json.optString("answer", "No answer received")
        } else {
            when (status) {
                401 -> "API Key गलत है।"
                400 -> "सवाल सही तरीके से नहीं भेजा गया।"
                500 -> "Python Brain में Error आया।"
                else -> "Server Error: $status"
            }
        }

    } finally {
        connection.disconnect()
    }
}

@Composable
fun MyOwnAIApp() {

    var message by remember { mutableStateOf("") }
    var apiKey by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }

    val chats = remember {
        mutableStateListOf<Pair<String, Boolean>>()
    }

    val scope = rememberCoroutineScope()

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
                "Connected to Python Brain",
                color = Color(0xFF00D9FF),
                fontSize = 13.sp
            )

            Spacer(Modifier.height(12.dp))

            OutlinedTextField(
                value = apiKey,
                onValueChange = { apiKey = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = {
                    Text("Enter API Key")
                },
                label = {
                    Text("Private API Key")
                },
                visualTransformation =
                    PasswordVisualTransformation(),
                singleLine = true
            )

            Spacer(Modifier.height(12.dp))

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement =
                    Arrangement.spacedBy(12.dp)
            ) {

                items(chats) { chat ->

                    Text(
                        chat.first,
                        color = Color.White,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                if (chat.second)
                                    Color(0xFF263344)
                                else
                                    Color(0xFF20232B),
                                RoundedCornerShape(12.dp)
                            )
                            .padding(14.dp)
                    )
                }
            }

            if (loading) {
                CircularProgressIndicator(
                    color = Color(0xFF00D9FF)
                )
                Spacer(Modifier.height(8.dp))
            }

            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {

                OutlinedTextField(
                    value = message,
                    onValueChange = { message = it },
                    modifier = Modifier.weight(1f),
                    placeholder = {
                        Text("Ask anything...")
                    },
                    singleLine = true
                )

                Spacer(Modifier.width(8.dp))

                Button(
                    enabled = !loading,
                    onClick = {

                        val question = message.trim()
                        val key = apiKey.trim()

                        if (question.isEmpty()) {
                            return@Button
                        }

                        if (key.isEmpty()) {
                            chats.add(
                                "पहले API Key डालें।" to false
                            )
                            return@Button
                        }

                        chats.add(question to true)
                        message = ""
                        loading = true

                        scope.launch {
                            try {
                                val answer =
                                    askPythonBrain(question, key)

                                chats.add(answer to false)

                            } catch (e: Exception) {

                                chats.add(
                                    "Connection Error: " +
                                    (e.message ?: "Unknown error")
                                    to false
                                )

                            } finally {
                                loading = false
                            }
                        }
                    }
                ) {
                    Text("Send")
                }
            }
        }
    }
}
