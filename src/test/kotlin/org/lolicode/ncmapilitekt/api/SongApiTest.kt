package org.lolicode.ncmapilitekt.api

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import org.lolicode.ncmapilitekt.NeteaseClient
import org.lolicode.ncmapilitekt.model.ApiResult
import org.lolicode.ncmapilitekt.model.BaseResponse
import org.lolicode.ncmapilitekt.model.Privilege
import org.lolicode.ncmapilitekt.model.Song
import org.lolicode.ncmapilitekt.model.SongUrl
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

internal class SongApiTest {

    @Test
    fun `merges detached privileges into songs by id`() {
        val raw = """
            {
              "code": 200,
              "songs": [
                { "id": 101, "name": "alpha" },
                { "id": 202, "name": "beta" }
              ],
              "privileges": [
                { "id": 202, "fee": 8, "pl": 320000 },
                { "id": 101, "fee": 1, "pl": 128000 }
              ]
            }
        """.trimIndent()

        val result = NeteaseClient().parseResponse<SongDetailResponseStub>(raw)

        assertTrue(result is ApiResult.Success)
        val songs = mergeSongPrivileges(result.data.songs, result.data.privileges)

        assertEquals(2, songs.size)
        assertEquals("101", songs[0].id)
        assertEquals(1, songs[0].privilege?.fee)
        assertEquals(128000, songs[0].privilege?.pl)
        assertEquals("202", songs[1].id)
        assertEquals(8, songs[1].privilege?.fee)
        assertEquals(320000, songs[1].privilege?.pl)
    }

    @Test
    fun `keeps inline privilege when detached list has no match`() {
        val existingPrivilege = Privilege(id = "101", fee = 4, pl = 192000)
        val songs = mergeSongPrivileges(
            songs = listOf(
                Song(id = "101", name = "alpha", privilege = existingPrivilege),
                Song(id = "202", name = "beta")
            ),
            privileges = listOf(Privilege(id = "303", fee = 16, pl = 999000))
        )

        assertEquals(existingPrivilege, songs[0].privilege)
        assertNull(songs[1].privilege)
    }

    @Test
    fun `buildCookieMap includes default client cookies for lufs normalization`() {
        val client = NeteaseClient()
        val buildCookieMapMethod = client.javaClass.getDeclaredMethod("buildCookieMap").apply {
            isAccessible = true
        }
        @Suppress("UNCHECKED_CAST")
        val cookies = buildCookieMapMethod.invoke(client) as Map<String, String>

        assertEquals("pc", cookies["os"])
        assertEquals("3.1.17.204416", cookies["appver"])
        assertEquals("Microsoft-Windows-10-Professional-build-19045-64bit", cookies["osver"])
        assertEquals("netease", cookies["channel"])
    }

    @Test
    fun `parses expi field from song url payload`() {
        val raw = """
            {
              "code": 200,
              "data": [
                { "id": 101, "url": "https://music.example/101.mp3", "expi": 1200 }
              ]
            }
        """.trimIndent()

        val result = NeteaseClient().parseResponse<SongUrlResponseStub>(raw)

        assertTrue(result is ApiResult.Success)
        assertEquals(1200L, result.data.data?.single()?.expi)
    }

    @Serializable
    private class SongUrlResponseStub : BaseResponse() {
        @SerialName("data") var data: List<SongUrl>? = null
    }

    @Serializable
    private class SongDetailResponseStub : BaseResponse() {
        @SerialName("songs") var songs: List<Song>? = null
        @SerialName("privileges") var privileges: List<Privilege>? = null
    }
}
