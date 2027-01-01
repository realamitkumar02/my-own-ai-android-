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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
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
            "Authorization", "Bearer $apiKey"
        )
        connection.setRequestProperty(
            "Content-Type", "application/json; charset=utf-8"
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

    var message by remember { mutableStateOf("") }

    var apiKey by remember {
        mutableStateOf(loadApiKey(context))
    }

    var loading by remember { mutableStateOf(false) }

    var keyStatus by remember {
        mutableStateOf(
            if (apiKey.isNotEmpty()) "Saved API Key loaded" else ""
        )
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
                "MY OWN AI",
                color = Color(0xFFFF3046),
                fontSize = 26.sp
            )

            Text(
                "Connected to Python Brain",
                color = Color(0xFF4CAF50),
                fontSize = 13.sp
            )

            Spacer(Modifier.height(16.dp))

            OutlinedTextField(
                value = apiKey,
                onValueChange = {
                    apiKey = it
                    keyStatus = ""
                },
                label = { Text("Private API Key") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {

                Button(
                    onClick = {
                        val key = apiKey.trim()

                        if (key.isNotEmpty()) {
                            try {
                                saveApiKey(context, key)
                                apiKey = key
                                keyStatus = "API Key permanently saved!"
                            } catch (e: Exception) {
                                keyStatus = "Save failed: ${e.message}"
                            }
                        } else {
                            keyStatus = "पहले API Key डालें।"
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("SAVE KEY")
                }

                Button(
                    onClick = {
                        deleteApiKey(context)
                        apiKey = ""
                        keyStatus = "Saved API Key deleted."
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("DELETE KEY")
                }
            }

            if (keyStatus.isNotEmpty()) {
                Text(
                    keyStatus,
                    color = Color(0xFF4CAF50),
                    fontSize = 12.sp
                )
            }

            Spacer(Modifier.height(12.dp))

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(chats) { chat ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                if (chat.second)
                                    Color(0xFF252A35)
                                else
                                    Color(0xFF171D25),
                                RoundedCornerShape(12.dp)
                            )
                            .padding(12.dp)
                    ) {
                        Text(
                            if (chat.second) "You" else "MY OWN AI",
                            color = Color.White
                        )

                        Spacer(Modifier.height(5.dp))

                        Text(
                            chat.first,
                            color = Color.White,
                            fontSize = 15.sp
                        )
                    }
                }
            }

            if (loading) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
            }

            OutlinedTextField(
                value = message,
                onValueChange = { message = it },
                placeholder = { Text("Ask anything...") },
                modifier = Modifier.fillMaxWidth(),
                enabled = !loading
            )

            Spacer(Modifier.height(8.dp))

            Button(
                onClick = {
                    val question = message.trim()
                    val key = apiKey.trim()

                    if (question.isNotEmpty() &&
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
                    }
                },
                enabled = !loading,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    if (loading) "Please wait..." else "SEND"
                )
            }
        }
    }
}
