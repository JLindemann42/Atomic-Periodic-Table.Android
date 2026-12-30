package com.jlindemann.science.sync

/**
 * The favorite bar as the user chose it.
 *
 * @param updatedAt epoch milliseconds of the edit, or 0 when it is not known
 */
data class FavoriteBarChoice(val keys: List<String>, val updatedAt: Long)

/**
 * `users/{uid}.favoriteBar` = { keys: string[], updatedAt: epoch ms }, introduced by the website and
 * read by both apps. The website's sync.js has the same two functions.
 *
 * The list is one choice, so it is merged whole: the newer edit wins, and on a tie the cloud's.
 */
object FavoriteBarDocument {

    const val FAVORITE_BAR = "favoriteBar"

    private const val KEYS = "keys"
    private const val UPDATED_AT = "updatedAt"

    /** Null when there is none, or when it is not of this shape. */
    fun fromField(field: Any?): FavoriteBarChoice? {
        val map = field as? Map<*, *> ?: return null
        val keys = map[KEYS] as? List<*> ?: return null
        return FavoriteBarChoice(
            keys.filterIsInstance<String>().filter { it.isNotEmpty() }.distinct(),
            (map[UPDATED_AT] as? Number)?.toLong() ?: 0L,
        )
    }

    fun toField(choice: FavoriteBarChoice): Map<String, Any> =
        mapOf(KEYS to choice.keys, UPDATED_AT to choice.updatedAt)

    /** @param local this device's choice, or null when none was ever made here */
    fun merge(local: FavoriteBarChoice?, cloud: FavoriteBarChoice?): FavoriteBarChoice? = when {
        cloud == null -> local
        local == null -> cloud
        else -> if (local.updatedAt > cloud.updatedAt) local else cloud
    }
}
