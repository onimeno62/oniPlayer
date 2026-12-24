package com.example.data.smartplaylist

import com.example.data.entity.SongEntity
import org.json.JSONArray
import org.json.JSONObject

enum class SmartRuleField(val label: String, val isNumeric: Boolean = false, val isBoolean: Boolean = false) {
    GENRE("Genre"),
    ARTIST("Artist"),
    ALBUM("Album"),
    FORMAT("Format"),
    YEAR("Year", isNumeric = true),
    RATING("Rating (0-5)", isNumeric = true),
    PLAY_COUNT("Play count", isNumeric = true),
    BITRATE("Bitrate (kbps)", isNumeric = true),
    DURATION_SECONDS("Duration (sec)", isNumeric = true),
    FAVORITE("Favorite", isBoolean = true)
}

enum class SmartRuleOperator(val label: String) {
    CONTAINS("contains"),
    EQUALS("equals"),
    AT_LEAST("at least"),
    AT_MOST("at most"),
    IS_TRUE("is yes"),
    IS_FALSE("is no")
}

enum class SmartMatchMode(val label: String) {
    ALL("Match all"),
    ANY("Match any")
}

enum class SmartSortBy(val label: String) {
    TITLE("Title"),
    PLAY_COUNT("Most played"),
    RATING("Highest rated"),
    RECENTLY_PLAYED("Recently played"),
    RECENTLY_ADDED("Recently added"),
    YEAR("Newest year"),
    DURATION("Longest")
}

data class SmartPlaylistRule(
    val field: SmartRuleField,
    val operator: SmartRuleOperator,
    val value: String = ""
)

data class SmartPlaylistDefinition(
    val id: String,
    val name: String,
    val matchMode: SmartMatchMode = SmartMatchMode.ALL,
    val rules: List<SmartPlaylistRule>,
    val sortBy: SmartSortBy = SmartSortBy.PLAY_COUNT,
    val limit: Int? = null
)

object SmartPlaylistEngine {
    fun defaultOperatorFor(field: SmartRuleField): SmartRuleOperator = when {
        field.isBoolean -> SmartRuleOperator.IS_TRUE
        field.isNumeric -> SmartRuleOperator.AT_LEAST
        else -> SmartRuleOperator.CONTAINS
    }

    fun operatorsFor(field: SmartRuleField): List<SmartRuleOperator> = when {
        field.isBoolean -> listOf(SmartRuleOperator.IS_TRUE, SmartRuleOperator.IS_FALSE)
        field.isNumeric -> listOf(SmartRuleOperator.AT_LEAST, SmartRuleOperator.AT_MOST, SmartRuleOperator.EQUALS)
        else -> listOf(SmartRuleOperator.CONTAINS, SmartRuleOperator.EQUALS)
    }

    fun evaluate(definition: SmartPlaylistDefinition, songs: List<SongEntity>): List<SongEntity> {
        val activeRules = definition.rules.filter { rule ->
            rule.field.isBoolean || rule.value.isNotBlank()
        }
        val filtered = if (activeRules.isEmpty()) {
            songs
        } else {
            songs.filter { song ->
                when (definition.matchMode) {
                    SmartMatchMode.ALL -> activeRules.all { matches(it, song) }
                    SmartMatchMode.ANY -> activeRules.any { matches(it, song) }
                }
            }
        }
        val sorted = when (definition.sortBy) {
            SmartSortBy.TITLE -> filtered.sortedBy { it.displayTitle.lowercase() }
            SmartSortBy.PLAY_COUNT -> filtered.sortedByDescending { it.playCount }
            SmartSortBy.RATING -> filtered.sortedByDescending { it.rating }
            SmartSortBy.RECENTLY_PLAYED -> filtered.sortedByDescending { it.lastPlayedTimestamp }
            SmartSortBy.RECENTLY_ADDED -> filtered.sortedByDescending { it.dateAdded }
            SmartSortBy.YEAR -> filtered.sortedByDescending { it.displayYear.filter(Char::isDigit).take(4).toIntOrNull() ?: 0 }
            SmartSortBy.DURATION -> filtered.sortedByDescending { it.duration }
        }
        return definition.limit?.takeIf { it > 0 }?.let { sorted.take(it) } ?: sorted
    }

    internal fun matches(rule: SmartPlaylistRule, song: SongEntity): Boolean {
        if (rule.field == SmartRuleField.FAVORITE) {
            return when (rule.operator) {
                SmartRuleOperator.IS_TRUE -> song.isFavorite
                SmartRuleOperator.IS_FALSE -> !song.isFavorite
                else -> song.isFavorite
            }
        }
        if (rule.field.isNumeric) {
            val target = rule.value.trim().toLongOrNull() ?: return false
            val actual = when (rule.field) {
                SmartRuleField.YEAR -> song.displayYear.filter(Char::isDigit).take(4).toLongOrNull() ?: 0L
                SmartRuleField.RATING -> song.rating.toLong()
                SmartRuleField.PLAY_COUNT -> song.playCount.toLong()
                SmartRuleField.BITRATE -> song.bitrate.toLong()
                SmartRuleField.DURATION_SECONDS -> song.duration / 1000L
                else -> 0L
            }
            return when (rule.operator) {
                SmartRuleOperator.AT_LEAST -> actual >= target
                SmartRuleOperator.AT_MOST -> actual <= target
                SmartRuleOperator.EQUALS -> actual == target
                else -> false
            }
        }
        val actual = when (rule.field) {
            SmartRuleField.GENRE -> song.displayGenre
            SmartRuleField.ARTIST -> song.displayArtist
            SmartRuleField.ALBUM -> song.displayAlbum
            SmartRuleField.FORMAT -> song.format
            else -> ""
        }.trim()
        val target = rule.value.trim()
        return when (rule.operator) {
            SmartRuleOperator.CONTAINS -> actual.contains(target, ignoreCase = true)
            SmartRuleOperator.EQUALS -> actual.equals(target, ignoreCase = true)
            else -> false
        }
    }
}

object SmartPlaylistCodec {
    fun encode(list: List<SmartPlaylistDefinition>): String {
        val array = JSONArray()
        list.forEach { def ->
            val obj = JSONObject().apply {
                put("id", def.id)
                put("name", def.name)
                put("matchMode", def.matchMode.name)
                put("sortBy", def.sortBy.name)
                if (def.limit != null && def.limit > 0) put("limit", def.limit)
                val rulesArr = JSONArray()
                def.rules.forEach { rule ->
                    rulesArr.put(
                        JSONObject().apply {
                            put("field", rule.field.name)
                            put("operator", rule.operator.name)
                            put("value", rule.value)
                        }
                    )
                }
                put("rules", rulesArr)
            }
            array.put(obj)
        }
        return array.toString()
    }

    fun decode(raw: String?): List<SmartPlaylistDefinition> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                    val name = obj.optString("name").takeIf { it.isNotBlank() } ?: continue
                    val matchMode = enumOrNull<SmartMatchMode>(obj.optString("matchMode")) ?: SmartMatchMode.ALL
                    val sortBy = enumOrNull<SmartSortBy>(obj.optString("sortBy")) ?: SmartSortBy.PLAY_COUNT
                    val limit = if (obj.has("limit")) obj.optInt("limit").takeIf { it > 0 } else null
                    val rulesArr = obj.optJSONArray("rules") ?: JSONArray()
                    val rules = buildList {
                        for (j in 0 until rulesArr.length()) {
                            val r = rulesArr.optJSONObject(j) ?: continue
                            val field = enumOrNull<SmartRuleField>(r.optString("field")) ?: continue
                            val op = enumOrNull<SmartRuleOperator>(r.optString("operator"))
                                ?: SmartPlaylistEngine.defaultOperatorFor(field)
                            add(SmartPlaylistRule(field, op, r.optString("value")))
                        }
                    }
                    add(SmartPlaylistDefinition(id, name, matchMode, rules, sortBy, limit))
                }
            }
        }.getOrDefault(emptyList())
    }

    private inline fun <reified T : Enum<T>> enumOrNull(name: String): T? =
        enumValues<T>().firstOrNull { it.name == name }
}
