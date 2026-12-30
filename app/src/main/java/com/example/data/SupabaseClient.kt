package com.example.data

import android.content.Context
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

class SupabaseException(message: String) : Exception(message)

/**
 * Lightweight Supabase REST client mirroring src/lib/auth.ts and src/lib/business.ts.
 * Credentials are read from BuildConfig via the Secrets Gradle Plugin (.env / .env.example).
 */
class SupabaseClient(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val baseUrl: String
        get() = BuildConfig.SUPABASE_URL.trim().trimEnd('/')

    private val anonKey: String
        get() = BuildConfig.SUPABASE_ANON_KEY.trim()

    val isConfigured: Boolean
        get() = baseUrl.startsWith("https://") &&
            baseUrl != PLACEHOLDER_URL &&
            anonKey.isNotEmpty() &&
            anonKey != PLACEHOLDER_KEY

    fun getCurrentSession(): UserSession? {
        val token = prefs.getString(KEY_ACCESS_TOKEN, null) ?: return null
        val userId = prefs.getString(KEY_USER_ID, null) ?: return null
        val email = prefs.getString(KEY_EMAIL, null) ?: "Signed-in user"
        return if (token.isNotEmpty()) UserSession(token, userId, email) else null
    }

    private fun saveSession(session: UserSession) {
        prefs.edit()
            .putString(KEY_ACCESS_TOKEN, session.accessToken)
            .putString(KEY_USER_ID, session.userId)
            .putString(KEY_EMAIL, session.email)
            .apply()
    }

    fun clearSession() {
        prefs.edit().clear().apply()
    }

    suspend fun signUpWithEmail(
        email: String,
        password: String,
        fullName: String,
    ): SignUpResult = withContext(Dispatchers.IO) {
        ensureConfigured()
        val body = JSONObject().apply {
            put("email", email.trim())
            put("password", password)
            put("data", JSONObject().apply { put("full_name", fullName.trim()) })
        }
        val response = request(
            method = "POST",
            path = "/auth/v1/signup",
            jsonBody = body.toString(),
            accessToken = null,
        )
        val obj = JSONObject(response)
        val session = parseSession(obj, email.trim())
        if (session != null) saveSession(session)
        SignUpResult(session = session)
    }

    suspend fun signInWithEmail(
        email: String,
        password: String,
    ): UserSession = withContext(Dispatchers.IO) {
        ensureConfigured()
        val body = JSONObject().apply {
            put("email", email.trim())
            put("password", password)
        }
        val response = request(
            method = "POST",
            path = "/auth/v1/token?grant_type=password",
            jsonBody = body.toString(),
            accessToken = null,
        )
        val obj = JSONObject(response)
        val session = parseSession(obj, email.trim())
            ?: throw SupabaseException("Sign in did not return a session.")
        saveSession(session)
        session
    }

    suspend fun signOut() = withContext(Dispatchers.IO) {
        val token = getCurrentSession()?.accessToken
        try {
            if (isConfigured && token != null) {
                request(
                    method = "POST",
                    path = "/auth/v1/logout",
                    jsonBody = null,
                    accessToken = token,
                )
            }
        } finally {
            clearSession()
        }
    }

    suspend fun registerBusiness(
        name: String,
        description: String?,
        address: String?,
    ): String = withContext(Dispatchers.IO) {
        val session = requireSession()
        val body = JSONObject().apply {
            put("p_name", name)
            put("p_description", description ?: JSONObject.NULL)
            put("p_address", address ?: JSONObject.NULL)
        }
        val response = request(
            method = "POST",
            path = "/rest/v1/rpc/register_business",
            jsonBody = body.toString(),
            accessToken = session.accessToken,
        )
        response.trim().trim('"')
    }

    suspend fun getMyBusinesses(): List<BusinessInfo> = withContext(Dispatchers.IO) {
        val session = requireSession()
        val response = request(
            method = "GET",
            path = "/rest/v1/business_members?select=role,businesses(id,name,description,address,created_at)",
            jsonBody = null,
            accessToken = session.accessToken,
        )
        val array = JSONArray(response)
        buildList {
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val biz = item.optJSONObject("businesses") ?: continue
                add(
                    BusinessInfo(
                        id = biz.getString("id"),
                        name = biz.getString("name"),
                        description = biz.optString("description").takeIf { !biz.isNull("description") && it.isNotEmpty() },
                        address = biz.optString("address").takeIf { !biz.isNull("address") && it.isNotEmpty() },
                        createdAt = biz.optString("created_at", ""),
                    )
                )
            }
        }
    }

    suspend fun createLoyaltyProgram(
        businessId: String,
        version: Int,
        title: String,
        ruleType: String = "stamps",
        threshold: Int,
        rewardTitle: String,
    ): LoyaltyProgramRow = withContext(Dispatchers.IO) {
        val session = requireSession()
        val body = JSONObject().apply {
            put("business_id", businessId)
            put("version", version)
            put("title", title)
            put("rule_type", ruleType)
            put("threshold", threshold)
            put("reward_title", rewardTitle)
            put("is_active", true)
        }
        val response = request(
            method = "POST",
            path = "/rest/v1/loyalty_programs",
            jsonBody = body.toString(),
            accessToken = session.accessToken,
            extraHeaders = mapOf("Prefer" to "return=representation"),
        )
        val array = JSONArray(response)
        if (array.length() == 0) {
            throw SupabaseException("Offer was not returned by the server.")
        }
        val obj = array.getJSONObject(0)
        parseProgram(obj)
    }

    suspend fun getBusinessPrograms(businessId: String): List<LoyaltyProgramRow> =
        withContext(Dispatchers.IO) {
            val session = requireSession()
            val encodedId = URLEncoder.encode(businessId, "UTF-8")
            val response = request(
                method = "GET",
                path = "/rest/v1/loyalty_programs?business_id=eq.$encodedId&order=version.desc",
                jsonBody = null,
                accessToken = session.accessToken,
            )
            val array = JSONArray(response)
            buildList {
                for (i in 0 until array.length()) {
                    add(parseProgram(array.getJSONObject(i)))
                }
            }
        }

    private fun parseProgram(obj: JSONObject): LoyaltyProgramRow = LoyaltyProgramRow(
        id = obj.getString("id"),
        version = obj.getInt("version"),
        title = obj.getString("title"),
        ruleType = obj.optString("rule_type", "stamps"),
        threshold = obj.getInt("threshold"),
        rewardTitle = obj.getString("reward_title"),
        isActive = obj.optBoolean("is_active", true),
        createdAt = obj.optString("created_at", ""),
    )

    private fun parseSession(obj: JSONObject, fallbackEmail: String): UserSession? {
        val accessToken = obj.optString("access_token").takeIf { it.isNotEmpty() } ?: return null
        val user = obj.optJSONObject("user")
        val userId = user?.optString("id").orEmpty()
        val email = user?.optString("email")?.takeIf { it.isNotEmpty() } ?: fallbackEmail
        return UserSession(accessToken = accessToken, userId = userId, email = email)
    }

    private fun ensureConfigured() {
        if (!isConfigured) {
            throw SupabaseException(
                "Supabase is not configured yet. Add SUPABASE_URL and SUPABASE_ANON_KEY in AI Studio Secrets, or use Preview mode below."
            )
        }
    }

    private fun requireSession(): UserSession {
        ensureConfigured()
        return getCurrentSession() ?: throw SupabaseException("Please sign in first.")
    }

    private fun request(
        method: String,
        path: String,
        jsonBody: String?,
        accessToken: String?,
        extraHeaders: Map<String, String> = emptyMap(),
    ): String {
        val conn = (URL("$baseUrl$path").openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 15_000
            readTimeout = 15_000
            setRequestProperty("apikey", anonKey)
            setRequestProperty("Content-Type", "application/json")
            if (accessToken != null) {
                setRequestProperty("Authorization", "Bearer $accessToken")
            } else {
                setRequestProperty("Authorization", "Bearer $anonKey")
            }
            extraHeaders.forEach { (k, v) -> setRequestProperty(k, v) }
            if (jsonBody != null) {
                doOutput = true
            }
        }

        return try {
            if (jsonBody != null) {
                OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                    writer.write(jsonBody)
                }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.let {
                BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { reader ->
                    reader.readText()
                }
            }.orEmpty()

            if (code !in 200..299) {
                throw SupabaseException(extractErrorMessage(body, code))
            }
            body
        } finally {
            conn.disconnect()
        }
    }

    private fun extractErrorMessage(body: String, statusCode: Int): String {
        return try {
            val obj = JSONObject(body)
            obj.optString("error_description")
                .ifEmpty { obj.optString("msg") }
                .ifEmpty { obj.optString("message") }
                .ifEmpty { "Request failed ($statusCode)." }
        } catch (_: Exception) {
            if (body.isNotBlank()) body.take(200) else "Request failed ($statusCode)."
        }
    }

    private companion object {
        const val PREFS_NAME = "stampmate_session"
        const val KEY_ACCESS_TOKEN = "access_token"
        const val KEY_USER_ID = "user_id"
        const val KEY_EMAIL = "email"
        const val PLACEHOLDER_URL = "https://your-project.supabase.co"
        const val PLACEHOLDER_KEY = "YOUR_SUPABASE_ANON_KEY"
    }
}
