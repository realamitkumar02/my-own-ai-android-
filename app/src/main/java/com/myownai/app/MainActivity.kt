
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
        connection.useCaches = false

        connection.setRequestProperty(
            "Authorization",
            "Bearer $apiKey"
        )

        connection.setRequestProperty(
            "Content-Type",
            "application/json; charset=utf-8"
        )

        connection.setRequestProperty(
            "Accept",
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

        val result = stream?.bufferedReader()?.use {
            it.readText()
        } ?: ""

        if (!result.trimStart().startsWith("{")) {
            return@withContext "Server ने JSON के बजाय HTML भेजा। HTTP: $status. Colab और ngrok Server चेक करें।"
        }

        val json = try {
            JSONObject(result)
        } catch (e: Exception) {
            return@withContext "Server का जवाब समझ नहीं आया।"
        }

        if (status in 200..299) {
            json.optString(
                "answer",
                "जवाब नहीं मिला।"
            )
        } else {
            when (status) {
                401 -> "API Key गलत है।"
                400 -> "सवाल सही तरीके से नहीं भेजा गया।"
                500 -> "Python Brain में Error आया।"
                else -> json.optString(
                    "error",
                    "Server Error: $status"
                )
            }
        }

    } catch (e: Exception) {
        "Connection Error: ${e.message ?: "Network problem"}"
    } finally {
        connection.disconnect()
    }
}

@Composable
fun MyOwnAIApp() {

    var message by remember {
        mutableStateOf("")
    }

    var apiKey by remember {
        mutableStateOf("")
    }

    var loading by remember {
        mutableStateOf(false)
    }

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
                text = "MY OWN AI",
                color = Color(0xFFFF3046),
                fontSize = 26.sp
            )

            Text(
                text = "Connected to Python Brain",
                color = Color(0xFF4CAF50),
                fontSize = 13.sp
            )

            Spacer(
                modifier = Modifier.height(16.dp)
            )

            OutlinedTextField(
                value = apiKey,
                onValueChange = {
                    apiKey = it
                },
                label = {
                    Text("Private API Key")
                },
                placeholder = {
                    Text("Enter your API Key")
                },
                visualTransformation =
                    PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedBorderColor = Color(0xFFFF3046),
                    unfocusedBorderColor = Color.Gray,
                    focusedLabelColor = Color(0xFFFF3046),
                    unfocusedLabelColor = Color.LightGray
                )
            )

            Spacer(
                modifier = Modifier.height(12.dp)
            )

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement =
                    Arrangement.spacedBy(10.dp)
            ) {

                items(chats) { chat ->

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                if (chat.second) {
                                    Color(0xFF252A35)
                                } else {
                                    Color(0xFF171D25)
                                },
                                RoundedCornerShape(12.dp)
                            )
                            .padding(12.dp)
                    ) {

                        Text(
                            text = if (chat.second) {
                                "You"
                            } else {
                                "MY OWN AI"
                            },
                            color = if (chat.second) {
                                Color(0xFFFFB74D)
                            } else {
                                Color(0xFFFF3046)
                            },
                            fontSize = 12.sp
                        )

                        Spacer(
                            modifier = Modifier.height(5.dp)
                        )

                        Text(
                            text = chat.first,
                            color = Color.White,
                            fontSize = 15.sp
                        )
                    }
                }
            }

            if (loading) {

                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    color = Color(0xFFFF3046)
                )

                Spacer(
                    modifier = Modifier.height(8.dp)
                )
            }

            OutlinedTextField(
                value = message,
                onValueChange = {
                    message = it
                },
                placeholder = {
                    Text("Ask anything...")
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = !loading,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedBorderColor = Color(0xFFFF3046),
                    unfocusedBorderColor = Color.Gray
                )
            )

            Spacer(
                modifier = Modifier.height(8.dp)
            )

            Button(
                onClick = {

                    val question = message.trim()
                    val key = apiKey.trim()

                    if (
                        question.isNotEmpty() &&
                        key.isNotEmpty() &&
                        !loading
                    ) {

                        chats.add(question to true)

                        message = ""
                        loading = true

                        scope.launch {

                            val answer = askPythonBrain(
                                question,
                                key
                            )

                            chats.add(answer to false)
                            loading = false
                        }

                    } else if (key.isEmpty()) {

                        chats.add(
                            "पहले अपनी Private API Key डालें।" to false
                        )

                    } else if (question.isEmpty()) {

                        chats.add(
                            "कृपया अपना सवाल लिखें।" to false
                        )
                    }
                },
                enabled = !loading,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFFFF3046)
                )
            ) {

                Text(
                    text = if (loading) {
                        "Please wait..."
                    } else {
                        "SEND"
                    },
                    color = Color.White
                )
            }
        }
    }
}
