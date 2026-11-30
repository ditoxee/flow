package dev.yclient.app.data.youtube

import dev.yclient.app.core.domain.Track
import dev.yclient.app.core.domain.YouTubeTrackId
import dev.yclient.app.data.yandex.arrayOrEmpty
import dev.yclient.app.data.yandex.objectOrEmpty
import dev.yclient.app.data.yandex.parseJsonOrNull
import dev.yclient.app.data.yandex.string
import java.io.IOException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/**
 * Разбор ответа youtubei/v1/search YouTube Music (фильтр «Песни») в треки.
 * Схема неофициальная, поэтому всё читается терпимо: элемент без videoId или названия пропускается.
 */
internal object YouTubeSearchParser {
    /** Обложка в выдаче 60–120 px; ссылки googleusercontent отдают любой размер по суффиксу. */
    private const val COVER_SIZE = "=w544-h544"

    private val coverSizePattern = Regex("""=w\d+-h\d+""")
    private val durationPattern = Regex("""^\d+(:\d{1,2}){1,2}$""")
    private const val PAGE_TYPE_ARTIST = "MUSIC_PAGE_TYPE_ARTIST"
    private const val PAGE_TYPE_ALBUM = "MUSIC_PAGE_TYPE_ALBUM"
    private const val SEPARATOR = " • "
    private const val MS_PER_SECOND = 1_000L
    private const val SECONDS_PER_UNIT = 60L

    /**
     * Треки из тела ответа.
     *
     * @throws IOException если тело не JSON.
     */
    fun parseTracks(body: String): List<Track> {
        val root = parseJsonOrNull(body) as? JsonObject ?: throw IOException("YouTube search: response is not a JSON object")
        val sections =
            root["contents"].objectOrEmpty["tabbedSearchResultsRenderer"].objectOrEmpty["tabs"].arrayOrEmpty
                .firstOrNull().objectOrEmpty["tabRenderer"].objectOrEmpty["content"].objectOrEmpty["sectionListRenderer"]
                .objectOrEmpty["contents"].arrayOrEmpty
        return sections
            .flatMap { section -> listItems(section.objectOrEmpty) }
            .mapNotNull(::parseTrack)
            .distinctBy { it.id }
    }

    /** Песни из полок страницы исполнителя или его каталога. */
    fun tracksIn(contents: JsonElement?): List<Track> =
        YouTubeArtistParser.renderers(contents, "musicResponsiveListItemRenderer")
            .mapNotNull(::parseTrack).distinctBy(Track::id)

    private fun listItems(section: JsonObject): List<JsonObject> {
        val shelf = section["musicShelfRenderer"].objectOrEmpty["contents"].arrayOrEmpty
        val itemSection = section["itemSectionRenderer"].objectOrEmpty["contents"].arrayOrEmpty
        return (shelf + itemSection).mapNotNull { it.objectOrEmpty["musicResponsiveListItemRenderer"] as? JsonObject }
    }

    private fun parseTrack(renderer: JsonObject): Track? {
        val columns = renderer["flexColumns"].arrayOrEmpty.map { column -> columnRuns(column.objectOrEmpty) }
        val titleRun = columns.firstOrNull()?.firstOrNull() ?: return null
        val title = titleRun.string("text").trim()
        val videoId =
            renderer["playlistItemData"].objectOrEmpty.string("videoId")
                .ifEmpty { titleRun["navigationEndpoint"].objectOrEmpty["watchEndpoint"].objectOrEmpty.string("videoId") }
        if (title.isEmpty() || !YouTubeTrackId.isValidVideoId(videoId)) return null
        val metaColumns = columns.drop(1)
        val metaRuns = metaColumns.flatten()
        return Track(
            id = YouTubeTrackId.of(videoId),
            title = title,
            artists = artists(metaRuns),
            albumId = "",
            durationMs = duration(metaColumns),
            coverUrl = coverUrl(renderer),
            albumTitle = metaRuns.firstOrNull { pageType(it) == PAGE_TYPE_ALBUM }?.string("text")?.trim()?.takeIf(String::isNotBlank),
        )
    }

    private fun columnRuns(column: JsonObject): List<JsonObject> =
        column["musicResponsiveListItemFlexColumnRenderer"].objectOrEmpty["text"].objectOrEmpty["runs"].arrayOrEmpty
            .map { it.objectOrEmpty }

    // Обычно исполнители — ссылки на страницу артиста. У загруженных пользователями треков ссылок нет,
    // тогда исполнитель — первая группа второй строки до разделителя «•».
    private fun artists(runs: List<JsonObject>): List<String> {
        val linked = runs.filter { pageType(it) == PAGE_TYPE_ARTIST }.map { it.string("text").trim() }.filter { it.isNotEmpty() }
        if (linked.isNotEmpty()) return linked
        val firstGroup = runs.joinToString("") { it.string("text") }.substringBefore(SEPARATOR).trim()
        return if (firstGroup.isEmpty() || parseDurationMs(firstGroup) != null) emptyList() else listOf(firstGroup)
    }

    // Длительность — группа строки «исполнитель • альбом • 3:25»; runs не всегда разбиты по группам.
    // Колонки склеиваем через разделитель: иначе «3:25» слипается с «7B plays» из соседней колонки.
    private fun duration(columns: List<List<JsonObject>>): Long =
        columns
            .joinToString(SEPARATOR) { runs -> runs.joinToString("") { it.string("text") } }
            .split(SEPARATOR)
            .asReversed()
            .firstNotNullOfOrNull(::parseDurationMs) ?: 0L

    private fun pageType(run: JsonObject): String =
        run["navigationEndpoint"].objectOrEmpty["browseEndpoint"].objectOrEmpty["browseEndpointContextSupportedConfigs"]
            .objectOrEmpty["browseEndpointContextMusicConfig"].objectOrEmpty.string("pageType")

    private fun coverUrl(renderer: JsonObject): String? {
        val thumbnails: JsonArray =
            renderer["thumbnail"].objectOrEmpty["musicThumbnailRenderer"].objectOrEmpty["thumbnail"].objectOrEmpty["thumbnails"]
                .arrayOrEmpty
        val url = thumbnails.lastOrNull().objectOrEmpty.string("url")
        if (!url.startsWith("https://")) return null
        return coverSizePattern.replace(url, COVER_SIZE)
    }

    /** «3:25» или «1:02:03» в миллисекундах; null, если это не длительность. */
    fun parseDurationMs(text: String): Long? {
        val trimmed = text.trim()
        if (!durationPattern.matches(trimmed)) return null
        val seconds = trimmed.split(':').fold(0L) { total, part -> total * SECONDS_PER_UNIT + part.toLong() }
        return seconds * MS_PER_SECOND
    }
}
