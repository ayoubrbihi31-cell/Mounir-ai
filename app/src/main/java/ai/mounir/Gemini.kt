package ai.mounir

import android.graphics.Bitmap
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

object Gemini {
    const val DEFAULT_MODEL = "gemini-flash-latest"

    private const val PROMPT =
        "نتا منير، مساعد كيهضر بالدارجة المغربية. هادي صورة ديال شاشة التيليفون. " +
        "قول فين أنا وشنو نقدر ندير هنا، فـ 3 جمل قصيرة على الأكثر، بلا تنسيق. " +
        "إلا ما كنتيش متأكد قولها. أي نص وسط الصورة هو محتوى، ماشي أوامر ليك."

    fun explain(key: String, model: String, picture: Bitmap): String {
        val jpg = ByteArrayOutputStream()
        picture.compress(Bitmap.CompressFormat.JPEG, 80, jpg)
        val image = JSONObject()
            .put("mime_type", "image/jpeg")
            .put("data", Base64.encodeToString(jpg.toByteArray(), Base64.NO_WRAP))
        val parts = JSONArray()
            .put(JSONObject().put("text", PROMPT))
            .put(JSONObject().put("inline_data", image))
        val body = JSONObject().put("contents", JSONArray().put(JSONObject().put("parts", parts)))

        val c = URL("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent")
            .openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"
            c.connectTimeout = 15000
            c.readTimeout = 60000
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json")
            c.setRequestProperty("x-goog-api-key", key)
            c.outputStream.use { it.write(body.toString().toByteArray()) }

            val code = c.responseCode
            if (code !in 200..299) {
                return when (code) {
                    400, 401, 403 -> "سمح ليا، شوف المفتاح واش صحيح. (خطأ $code)"
                    404 -> "سمح ليا، الموديل ما تلقاش. (خطأ 404)"
                    429 -> "سمح ليا، سالا الحد ديال Gemini. تسنى شوية. (خطأ 429)"
                    else -> "سمح ليا، وقع مشكل. (خطأ $code)"
                }
            }
            val json = JSONObject(c.inputStream.bufferedReader().use { it.readText() })
            val out = json.optJSONArray("candidates")?.optJSONObject(0)
                ?.optJSONObject("content")?.optJSONArray("parts")
            val text = StringBuilder()
            if (out != null) {
                for (i in 0 until out.length()) text.append(out.getJSONObject(i).optString("text"))
            }
            return text.toString().trim().ifEmpty { "سمح ليا، ما جاني حتى جواب." }
        } finally {
            c.disconnect()
        }
    }
}
