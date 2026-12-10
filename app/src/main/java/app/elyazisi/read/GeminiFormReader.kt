package app.elyazisi.read

import app.elyazisi.form.FieldType
import app.elyazisi.form.FormField
import app.elyazisi.form.FormTemplate
import app.elyazisi.form.ItemGroup
import app.elyazisi.form.RawCell
import app.elyazisi.form.toVarName
import app.elyazisi.form.uniqueNames
import app.elyazisi.net.Http
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.IOException
import java.util.Base64

const val TEMPLATE_PROMPT = "Bu görüntüler doldurulmuş bir anket/ölçek formunun sayfalarıdır. " +
    "Formun yapısını çıkar: işaretlemeli madde gruplarını (numara aralığı ve seçenek aralığı, ör. 1–5) ve " +
    "demografik soruları (yaş gibi sayı, cinsiyet gibi seçenek, kısa metin). " +
    "Seçenek etiketlerini kâğıtta basılı olduğu gibi yaz. " +
    "Katılımcıya ait cevapları değil, formun yapısını döndür. Emin olmadığın şeyi uydurma."

const val READ_PROMPT = "Bu görüntüler tek bir katılımcının doldurduğu formun sayfalarıdır. " +
    "Aşağıdaki şablondaki her alan için katılımcının cevabını oku. İşaret yoksa durum \"bos\"; " +
    "birden fazla seçenek işaretliyse durum \"coklu\" ve işaretli değerleri \"degerler\" listesine yaz; " +
    "emin değilsen durum \"okunamadi\". Asla tahmin etme. Madde cevaplarında yalnızca işaretlenen seçeneğin " +
    "sayısını, seçenek alanlarında işaretlenen etiketi yaz. Şablon:"

private fun obj(props: Map<String, JsonElement>, required: List<String>) = buildJsonObject {
    put("type", "OBJECT")
    put("properties", JsonObject(props))
    put("required", JsonArray(required.map { JsonPrimitive(it) }))
}
private fun scalar(type: String, vararg enum: String) = buildJsonObject {
    put("type", type)
    if (enum.isNotEmpty()) put("enum", JsonArray(enum.map { JsonPrimitive(it) }))
}
private fun list(items: JsonElement) = buildJsonObject { put("type", "ARRAY"); put("items", items) }

private val TEMPLATE_SCHEMA = obj(mapOf(
    "alanlar" to list(obj(mapOf(
        "ad" to scalar("STRING"), "soru" to scalar("STRING"), "tur" to scalar("STRING", "sayi", "secenek", "metin"),
        "min" to scalar("INTEGER"), "max" to scalar("INTEGER"), "secenekler" to list(scalar("STRING")),
    ), listOf("ad", "soru", "tur"))),
    "gruplar" to list(obj(mapOf(
        "onek" to scalar("STRING"), "bas" to scalar("INTEGER"), "bit" to scalar("INTEGER"),
        "min" to scalar("INTEGER"), "max" to scalar("INTEGER"), "maddeler" to list(scalar("STRING")),
    ), listOf("onek", "bas", "bit", "min", "max"))),
    "kagit_no_var" to scalar("BOOLEAN"),
), listOf("alanlar", "gruplar", "kagit_no_var"))

private val READ_SCHEMA = obj(mapOf(
    "alanlar" to list(obj(mapOf(
        "ad" to scalar("STRING"), "deger" to scalar("STRING"),
        "durum" to scalar("STRING", "ok", "bos", "coklu", "okunamadi"), "degerler" to list(scalar("STRING")),
    ), listOf("ad", "durum"))),
), listOf("alanlar"))

class GeminiFormReader(
    private val http: Http,
    private val apiKey: () -> String,
    private val model: String = GEMINI_MODEL,
) : FormReaderApi {
    private val url get() = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent"

    /** Sends images + prompt with a response schema; returns the model's JSON object. */
    private suspend fun call(pages: List<ByteArray>, prompt: String, schema: JsonObject): JsonObject {
        val parts = buildJsonArray {
            pages.forEach { jpeg ->
                add(buildJsonObject {
                    put("inline_data", buildJsonObject {
                        put("mime_type", "image/jpeg")
                        put("data", Base64.getEncoder().encodeToString(jpeg))
                    })
                })
            }
            add(buildJsonObject { put("text", prompt) })
        }
        val body = buildJsonObject {
            put("contents", buildJsonArray { add(buildJsonObject { put("parts", parts) }) })
            put("generationConfig", buildJsonObject {
                put("temperature", 0)
                put("responseMimeType", "application/json")
                put("responseSchema", schema)
            })
        }
        val r = try {
            http.send("POST", url, mapOf("x-goog-api-key" to apiKey(), "Content-Type" to "application/json"), body.toString())
        } catch (e: IOException) {
            throw ReadError.NoInternet
        }
        if (r.code != 200) System.err.println("Gemini HTTP ${r.code}: ${r.body.take(300)}")
        val invalid = r.body.contains("API_KEY_INVALID") || r.body.contains("PERMISSION_DENIED")
        when {
            r.code == 429 -> throw classify429(r.body)
            (r.code == 400 || r.code == 403) && invalid -> throw ReadError.InvalidKey
            r.code != 200 -> throw ReadError.Failed("HTTP ${r.code}: ${r.body.take(300)}")
        }
        return try {
            val text = Json.parseToJsonElement(r.body).jsonObject["candidates"]!!.jsonArray.first()
                .jsonObject["content"]!!.jsonObject["parts"]!!.jsonArray.first()
                .jsonObject["text"]!!.jsonPrimitive.content
            Json.parseToJsonElement(text).jsonObject
        } catch (e: Exception) {
            throw ReadError.Failed("Bad response: ${r.body.take(300)}")
        }
    }

    override suspend fun proposeTemplate(pages: List<ByteArray>): FormTemplate {
        val j = call(pages, TEMPLATE_PROMPT, TEMPLATE_SCHEMA)
        try {
            val raw = j["alanlar"]?.jsonArray.orEmpty().map { it.jsonObject }
            val fieldNames = uniqueNames(raw.map { toVarName(it.str("ad")?.takeIf { s -> s.isNotBlank() } ?: it.str("soru") ?: "") })
            val fields = raw.mapIndexed { i, f ->
                FormField(
                    name = fieldNames[i], label = f.str("soru") ?: "",
                    type = when (f.str("tur")) { "sayi" -> FieldType.NUMBER; "secenek" -> FieldType.CHOICE; else -> FieldType.TEXT },
                    min = f.int("min"), max = f.int("max"), options = f.strs("secenekler"),
                )
            }
            val used = fields.map { it.name }.toMutableSet()
            val groups = j["gruplar"]?.jsonArray.orEmpty().map { it.jsonObject }.mapNotNull { g ->
                val bas = g.int("bas") ?: return@mapNotNull null
                val bit = g.int("bit") ?: return@mapNotNull null
                val min = g.int("min") ?: return@mapNotNull null
                val max = g.int("max") ?: return@mapNotNull null
                if (bas > bit || min > max || bit.toLong() - bas + 1 > 500) return@mapNotNull null
                val base = toVarName(g.str("onek") ?: "")
                var prefix = base
                var n = 2
                // Renaming the prefix keeps every generated name unique across fields and other groups.
                while ((bas..bit).any { "$prefix$it" in used || "$prefix$it" in fieldNames }) prefix = "${base}_${n++}"
                (bas..bit).forEach { used += "$prefix$it" }
                ItemGroup(prefix, bas, bit, min, max, g.strs("maddeler"))
            }
            val paperNo = if (j["kagit_no_var"]?.jsonPrimitive?.booleanOrNull == true && "kagit_no" !in used)
                listOf(FormField("kagit_no", "Kâğıt no", FieldType.TEXT)) else emptyList()
            return FormTemplate(paperNo + fields, groups)
        } catch (e: Exception) {
            throw ReadError.Failed("Bad template: ${e.message}")
        }
    }

    override suspend fun readForm(pages: List<ByteArray>, template: FormTemplate): List<RawCell> {
        val spec = JsonArray(template.allFields().map { f ->
            buildJsonObject {
                put("ad", f.name)
                if (f.label.isNotEmpty()) put("soru", f.label)
                put("tur", when (f.type) {
                    FieldType.NUMBER -> "sayi"; FieldType.CHOICE -> "secenek"; FieldType.TEXT -> "metin"; FieldType.LIKERT -> "madde"
                })
                f.min?.let { put("min", it) }
                f.max?.let { put("max", it) }
                if (f.options.isNotEmpty()) put("secenekler", JsonArray(f.options.map { JsonPrimitive(it) }))
            }
        })
        val j = call(pages, "$READ_PROMPT $spec", READ_SCHEMA)
        try {
            return j["alanlar"]!!.jsonArray.map { it.jsonObject }.map {
                RawCell(it["ad"]!!.jsonPrimitive.content, it.str("deger"), it["durum"]!!.jsonPrimitive.content, it.strs("degerler"))
            }
        } catch (e: Exception) {
            throw ReadError.Failed("Bad form reading: ${e.message}")
        }
    }

    private fun JsonObject.str(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull
    private fun JsonObject.int(k: String) = (this[k] as? JsonPrimitive)?.intOrNull
    private fun JsonObject.strs(k: String) = this[k]?.jsonArray.orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
}
