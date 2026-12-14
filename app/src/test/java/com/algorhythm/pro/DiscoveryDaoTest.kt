package com.algorhythm.pro

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.algorhythm.pro.data.AppDatabase
import com.algorhythm.pro.model.UserDiscovery
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DiscoveryDaoTest {

    private lateinit var database: AppDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    private fun discovery(
        id: String,
        title: String,
        artist: String,
        genre: String = "",
        timestamp: Long = System.currentTimeMillis()
    ) = UserDiscovery(trackId = id, title = title, artist = artist, genre = genre, timestamp = timestamp)

    @Test
    fun `inserts and observes latest`() = runTest {
        val dao = database.discoveryDao()
        dao.insertDiscovery(discovery("t1", "Old Song", "A", timestamp = 1000L))
        dao.insertDiscovery(discovery("t2", "New Song", "B", timestamp = 2000L))

        val latest = dao.observeLatest().first()
        assertEquals("New Song", latest?.title)
        assertEquals("B", latest?.artist)
    }

    @Test
    fun `favorite toggle and filter work`() = runTest {
        val dao = database.discoveryDao()
        dao.insertDiscovery(discovery("f1", "Kept", "A"))
        dao.insertDiscovery(discovery("f2", "Dropped", "B"))

        val first = dao.observeAll().first().first { it.trackId == "f1" }
        dao.setFavorite(first.id, true)

        val favorites = dao.observeFavorites().first()
        assertEquals(1, favorites.size)
        assertEquals("f1", favorites.first().trackId)
        assertTrue(favorites.first().favorite)

        dao.setFavorite(first.id, false)
        assertTrue(dao.observeFavorites().first().isEmpty())
    }

    @Test
    fun `search matches title artist and genre`() = runTest {
        val dao = database.discoveryDao()
        dao.insertDiscovery(discovery("t1", "Nightcall", "Kavinsky", genre = "Synthwave"))
        dao.insertDiscovery(discovery("t2", "Blue Monday", "New Order", genre = "Post-punk"))

        val byTitle = dao.search("night").first()
        assertEquals(1, byTitle.size)
        assertEquals("Nightcall", byTitle.first().title)

        val byArtist = dao.search("order").first()
        assertEquals(1, byArtist.size)
        assertEquals("Blue Monday", byArtist.first().title)

        val byGenre = dao.search("synth").first()
        assertEquals(1, byGenre.size)
        assertEquals("Kavinsky", byGenre.first().artist)
    }

    @Test
    fun `deletes by id and clears all`() = runTest {
        val dao = database.discoveryDao()
        val firstId = dao.insertDiscovery(discovery("t1", "One", "A")).toInt()
        dao.insertDiscovery(discovery("t2", "Two", "B"))

        dao.deleteDiscoveryById(firstId)
        assertEquals(1, dao.getAllOnce().size)
        assertEquals("Two", dao.getAllOnce().first().title)

        dao.clearAll()
        assertTrue(dao.getAllOnce().isEmpty())
    }
}
