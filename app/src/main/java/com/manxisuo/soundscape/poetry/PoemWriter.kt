package com.manxisuo.soundscape.poetry

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class SoundSummary(
    val tempo: String,
    val energy: String,
    val bass: String,
    val brightness: String,
    val pulse: String,
    val motion: String,
) {
    fun toPromptText(): String = """
        诗句步调参考：$tempo
        情绪张力参考：$energy
        意象重量感参考：$bass
        画面明暗参考：$brightness
        句式疏密参考：$pulse
        情绪走势参考：$motion
    """.trimIndent()
}

enum class PoemStyle(val label: String, val instruction: String) {
    FREE("自由诗", "写成凝练的现代自由诗，重视画面与节奏，不拘固定格律。"),
    QUATRAIN("绝句", "写成四句短诗，尽量有起承转合和韵脚；不必强行模拟平仄。"),
    REGULATED("律诗", "写成八句五言或七言的律诗，注意对仗与押韵；若难以兼顾，优先保持自然通顺。"),
    ZHIMEI("知音体", "写成知音式抒情短诗：情感浓烈、善用设问与转折，有故事感但避免标题党和矫情。"),
    MISTY("朦胧诗", "采用朦胧诗气质，以象征、跳跃联想和留白营造意境，不直接解释声音或情绪。"),
    SONG_CI("宋词", "写成有宋词婉转节奏的短章，可借用长短句和古典意象；不必套用具体词牌或强求严格词谱。"),
    CHU_CI("楚辞", "写成两至三句楚辞气质的短章，使用瑰丽想象、香草美人或自然意象，可适度使用“兮”，不要堆砌典故。"),
    ZEN("禅偈", "写成简短禅偈，以日常景物呈现静观与顿悟，不说教、不解释，语言清澈。"),
    SHAKESPEARE("莎士比亚风格", "写成带有莎士比亚戏剧诗气质的中文短诗：庄严、比喻鲜明，可有时间、命运、光与暗的张力；不引用原作。"),
    HAIKU("俳句", "写成三行中文俳句，尽量采用五、七、五字节奏，并融入一个季节或自然意象；不添加说明。"),
}

/** Stores the user's API key encrypted by a non-exportable Android Keystore key. */
class LlmSettings(context: Context) {
    private val prefs = context.getSharedPreferences("soundscape_llm", Context.MODE_PRIVATE)
    private val secretPrefs = context.getSharedPreferences("soundscape_secret", Context.MODE_PRIVATE)

    var baseUrl: String
        get() = prefs.getString(KEY_BASE_URL, DEFAULT_BASE_URL) ?: DEFAULT_BASE_URL
        set(value) { prefs.edit().putString(KEY_BASE_URL, value.trim().trimEnd('/')).apply() }

    var model: String
        get() = prefs.getString(KEY_MODEL, DEFAULT_MODEL) ?: DEFAULT_MODEL
        set(value) { prefs.edit().putString(KEY_MODEL, value.trim()).apply() }

    var poemStyle: PoemStyle
        get() = runCatching { PoemStyle.valueOf(prefs.getString(KEY_POEM_STYLE, PoemStyle.FREE.name) ?: PoemStyle.FREE.name) }
            .getOrDefault(PoemStyle.FREE)
        set(value) { prefs.edit().putString(KEY_POEM_STYLE, value.name).apply() }

    var minimumAudioLevel: Float
        get() = prefs.getFloat(KEY_MIN_AUDIO_LEVEL, DEFAULT_MIN_AUDIO_LEVEL).coerceIn(MIN_AUDIO_LEVEL_RANGE)
        set(value) { prefs.edit().putFloat(KEY_MIN_AUDIO_LEVEL, value.coerceIn(MIN_AUDIO_LEVEL_RANGE)).apply() }

    fun hasApiKey(): Boolean = !readApiKey().isNullOrBlank()

    fun saveApiKey(value: String) {
        val key = value.trim()
        if (key.isEmpty()) {
            secretPrefs.edit().remove(KEY_API_KEY).apply()
            return
        }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
        val encrypted = cipher.doFinal(key.toByteArray(Charsets.UTF_8))
        val packed = cipher.iv + encrypted
        secretPrefs.edit().putString(KEY_API_KEY, Base64.encodeToString(packed, Base64.NO_WRAP)).apply()
    }

    fun readApiKey(): String? = runCatching {
        val packed = Base64.decode(secretPrefs.getString(KEY_API_KEY, null), Base64.NO_WRAP)
        require(packed.size > GCM_IV_BYTES)
        val iv = packed.copyOfRange(0, GCM_IV_BYTES)
        val ciphertext = packed.copyOfRange(GCM_IV_BYTES, packed.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
        String(cipher.doFinal(ciphertext), Charsets.UTF_8)
    }.getOrNull()

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = java.security.KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE).run {
            init(
                KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setRandomizedEncryptionRequired(true)
                    .build(),
            )
            generateKey()
        }
    }

    companion object {
        const val DEFAULT_BASE_URL = "https://api.openai.com/v1"
        const val DEFAULT_MODEL = "gpt-4o-mini"
        const val DEFAULT_MIN_AUDIO_LEVEL = 0.003f
        val MIN_AUDIO_LEVEL_RANGE = 0.0001f..0.02f
        private const val KEY_BASE_URL = "base_url"
        private const val KEY_MODEL = "model"
        private const val KEY_POEM_STYLE = "poem_style"
        private const val KEY_MIN_AUDIO_LEVEL = "minimum_audio_level"
        private const val KEY_API_KEY = "api_key_gcm"
        private const val KEY_ALIAS = "soundscape_llm_api_key"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_IV_BYTES = 12
        private const val GCM_TAG_BITS = 128
    }
}

object PoemWriter {
    suspend fun write(
        baseUrl: String,
        apiKey: String,
        model: String,
        summary: SoundSummary,
        previousPoem: String,
        style: PoemStyle = PoemStyle.FREE,
    ): String = withContext(Dispatchers.IO) {
        require(baseUrl.startsWith("https://", ignoreCase = true)) { "接口地址必须使用 HTTPS" }
        require(model.isNotBlank()) { "请填写模型名称" }
        val endpoint = baseUrl.trim().trimEnd('/') + "/chat/completions"
        val instruction = """
            你是一位中文诗人。根据给出的抽象创作参数写诗：它们只用于控制诗句步调、情绪张力、意象轻重、画面明暗和句式疏密，不是诗歌的描写对象，也不要逐项翻译成声音意象。
            诗体：${style.label}。${style.instruction}
            题材请从人物与关系、日常生活、旅途、城市、动物、记忆、季节、天气、植物等非声音主题中自然选择，并在连续创作时更换题材和意象；不要每首都写自然风景。
            不要把声音、音乐、歌曲、耳朵、音符、声波、频率、节拍或旋律作为诗歌主体，也不要直接描写“正在聆听”。这些内容至多偶尔作为不抢主题的背景比喻。
            通用规则：只输出诗句，不超过 8 行、80 个汉字；语言具体、有画面感，避免解释分析。优先遵循所选诗体的行数与结构。
            上一段文字（仅用于避免重复题材、意象和措辞，不要求延续其主题）：${previousPoem.ifBlank { "无，这是开篇。" }}
            当前创作参数：
            ${summary.toPromptText()}
        """.trimIndent()
        val payload = JSONObject()
            .put("model", model)
            .put("temperature", 0.9)
            .put("max_tokens", 256)
            .put("stream", false)
            .put("messages", JSONArray()
                .put(JSONObject().put("role", "system").put("content", "按要求创作短诗，不输出其他内容。"))
                .put(JSONObject().put("role", "user").put("content", instruction)))
        // DeepSeek Flash defaults to thinking mode. For this short creative task,
        // disable it so the completion budget goes to the visible poem.
        if (model.startsWith("deepseek-", ignoreCase = true)) {
            payload.put("thinking", JSONObject().put("type", "disabled"))
        }

        val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 25_000
            doOutput = true
            setRequestProperty("Authorization", "Bearer $apiKey")
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
        }
        try {
            connection.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (status !in 200..299) {
                val detail = runCatching { JSONObject(body).optJSONObject("error")?.optString("message") }.getOrNull()
                throw IllegalStateException(detail?.takeIf { it.isNotBlank() } ?: "LLM 请求失败（HTTP $status）")
            }
            val response = JSONObject(body)
            response.optJSONObject("error")?.let { apiError ->
                val message = apiError.optString("message").takeIf { it.isNotBlank() }
                    ?: apiError.toString()
                throw IllegalStateException("模型接口错误：$message")
            }
            val choices = response.optJSONArray("choices")
                ?: throw IllegalStateException("模型返回缺少 choices 字段：${body.take(500)}")
            if (choices.length() == 0) {
                throw IllegalStateException("模型返回了空 choices：${body.take(500)}")
            }
            val choice = choices.optJSONObject(0)
                ?: throw IllegalStateException("模型返回的 choice 格式无效")
            val message = choice.optJSONObject("message")
            val text = message?.optString("content").orEmpty().trim()
            if (text.isBlank()) {
                val finishReason = choice.optString("finish_reason", "unknown")
                val reasoningContent = message?.optString("reasoning_content").orEmpty()
                val usage = response.optJSONObject("usage")
                val completionTokens = usage?.optInt("completion_tokens", -1) ?: -1
                val reasoningTokens = usage?.optJSONObject("completion_tokens_details")
                    ?.optInt("reasoning_tokens", -1) ?: -1
                val hint = when {
                    finishReason == "length" -> "输出达到 token 上限，最终正文可能未生成"
                    finishReason == "content_filter" -> "输出被内容安全过滤"
                    reasoningContent.isNotBlank() -> "模型只返回了思考内容，没有返回最终正文"
                    else -> "模型返回正文为空"
                }
                throw IllegalStateException(
                    "$hint（finish_reason=$finishReason，completion_tokens=$completionTokens，reasoning_tokens=$reasoningTokens）",
                )
            }
            text
        } finally {
            connection.disconnect()
        }
    }
}
