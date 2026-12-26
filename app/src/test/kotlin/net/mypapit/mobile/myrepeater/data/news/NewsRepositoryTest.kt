package net.mypapit.mobile.myrepeater.data.news

import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class NewsRepositoryTest {

    @get:Rule
    val folder = TemporaryFolder()

    private var now = 1_800_000_000_000L
    private var requests = 0
    private var status = 200
    private var reply = feed("first")

    private fun feed(title: String) = "<rss><channel><item><title>$title</title></item></channel></rss>"

    private val http = OkHttpClient.Builder().addInterceptor { chain ->
        requests++
        Response.Builder()
            .request(chain.request())
            .protocol(Protocol.HTTP_1_1)
            .code(status)
            .message("")
            .body(reply.toResponseBody("application/rss+xml".toMediaType()))
            .build()
    }.build()

    private val repository by lazy { NewsRepository(http, folder.root) { now } }

    private fun load() = runBlocking { repository.load() }
    private fun NewsSnapshot.titles() = items.map { it.title }

    @Test
    fun `the server is asked again only after six hours`() {
        assertEquals(listOf("first"), load().titles())
        reply = feed("second")
        now += NewsRepository.MAX_AGE_MS - 1000
        assertEquals(listOf("first"), load().titles())
        assertEquals(1, requests)
        now += 1000
        assertEquals(listOf("second"), load().titles())
        assertEquals(2, requests)
    }

    @Test
    fun `a failed or unreadable download keeps the saved copy`() {
        load()
        now += NewsRepository.MAX_AGE_MS
        status = 503
        assertEquals(NewsSnapshot(runBlocking { repository.saved() }!!, failed = true), load())
        status = 200
        reply = "<html/>"
        assertEquals(listOf("first"), load().titles())
        assertEquals(true, load().failed)
    }

    @Test
    fun `with nothing saved a failure gives an empty list`() {
        status = 404
        assertEquals(NewsSnapshot(emptyList(), failed = true), load())
    }
}
