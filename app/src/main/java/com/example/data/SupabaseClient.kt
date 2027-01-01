package com.example.data

import android.content.Context
import com.example.BuildConfig
import com.example.domain.Role
import com.example.domain.isValidThreshold
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLEncoder

class SupabaseException(message: String) : Exception(message)

/**
 * Lightweight, hardened Supabase REST client for Auth, business setup, and loyalty APIs.
 * Credentials are read from BuildConfig via the Secrets Gradle Plugin (.env / .env.example).
 */
class SupabaseClient(context: Context) {

    private val sessionStore = EncryptedSessionStore(context)

    private val baseUrl: String
        get() = BuildConfig.SUPABASE_URL.trim().trimEnd('/')

    private val anonKey: String
        get() = BuildConfig.SUPABASE_ANON_KEY.trim()

    val isConfigured: Boolean
        get() {
            if (!isValidHttpsBaseUrl(baseUrl) || baseUrl == PLACEHOLDER_URL) return false
            if (anonKey.isEmpty() || anonKey == PLACEHOLDER_KEY) return false
            if (anonKey.startsWith(SECRET_KEY_PREFIX)) return false
            return true
        }

    fun getCurrentSession(): UserSession? = sessionStore.load()

    fun getActiveRole(): Role? = sessionStore.loadActiveRole()

    fun saveActiveRole(role: Role?) = sessionStore.saveActiveRole(role)

    private fun saveSession(session: UserSession) = sessionStore.save(session)

    fun clearSession() = sessionStore.clear()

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
        val response = request("POST", "/auth/v1/signup", body.toString(), accessToken = null)
        val session = parseSession(JSONObject(response), email.trim())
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
        val response = request("POST", "/auth/v1/token?grant_type=password", body.toString(), accessToken = null)
        val session = parseSession(JSONObject(response), email.trim())
            ?: throw SupabaseException("Sign in did not return a session.")
        saveSession(session)
        session
    }

    suspend fun signOut() = withContext(Dispatchers.IO) {
        val token = getCurrentSession()?.accessToken
        try {
            if (isConfigured && token != null) {
                request("POST", "/auth/v1/logout", null, accessToken = token)
            }
        } finally {
            clearSession()
        }
    }

    suspend fun registerBusiness(
        name: String,
        description: String?,
        address: String?,
        category: String = "Cafe",
        phone: String? = null,
        operatingHours: String? = null,
    ): String = withContext(Dispatchers.IO) {
        val session = requireSession()
        val body = JSONObject().apply {
            put("p_name", name)
            put("p_description", description ?: JSONObject.NULL)
            put("p_address", address ?: JSONObject.NULL)
            put("p_category", category)
            put("p_phone", phone ?: JSONObject.NULL)
            put("p_operating_hours", operatingHours ?: JSONObject.NULL)
        }
        val response = request("POST", "/rest/v1/rpc/register_business", body.toString(), session.accessToken)
        response.trim().trim('"')
    }

    suspend fun updateBusinessProfile(
        businessId: String,
        name: String,
        description: String?,
        address: String?,
        category: String,
        phone: String?,
        operatingHours: String?,
    ) = withContext(Dispatchers.IO) {
        val session = requireSession()
        val body = JSONObject().apply {
            put("name", name)
            put("description", description ?: JSONObject.NULL)
            put("address", address ?: JSONObject.NULL)
            put("category", category)
            put("phone", phone ?: JSONObject.NULL)
            put("operating_hours", operatingHours ?: JSONObject.NULL)
        }
        val encodedId = encodeParam(businessId)
        request("PATCH", "/rest/v1/businesses?id=eq.$encodedId", body.toString(), session.accessToken)
    }

    suspend fun updateBusinessSettings(
        businessId: String,
        inactiveReminderDays: Int,
        latitude: Double? = null,
        longitude: Double? = null,
    ) = withContext(Dispatchers.IO) {
        val session = requireSession()
        val safeDays = inactiveReminderDays.coerceIn(1, 180)
        val body = JSONObject().apply {
            put("inactive_reminder_days", safeDays)
            if (latitude != null && longitude != null) {
                put("latitude", latitude)
                put("longitude", longitude)
            }
        }
        val encodedId = encodeParam(businessId)
        request("PATCH", "/rest/v1/businesses?id=eq.$encodedId", body.toString(), session.accessToken)
    }

    suspend fun updateBusinessCooldown(
        businessId: String,
        cooldownMinutes: Int,
    ) = withContext(Dispatchers.IO) {
        val session = requireSession()
        val safeMinutes = cooldownMinutes.coerceIn(0, 1440)
        val body = JSONObject().put("request_cooldown_minutes", safeMinutes)
        val encodedId = encodeParam(businessId)
        request("PATCH", "/rest/v1/businesses?id=eq.$encodedId", body.toString(), session.accessToken)
    }

    suspend fun getMyBusinesses(): List<BusinessInfo> = withContext(Dispatchers.IO) {
        val session = requireSession()
        val uid = encodeParam(session.userId)
        val path = "/rest/v1/business_members?user_id=eq.$uid&select=role,businesses(id,name,description,address,category,phone,operating_hours,latitude,longitude,inactive_reminder_days,request_cooldown_minutes,created_at)&order=created_at.desc"
        val response = request("GET", path, null, session.accessToken)
        val array = JSONArray(response)
        buildList {
            for (i in 0 until array.length()) {
                val biz = array.optJSONObject(i)?.optJSONObject("businesses") ?: continue
                add(parseBusiness(biz))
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
        minSpendAmount: Double? = null,
    ): LoyaltyProgramRow = withContext(Dispatchers.IO) {
        val session = requireSession()
        if (!isValidThreshold(threshold)) {
            throw SupabaseException("Threshold must be a whole number from 1 to 30.")
        }
        val body = JSONObject().apply {
            put("business_id", businessId)
            put("version", version)
            put("title", title)
            put("rule_type", ruleType)
            put("threshold", threshold)
            put("min_spend_amount", if (ruleType == "spend" && minSpendAmount != null) minSpendAmount else JSONObject.NULL)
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
        parseProgram(array.getJSONObject(0))
    }

    suspend fun getBusinessPrograms(businessId: String): List<LoyaltyProgramRow> =
        withContext(Dispatchers.IO) {
            val session = requireSession()
            val encodedId = encodeParam(businessId)
            val response = request(
                "GET",
                "/rest/v1/loyalty_programs?business_id=eq.$encodedId&order=version.desc",
                null,
                session.accessToken,
            )
            val array = JSONArray(response)
            buildList {
                for (i in 0 until array.length()) add(parseProgram(array.getJSONObject(i)))
            }
        }

    internal fun parseBusiness(biz: JSONObject): BusinessInfo = BusinessInfo(
        id = biz.getString("id"),
        name = biz.getString("name"),
        description = biz.optNullableString("description"),
        address = biz.optNullableString("address"),
        category = biz.optString("category", "Cafe").ifBlank { "Cafe" },
        phone = biz.optNullableString("phone"),
        operatingHours = biz.optNullableString("operating_hours"),
        latitude = biz.optNullableDouble("latitude"),
        longitude = biz.optNullableDouble("longitude"),
        inactiveReminderDays = biz.optInt("inactive_reminder_days", 15).coerceIn(1, 180),
        requestCooldownMinutes = biz.optInt("request_cooldown_minutes", 15).coerceIn(0, 1440),
        createdAt = biz.optString("created_at", ""),
    )

    internal fun parseProgram(obj: JSONObject): LoyaltyProgramRow = LoyaltyProgramRow(
        id = obj.getString("id"),
        businessId = obj.optString("business_id", ""),
        version = obj.getInt("version"),
        title = obj.getString("title"),
        ruleType = obj.optString("rule_type", "stamps"),
        threshold = obj.getInt("threshold"),
        minSpendAmount = if (obj.has("min_spend_amount") && !obj.isNull("min_spend_amount")) {
            obj.optDouble("min_spend_amount").takeIf { !it.isNaN() }
        } else {
            null
        },
        rewardTitle = obj.getString("reward_title"),
        isActive = obj.optBoolean("is_active", true),
        createdAt = obj.optString("created_at", ""),
    )

    private fun parseSession(obj: JSONObject, fallbackEmail: String): UserSession? {
        val accessToken = obj.optString("access_token").takeIf { it.isNotEmpty() } ?: return null
        val refreshToken = obj.optString("refresh_token")
        val user = obj.optJSONObject("user")
        val userId = user?.optString("id").orEmpty()
        val email = user?.optString("email")?.takeIf { it.isNotEmpty() } ?: fallbackEmail
        return UserSession(
            accessToken = accessToken,
            userId = userId,
            email = email,
            refreshToken = refreshToken,
        )
    }

    internal fun encodeParam(value: String): String = URLEncoder.encode(value, "UTF-8")

    internal fun ensureConfigured() {
        if (anonKey.startsWith(SECRET_KEY_PREFIX)) {
            throw SupabaseException(
                "Refusing to run with a secret server key in the app. Use your Supabase publishable key instead."
            )
        }
        if (!isConfigured) {
            throw SupabaseException(
                "Supabase is not configured yet. Add SUPABASE_URL and SUPABASE_ANON_KEY in AI Studio Secrets, or use Preview mode below."
            )
        }
    }

    private fun isValidHttpsBaseUrl(value: String): Boolean = try {
        val uri = URI(value)
        uri.scheme.equals("https", ignoreCase = true) &&
            !uri.host.isNullOrBlank() &&
            uri.userInfo == null &&
            uri.query == null &&
            uri.fragment == null
    } catch (_: Exception) {
        false
    }

    internal fun requireSession(): UserSession {
        ensureConfigured()
        return getCurrentSession() ?: throw SupabaseException("Please sign in first.")
    }

    @Synchronized
    private fun refreshAccessToken(current: UserSession): UserSession? {
        if (current.refreshToken.isBlank()) return null
        return try {
            val body = JSONObject().apply { put("refresh_token", current.refreshToken) }
            val response = request(
                method = "POST",
                path = "/auth/v1/token?grant_type=refresh_token",
                jsonBody = body.toString(),
                accessToken = null,
                allowRefresh = false,
            )
            val refreshed = parseSession(JSONObject(response), current.email) ?: return null
            saveSession(refreshed)
            refreshed
        } catch (_: Exception) {
            null
        }
    }

    internal fun request(
        method: String,
        path: String,
        jsonBody: String?,
        accessToken: String?,
        extraHeaders: Map<String, String> = emptyMap(),
        allowRefresh: Boolean = true,
    ): String {
        val conn = (URL("$baseUrl$path").openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 15_000
            readTimeout = 15_000
            instanceFollowRedirects = false
            setRequestProperty("apikey", anonKey)
            setRequestProperty("Content-Type", "application/json")
            if (accessToken != null) {
                setRequestProperty("Authorization", "Bearer $accessToken")
            } else if (!anonKey.startsWith("sb_publishable_")) {
                setRequestProperty("Authorization", "Bearer $anonKey")
            }
            extraHeaders.forEach { (k, v) -> setRequestProperty(k, v) }
            if (jsonBody != null) doOutput = true
        }

        return try {
            if (jsonBody != null) {
                OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(jsonBody) }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.let {
                BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { r -> r.readText() }
            }.orEmpty()

            if (code !in 200..299) {
                if (code == HttpURLConnection.HTTP_UNAUTHORIZED && accessToken != null) {
                    if (allowRefresh) {
                        val current = getCurrentSession()
                        val renewed = if (current != null) refreshAccessToken(current) else null
                        if (renewed != null) {
                            return request(
                                method = method,
                                path = path,
                                jsonBody = jsonBody,
                                accessToken = renewed.accessToken,
                                extraHeaders = extraHeaders,
                                allowRefresh = false,
                            )
                        }
                    }
                    clearSession()
                    throw SupabaseException("Session expired. Please sign in again.")
                }
                throw SupabaseException(extractErrorMessage(body, code))
            }
            body
        } finally {
            conn.disconnect()
        }
    }

    private fun extractErrorMessage(body: String, statusCode: Int): String = try {
        val obj = JSONObject(body)
        obj.optString("error_description")
            .ifEmpty { obj.optString("msg") }
            .ifEmpty { obj.optString("message") }
            .ifEmpty { "Request failed ($statusCode)." }
    } catch (_: Exception) {
        "Request failed ($statusCode)."
    }

    private companion object {
        const val PLACEHOLDER_URL = "https://your-project.supabase.co"
        const val PLACEHOLDER_KEY = "YOUR_SUPABASE_ANON_KEY"
        const val SECRET_KEY_PREFIX = "sb_secret_"
    }
}

internal fun JSONObject.optNullableString(key: String): String? =
    if (has(key) && !isNull(key)) optString(key).takeIf { it.isNotBlank() } else null

internal fun JSONObject.optNullableDouble(key: String): Double? =
    if (has(key) && !isNull(key)) optDouble(key).takeIf { !it.isNaN() && !it.isInfinite() } else null
