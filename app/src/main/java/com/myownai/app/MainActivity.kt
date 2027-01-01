package com.myownai.app

import android.os.Bundle
import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private const val API_URL =
    "https://discover-rambling-spotlight.ngrok-free.dev"

private const val PREFS = "my_own_ai_secure_prefs"
private const val KEY_ALIAS = "my_own_ai_api_key"
private const val KEY_DATA = "encrypted_api_key"

private val AppBg = Color(0xFF090B10)
private val PanelBg = Color(0xFF171B24)
private val UserBg = Color(0xFF26364D)
private val Accent = Color(0xFF6C9EFF)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MyOwnAIApp()
        }
    }
}

private fun getSecretKey(): SecretKey {
    val keyStore = KeyStore.getInstance("AndroidKeyStore")
    keyStore.load(null)

    val existing = keyStore.getKey(KEY_ALIAS, null)
    if (existing is SecretKey) return existing

    val generator = KeyGenerator.getInstance(
        KeyProperties.KEY_ALGORITHM_AES,
        "AndroidKeyStore"
    )

    generator.init(
        KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or
                KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(
                KeyProperties.ENCRYPTION_PADDING_NONE
            )
            .setRandomizedEncryptionRequired(true)
            .build()
    )

    return generator.generateKey()
}

private fun saveApiKey(context: Context, value: String) {
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.ENCRYPT_MODE, getSecretKey())

    val encrypted = cipher.doFinal(
        value.toByteArray(Charsets.UTF_8)
    )

    val combined = cipher.iv + encrypted

    context.getSharedPreferences(
        PREFS,
        Context.MODE_PRIVATE
    ).edit()
        .putString(
            KEY_DATA,
            Base64.encodeToString(combined, Base64.NO_WRAP)
        )
        .apply()
}

private fun loadApiKey(context: Context): String {
    return try {
        val stored = context.getSharedPreferences(
            PREFS,
            Context.MODE_PRIVATE
        ).getString(KEY_DATA, null) ?: return ""

        val combined = Base64.decode(stored, Base64.NO_WRAP)
        val iv = combined.copyOfRange(0, 12)
        val encrypted = combined.copyOfRange(12, combined.size)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")

        cipher.init(
            Cipher.DECRYPT_MODE,
            getSecretKey(),
            GCMParameterSpec(128, iv)
        )

        String(
            cipher.doFinal(encrypted),
            Charsets.UTF_8
        )
    } catch (e: Exception) {
        ""
    }
}

private fun deleteApiKey(context: Context) {
    context.getSharedPreferences(
        PREFS,
        Context.MODE_PRIVATE
    ).edit()
        .remove(KEY_DATA)
        .apply()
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
            "application/json; charset=utf-8"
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

        val json = JSONObject(result)

        if (status in 200..299) {
            json.optString("answer", "जवाब नहीं मिला।")
        } else {
            when (status) {
                401 -> "API Key गलत है।"
                500 -> "Python Brain में Error आया।"
                else -> "Server Error: $status"
            }
        }

    } catch (e: Exception) {
        "Connection Error: ${e.message}"
    } finally {
        connection.disconnect()
    }
}
@Composable
fun MyOwnAIApp() {

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var message by remember { mutableStateOf("") }
    var apiKey by remember {
        mutableStateOf(loadApiKey(context))
    }

    var loading by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var keyStatus by remember { mutableStateOf("") }

    val chats = remember {
        mutableStateListOf<Pair<String, Boolean>>()
    }

    fun sendMessage() {
        val question = message.trim()
        val key = apiKey.trim()

        if (question.isEmpty() || loading) return

        if (key.isEmpty()) {
            showSettings = true
            keyStatus = "पहले API Key सेव करें।"
            return
        }

        chats.add(question to true)
        message = ""
        loading = true

        scope.launch {
            val answer = askPythonBrain(question, key)
            chats.add(answer to false)
            loading = false
        }
    }

    LaunchedEffect(chats.size, loading) {
        if (chats.isNotEmpty()) {
            listState.animateScrollToItem(chats.lastIndex)
        }
    }

    MaterialTheme {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF090B10))
                .imePadding()
                .navigationBarsPadding()
        ) {

            // TOP BAR
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF171B24))
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "MY OWN AI",
                        color = Color.White,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Bold
                    )

                    Text(
                        "Personal AI Assistant",
                        color = Color.Gray,
                        fontSize = 12.sp
                    )
                }

                TextButton(
                    onClick = {
                        chats.clear()
                        message = ""
                    }
                ) {
                    Text("＋ New", color = Color(0xFF6C9EFF))
                }

                TextButton(
                    onClick = {
                        showSettings = true
                    }
                ) {
                    Text("⚙", color = Color.White, fontSize = 22.sp)
                }
            }

            // CHAT MESSAGES
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                itemsIndexed(chats) { index, chat ->

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement =
                            if (chat.second) Arrangement.End
                            else Arrangement.Start
                    ) {

                        Column(
                            modifier = Modifier
                                .widthIn(max = 310.dp)
                                .background(
                                    if (chat.second)
                                        Color(0xFF26364D)
                                    else
                                        Color(0xFF171B24),
                                    RoundedCornerShape(18.dp)
                                )
                                .padding(13.dp)
                        ) {

                            Text(
                                if (chat.second) "You" else "MY OWN AI",
                                color = Color(0xFF8DB5FF),
                                fontSize = 12.sp
                            )

                            Spacer(Modifier.height(6.dp))

                            Text(
                                chat.first,
                                color = Color.White,
                                fontSize = 15.sp,
                                lineHeight = 22.sp
                            )
                        }
                    }
                }

                if (loading) {
                    item {
                        Text(
                            "MY OWN AI जवाब तैयार कर रहा है...",
                            color = Color.LightGray
                        )
                    }
                }
            }

            // FIXED BOTTOM MESSAGE BOX
            Surface(
                color = Color(0xFF171B24),
                modifier = Modifier.fillMaxWidth(),
                shadowElevation = 8.dp
            ) {

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {

                    OutlinedTextField(
                        value = message,
                        onValueChange = { message = it },
                        placeholder = {
                            Text("Message MY OWN AI...")
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(25.dp),
                        maxLines = 4,
                        enabled = !loading,
                        keyboardOptions = KeyboardOptions(
                            imeAction = ImeAction.Send
                        ),
                        keyboardActions = KeyboardActions(
                            onSend = { sendMessage() }
                        ),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = Color(0xFF6C9EFF),
                            unfocusedBorderColor = Color.DarkGray,
                            cursorColor = Color(0xFF6C9EFF)
                        )
                    )

                    Spacer(Modifier.width(8.dp))

                    Button(
                        onClick = { sendMessage() },
                        enabled = !loading && message.isNotBlank(),
                        shape = CircleShape,
                        contentPadding = PaddingValues(0.dp),
                        modifier = Modifier.size(52.dp)
                    ) {
                        Text("➤", fontSize = 21.sp)
                    }
                }
            }
        }
    }

    // SETTINGS WINDOW
    if (showSettings) {
        AlertDialog(
            onDismissRequest = {
                showSettings = false
            },
            title = {
                Text("MY OWN AI Settings")
            },
            text = {
                Column {
                    OutlinedTextField(
                        value = apiKey,
                        onValueChange = {
                            apiKey = it
                            keyStatus = ""
                        },
                        label = {
                            Text("Private API Key")
                        },
                        visualTransformation =
                            PasswordVisualTransformation(),
                        singleLine = true
                    )

                    Spacer(Modifier.height(8.dp))

                    if (keyStatus.isNotEmpty()) {
                        Text(
                            keyStatus,
                            color = Color(0xFF4CAF50)
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (apiKey.isNotBlank()) {
                            saveApiKey(context, apiKey.trim())
                            apiKey = apiKey.trim()
                            keyStatus = "API Key Saved!"
                        } else {
                            keyStatus = "पहले API Key डालें।"
                        }
                    }
                ) {
                    Text("SAVE KEY")
                }
            },
            dismissButton = {
                Row {
                    TextButton(
                        onClick = {
                            deleteApiKey(context)
                            apiKey = ""
                            keyStatus = "API Key Deleted"
                        }
                    ) {
                        Text("DELETE")
                    }

                    TextButton(
                        onClick = {
                            showSettings = false
                        }
                    ) {
                        Text("CLOSE")
                    }
                }
            }
        )
    }
}
