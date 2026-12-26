package com.example.secureapp.data

import android.content.Context
import com.example.secureapp.domain.model.StoreDetails
import org.json.JSONObject

object StoreProfile {
    fun json(store: StoreDetails) = JSONObject().apply {
        put("name", store.name)
        put("address", store.address)
        put("phone", store.phone)
        put("email", store.email)
        put("gstin", store.gstin)
    }

    fun parse(data: JSONObject) = StoreDetails(
        name = data.optString("name").ifBlank { StoreDetails().name },
        address = data.optString("address"),
        phone = data.optString("phone"),
        email = data.optString("email"),
        gstin = data.optString("gstin")
    )

    fun load(context: Context): StoreDetails {
        val raw = context.getSharedPreferences("billing", Context.MODE_PRIVATE)
            .getString("store", null) ?: return StoreDetails()
        return parse(JSONObject(raw))
    }

    fun save(context: Context, store: StoreDetails) {
        context.getSharedPreferences("billing", Context.MODE_PRIVATE)
            .edit().putString("store", json(store).toString()).apply()
    }
}
