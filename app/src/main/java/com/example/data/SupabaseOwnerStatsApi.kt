package com.example.data

import com.example.domain.CounterActivityEntry
import com.example.domain.OwnerAnalyticsSummary
import com.example.domain.SevenDayStampPoint
import com.example.domain.buildOwnerAnalyticsSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

class SupabaseOwnerStatsApi(private val client: SupabaseClient) {

    /**
     * Fetches server-computed owner analytics from the owner-only
     * `get_owner_dashboard_stats(p_shop_id)` RPC. Cashiers, staff, and
     * customers are rejected at the database layer.
     */
    suspend fun getOwnerDashboardStats(businessId: String): OwnerAnalyticsSummary =
        withContext(Dispatchers.IO) {
            val session = client.requireSession()
            val body = JSONObject().apply {
                put("p_shop_id", businessId)
            }
            val response = client.request(
                "POST",
                "/rest/v1/rpc/get_owner_dashboard_stats",
                body.toString(),
                session.accessToken,
            )
            val obj = JSONObject(response)
            val daysArray = obj.optJSONArray("last_7_days_stamps") ?: JSONArray()
            val rawDays = buildList {
                for (i in 0 until daysArray.length()) {
                    val item = daysArray.optJSONObject(i) ?: continue
                    val isoDate = item.optString("date", "")
                    val fullLabel = item.optString("full_label", "")
                    val dayLabel = item.optString("day_label", fullLabel.take(1))
                    add(
                        SevenDayStampPoint(
                            isoDate = isoDate,
                            dayLabel = dayLabel,
                            fullLabel = fullLabel,
                            stamps = item.optInt("stamps", 0),
                        )
                    )
                }
            }

            val activityArray = obj.optJSONArray("recent_activity") ?: JSONArray()
            val rawActivity = buildList {
                for (i in 0 until activityArray.length()) {
                    val item = activityArray.optJSONObject(i) ?: continue
                    add(
                        CounterActivityEntry(
                            id = item.optString("id", "act_$i"),
                            eventType = item.optString("event_type", "activity"),
                            note = item.optString("note", "Counter activity"),
                            actorRole = item.optString("actor_role", "owner"),
                            actorName = item.optString("actor_name", "Owner"),
                            createdAt = item.optString("created_at", ""),
                        )
                    )
                }
            }

            val generatedAt = obj.optString("generated_at", "")
            val anchorDate = generatedAt.take(10).takeIf { it.length == 10 }

            buildOwnerAnalyticsSummary(
                stampsToday = obj.optInt("stamps_today", 0),
                rewardsRedeemedToday = obj.optInt("rewards_redeemed_today", 0),
                newCustomersToday = obj.optInt("new_customers_today", 0),
                oneStampAwayCount = obj.optInt("one_stamp_away_count", 0),
                activeStreaksCount = obj.optInt("active_streaks_count", 0),
                referralsRewardedThisMonth = obj.optInt("referrals_rewarded_this_month", 0),
                rawLast7Days = rawDays,
                rawRecentActivity = rawActivity,
                generatedAt = generatedAt,
                todayIsoDate = anchorDate,
            )
        }
}
