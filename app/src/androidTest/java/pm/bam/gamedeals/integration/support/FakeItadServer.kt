package pm.bam.gamedeals.integration.support

import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.client.request.forms.FormDataContent
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import pm.bam.gamedeals.remote.itad.auth.oauth.AuthBrowserLauncher
import pm.bam.gamedeals.remote.itad.auth.oauth.AuthRedirectResult
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

/**
 * IsThereAnyDeal for journey tests: the app's real ITAD clients talk to this through a Ktor MockEngine, so sign-in,
 * parsing, syncing and the screens all run their production code. It answers 404 to anything a test hasn't set a reply
 * for, which is what every other device test expects of ITAD. It lives for the whole test process, so each journey
 * calls [reset] before and after itself.
 */
object FakeItadServer {

    private val replies = ConcurrentHashMap<String, (HttpRequestData) -> String?>()

    /** Every request the app made, in order. */
    val requests: MutableList<HttpRequestData> = CopyOnWriteArrayList()

    @Volatile
    var offline = false

    fun reply(method: HttpMethod, path: String, json: String) {
        replies[key(method, path)] = { json }
    }

    /** A reply worked out from each request (by its query, say); null answers 404. */
    fun reply(method: HttpMethod, path: String, json: (HttpRequestData) -> String?) {
        replies[key(method, path)] = json
    }

    fun reset() {
        replies.clear()
        requests.clear()
        offline = false
    }

    fun MockRequestHandleScope.handle(request: HttpRequestData): HttpResponseData {
        requests += request
        if (offline) throw java.io.IOException("offline")
        val body = replies[key(request.method, request.url.encodedPath)]?.invoke(request) ?: return respondError(HttpStatusCode.NotFound)
        return respond(body, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
    }

    /** The form fields the app posted to [path], from the last such request. */
    fun formSentTo(path: String): Map<String, String> {
        val body = requests.last { it.url.encodedPath == path }.body as FormDataContent
        return body.formData.names().associateWith { body.formData[it].orEmpty() }
    }

    private fun key(method: HttpMethod, path: String) = "${method.value} $path"

    /** A signed-in account called [username] whose waitlist holds [waitlist] (id to title), with nothing else on it. */
    fun signedInAccount(username: String, waitlist: Map<String, String>) {
        reply(HttpMethod.Post, "/oauth/token/", """{"access_token":"journey-access","token_type":"Bearer","expires_in":3600,"refresh_token":"journey-refresh"}""")
        reply(HttpMethod.Get, "/user/info/v2", """{"username":"$username"}""")
        reply(HttpMethod.Get, "/waitlist/games/v1", waitlist.entries.joinToString(",", "[", "]") { (id, title) ->
            """{"id":"$id","title":"$title","type":"game","added":"${now()}"}"""
        })
        reply(HttpMethod.Get, "/collection/games/v1", "[]")
        reply(HttpMethod.Get, "/ignored/games/v1", "[]")
        reply(HttpMethod.Get, "/notifications/v1", "[]")
    }

    /** ITAD's shop list: Steam only, the shop every price here is at. */
    fun shops() {
        reply(HttpMethod.Get, "/service/shops/v1", """[{"id":61,"title":"Steam","deals":1000,"games":1000,"update":"${now()}"}]""")
    }

    /** ITAD's page for each game in [titles] (id to title), answered by the request's `id`. */
    fun gameInfo(titles: Map<String, String>) {
        reply(HttpMethod.Get, "/games/info/v2") { request ->
            val id = request.url.parameters["id"]
            titles[id]?.let { title -> """{"id":"$id","slug":"${title.lowercase()}","title":"$title","type":"game","mature":false,"assets":{}}""" }
        }
    }

    /** ITAD's current best price for [gameId]: [price] at [shop], down from [regular], in US dollars. */
    fun bestPrice(gameId: String, shop: String, price: Double, regular: Double, cut: Int) {
        reply(
            HttpMethod.Post, "/games/prices/v3",
            """[{"id":"$gameId","historyLow":{"all":${usd(price)}},"deals":[{"shop":{"id":61,"name":"$shop"},"price":${usd(price)},
                |"regular":${usd(regular)},"cut":$cut,"url":"https://itad.link/$gameId"}]}]""".trimMargin(),
        )
    }

    fun usd(amount: Double) = """{"amount":$amount,"amountInt":${Math.round(amount * 100)},"currency":"USD"}"""

    fun now(): String = OffsetDateTime.now(ZoneOffset.UTC).withNano(0).toString()
}

/** The sign-in browser: approves at once, echoing the authorize URL's `state` as ITAD would. */
object FakeItadBrowser : AuthBrowserLauncher {
    override suspend fun authorize(authorizeUrl: String, redirectScheme: String): AuthRedirectResult =
        AuthRedirectResult.Success(code = CODE, state = authorizeUrl.substringAfter("state=").substringBefore("&"))

    const val CODE = "journey-code"
}
