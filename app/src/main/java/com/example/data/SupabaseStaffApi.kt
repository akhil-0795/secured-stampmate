package com.example.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Supabase RPC client for Cashier / Staff role resolution and owner-only
 * staff roster management (migration 009_cashier_staff_role.sql).
 */
class SupabaseStaffApi(private val client: SupabaseClient) {

    /**
     * Fetches the signed-in user's active business memberships from the server.
     * Returns null when the 009 migration RPC is not yet installed so legacy owner
     * flows continue to work without crashing.
     */
    suspend fun getMyMemberships(): List<ShopMembership>? = withContext(Dispatchers.IO) {
        val session = client.requireSession()
        val resp = try {
            client.request(
                "POST",
                "/rest/v1/rpc/get_my_business_memberships",
                "{}",
                session.accessToken,
            )
        } catch (err: Exception) {
            if (isMissingMigrationError(err)) return@withContext null
            throw err
        }
        val arr = JSONArray(resp)
        buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                add(
                    ShopMembership(
                        businessId = obj.getString("business_id"),
                        businessName = obj.optString("business_name", "Shop").ifBlank { "Shop" },
                        role = obj.optString("role", "cashier"),
                        isActive = obj.optBoolean("is_active", true),
                        displayName = obj.optNullableString("display_name"),
                        createdAt = obj.optString("created_at", ""),
                    )
                )
            }
        }
    }

    suspend fun getShopStaff(businessId: String): List<ShopStaffMember> = withContext(Dispatchers.IO) {
        val session = client.requireSession()
        val body = JSONObject().put("p_business_id", businessId)
        val resp = client.request(
            "POST",
            "/rest/v1/rpc/get_shop_staff",
            body.toString(),
            session.accessToken,
        )
        val arr = JSONArray(resp)
        buildList {
            for (i in 0 until arr.length()) {
                add(parseStaffMember(arr.getJSONObject(i)))
            }
        }
    }

    suspend fun addShopCashier(
        businessId: String,
        email: String,
        displayName: String?,
    ): ShopStaffMember = withContext(Dispatchers.IO) {
        val session = client.requireSession()
        val body = JSONObject().apply {
            put("p_business_id", businessId)
            put("p_email", email.trim().lowercase())
            put("p_display_name", displayName?.trim()?.takeIf { it.isNotEmpty() } ?: JSONObject.NULL)
        }
        val resp = client.request(
            "POST",
            "/rest/v1/rpc/add_shop_cashier",
            body.toString(),
            session.accessToken,
        )
        parseStaffMember(JSONObject(resp))
    }

    suspend fun setShopCashierActive(
        businessId: String,
        cashierUserId: String,
        isActive: Boolean,
    ) = withContext(Dispatchers.IO) {
        val session = client.requireSession()
        val body = JSONObject().apply {
            put("p_business_id", businessId)
            put("p_cashier_user_id", cashierUserId)
            put("p_is_active", isActive)
        }
        client.request(
            "POST",
            "/rest/v1/rpc/set_shop_cashier_active",
            body.toString(),
            session.accessToken,
        )
        Unit
    }

    suspend fun removeShopCashier(
        businessId: String,
        cashierUserId: String,
    ) = withContext(Dispatchers.IO) {
        val session = client.requireSession()
        val body = JSONObject().apply {
            put("p_business_id", businessId)
            put("p_cashier_user_id", cashierUserId)
        }
        client.request(
            "POST",
            "/rest/v1/rpc/remove_shop_cashier",
            body.toString(),
            session.accessToken,
        )
        Unit
    }

    private fun parseStaffMember(obj: JSONObject): ShopStaffMember = ShopStaffMember(
        id = obj.getString("id"),
        businessId = obj.getString("business_id"),
        userId = obj.getString("user_id"),
        email = obj.optString("email", ""),
        fullName = obj.optString("full_name", ""),
        displayName = obj.optNullableString("display_name"),
        role = obj.optString("role", "cashier"),
        isActive = obj.optBoolean("is_active", true),
        createdAt = obj.optString("created_at", ""),
    )

    private fun isMissingMigrationError(err: Exception): Boolean {
        val msg = err.message.orEmpty().lowercase()
        return msg.contains("pgrst202") ||
            msg.contains("could not find the function") ||
            msg.contains("get_my_business_memberships") && msg.contains("does not exist")
    }
}
