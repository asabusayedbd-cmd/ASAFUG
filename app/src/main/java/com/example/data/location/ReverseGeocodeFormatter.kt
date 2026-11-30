package com.example.data.location

import android.location.Address
import org.json.JSONObject

data class ResolvedPlace(
    val primaryTitle: String,
    val fullAddress: String,
    val source: String
)

object ReverseGeocodeFormatter {

    fun parseNominatimJson(jsonString: String): ResolvedPlace? {
        if (jsonString.isBlank()) return null
        return try {
            val root = JSONObject(jsonString)
            if (root.has("error")) return null

            val addr = root.optJSONObject("address")
            val topName = root.optString("name", "").trim()
            val displayName = root.optString("display_name", "").trim()

            if (addr == null) {
                val fallback = topName.ifBlank { displayName }
                return if (fallback.isNotBlank()) ResolvedPlace(fallback, displayName, "OSM") else null
            }

            val houseNum = addr.optString("house_number", "").trim()
            val road = firstNonBlank(
                addr,
                "road", "pedestrian", "footway", "residential", "cycleway", "path", "highway"
            )
            val streetLine = listOfNotNull(
                houseNum.takeIf { it.isNotBlank() },
                road.takeIf { it.isNotBlank() }
            ).joinToString(" ")

            val poiName = firstNonBlank(
                addr,
                "amenity", "building", "shop", "office", "tourism", "leisure",
                "healthcare", "education", "university", "college", "school", "historic"
            ).ifBlank { topName }

            val neighborhood = firstNonBlank(
                addr,
                "neighbourhood", "quarter", "suburb", "city_district", "borough", "hamlet", "village"
            )
            val cityOrTown = firstNonBlank(
                addr,
                "city", "town", "municipality", "county", "state_district"
            )
            val state = addr.optString("state", "").trim()
            val postcode = addr.optString("postcode", "").trim()
            val country = addr.optString("country", "").trim()

            val primaryParts = listOf(poiName, streetLine, neighborhood, cityOrTown)
                .filter { it.isNotBlank() }
                .distinct()

            val primaryTitle = if (primaryParts.isNotEmpty()) {
                primaryParts.take(3).joinToString(", ")
            } else {
                displayName.split(",").map { it.trim() }.filter { it.isNotBlank() }.take(3).joinToString(", ")
            }

            val fullParts = listOf(
                poiName,
                streetLine,
                neighborhood,
                cityOrTown,
                state,
                postcode,
                country
            ).filter { it.isNotBlank() }.distinct()

            val fullAddress = if (fullParts.isNotEmpty()) {
                fullParts.joinToString(", ")
            } else {
                displayName
            }

            if (primaryTitle.isBlank()) null else ResolvedPlace(primaryTitle, fullAddress, "OSM")
        } catch (_: Exception) {
            null
        }
    }

    fun formatAndroidAddress(addr: Address): ResolvedPlace? {
        val streetLine = listOfNotNull(
            addr.subThoroughfare?.takeIf { it.isNotBlank() },
            addr.thoroughfare?.takeIf { it.isNotBlank() }
        ).joinToString(" ")

        val feature = addr.premises?.takeIf { it.isNotBlank() }
            ?: addr.featureName?.takeIf {
                it.isNotBlank() &&
                    it != addr.subThoroughfare &&
                    it != addr.thoroughfare &&
                    it != addr.postalCode &&
                    !looksLikeCoordinates(it)
            }

        val primaryParts = listOfNotNull(
            feature,
            streetLine.takeIf { it.isNotBlank() },
            addr.subLocality?.takeIf { it.isNotBlank() },
            addr.locality?.takeIf { it.isNotBlank() }
        ).distinct()

        val fullParts = listOfNotNull(
            feature,
            streetLine.takeIf { it.isNotBlank() },
            addr.subLocality?.takeIf { it.isNotBlank() },
            addr.locality?.takeIf { it.isNotBlank() },
            addr.subAdminArea?.takeIf { it.isNotBlank() && it != addr.locality },
            addr.adminArea?.takeIf { it.isNotBlank() },
            addr.postalCode?.takeIf { it.isNotBlank() },
            addr.countryName?.takeIf { it.isNotBlank() }
        ).distinct()

        val addressLine0 = try {
            if (addr.maxAddressLineIndex >= 0) addr.getAddressLine(0)?.trim().orEmpty() else ""
        } catch (_: Exception) {
            ""
        }

        val primary = when {
            primaryParts.isNotEmpty() -> primaryParts.take(3).joinToString(", ")
            fullParts.isNotEmpty() -> fullParts.take(3).joinToString(", ")
            else -> addressLine0
        }
        val full = when {
            addressLine0.length > fullParts.joinToString(", ").length -> addressLine0
            fullParts.isNotEmpty() -> fullParts.joinToString(", ")
            else -> addressLine0
        }

        return if (primary.isBlank()) null else ResolvedPlace(primary, full, "Geocoder")
    }

    private fun firstNonBlank(obj: JSONObject, vararg keys: String): String {
        for (key in keys) {
            val v = obj.optString(key, "").trim()
            if (v.isNotBlank()) return v
        }
        return ""
    }

    private fun looksLikeCoordinates(text: String): Boolean {
        return text.contains("°") || Regex("""^-?\d+(\.\d+)?,\s*-?\d+(\.\d+)?$""").matches(text)
    }
}
