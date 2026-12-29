package `in`.eksur.core

/**
 * Server contract shared by app and web. Paths and payload shapes live
 * here once; clients must not hardcode their own copies.
 * Base URL is configuration, never hardcoded in feature code.
 */
object ApiContracts {
    const val CONTRACT_VERSION = 1

    object Paths {
        const val SEARCH = "/api/search"
        const val SUGGEST = "/api/suggest"
        const val RESOLVE = "/api/resolve"
        const val RESOLVE_LINK = "/api/resolve-link"
        const val ROOMS = "/api/rooms"
        const val PLAYLISTS = "/api/playlists"
        const val TASTE = "/api/taste"
        const val WS_TICKET = "/api/ws-ticket"
        const val AUTH = "/api/auth"
    }

    /** Result of resolving a track to a playable stream. */
    sealed interface ResolveResult {
        data class DirectAudio(val audioUrl: String, val qualityKbps: Int) : ResolveResult
        data class ExternalOnly(val videoId: String) : ResolveResult
        data class Failed(val code: String, val message: String) : ResolveResult
    }

    enum class ErrorCode { UNAUTHORIZED, RATE_LIMITED, NOT_FOUND, SERVER, NETWORK, UNKNOWN }
}
