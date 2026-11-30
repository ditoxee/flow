package dev.yclient.app.playback.auto

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtworkUrisTest {
    @Test
    fun acceptsCatalogArtworkHosts() {
        assertTrue(ArtworkUris.isAllowed("https://avatars.mds.yandex.net/get-music-content/1/cover/400x400"))
        assertTrue(ArtworkUris.isAllowed("https://avatars.yandex.net/get-music-content/1/cover/400x400"))
        assertTrue(ArtworkUris.isAllowed("https://lh3.googleusercontent.com/cover=w400-h400"))
        assertTrue(ArtworkUris.isAllowed("https://i.ytimg.com/vi/6Ea6eoC2KbI/mqdefault.jpg"))
    }

    @Test
    fun rejectsUnapprovedArtworkRequests() {
        assertFalse(ArtworkUris.isAllowed("http://avatars.yandex.net/cover"))
        assertFalse(ArtworkUris.isAllowed("https://avatars.yandex.net.example.org/cover"))
        assertFalse(ArtworkUris.isAllowed("https://avatars.yandex.net@localhost/cover"))
        assertFalse(ArtworkUris.isAllowed("https://user:secret@avatars.yandex.net/cover"))
        assertFalse(ArtworkUris.isAllowed("https://avatars.yandex.net:444/cover"))
        assertFalse(ArtworkUris.isAllowed("file:///data/private/cover"))
    }
}
