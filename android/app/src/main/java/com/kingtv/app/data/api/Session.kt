package com.kingtv.app.data.api

import android.content.Context
import com.kingtv.app.BuildConfig
import com.kingtv.app.data.TokenManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.runBlocking
import okhttp3.Authenticator
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.Route
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

/** Guarda la cookie de renovacion para que la sesion sobreviva al cerrar la app. */
@Singleton
class SessionCookieJar @Inject constructor(
    @ApplicationContext context: Context
) : CookieJar {
    private val prefs = context.getSharedPreferences("kingtv_session", Context.MODE_PRIVATE)

    private fun isServer(url: HttpUrl) = url.host == BuildConfig.SERVER_URL.toHttpUrl().host

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        if (!isServer(url)) return
        val cookie = cookies.firstOrNull { it.name == "refresh_token" } ?: return
        if (cookie.value.isEmpty()) {
            prefs.edit().remove("refresh").commit()
        } else {
            prefs.edit().putString("refresh", cookie.value).commit()
        }
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        if (!isServer(url) || !url.isHttps || !url.encodedPath.contains("/auth/")) return emptyList()
        val value = prefs.getString("refresh", null) ?: return emptyList()
        return listOf(
            Cookie.Builder().name("refresh_token").value(value)
                .hostOnlyDomain(url.host).path("/api").secure().httpOnly().build()
        )
    }
}

/** Cuando el token de 15 minutos vence, pide otro y repite la peticion. */
@Singleton
class TokenAuthenticator @Inject constructor(
    private val tokenManager: TokenManager,
    private val authInterceptor: AuthInterceptor,
    private val cookieJar: SessionCookieJar
) : Authenticator {
    override fun authenticate(route: Route?, response: Response): Request? {
        val request = response.request
        val path = request.url.encodedPath
        if (request.url.host != BuildConfig.SERVER_URL.toHttpUrl().host) return null
        if (path.endsWith("/auth/login") || path.endsWith("/auth/refresh") || path.endsWith("/auth/logout")) return null
        if (response.priorResponse != null) return null

        synchronized(this) {
            val current = runBlocking { tokenManager.getToken().firstOrNull() } ?: return null
            val sent = request.header("Authorization")?.removePrefix("Bearer ")
            val token = (if (sent != current) current else refresh()) ?: return null
            return request.newBuilder().header("Authorization", "Bearer $token").build()
        }
    }

    private fun refresh(): String? {
        val client = OkHttpClient.Builder().cookieJar(cookieJar).build()
        val request = Request.Builder()
            .url("${BuildConfig.SERVER_URL}/api/v1/auth/refresh")
            .post("".toRequestBody())
            .build()
        return try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val body = response.body?.string() ?: return null
                val token = JSONObject(body).getJSONObject("data").getString("access_token")
                runBlocking {
                    tokenManager.saveToken(token)
                    authInterceptor.updateCachedCredentials()
                }
                token
            }
        } catch (e: Exception) {
            null
        }
    }
}
