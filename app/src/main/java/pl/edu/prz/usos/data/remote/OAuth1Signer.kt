package pl.edu.prz.usos.data.remote

import android.content.Context
import android.content.SharedPreferences
import pl.edu.prz.usos.BuildConfig
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Base64
import java.util.UUID
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

object OAuth1Signer {

    fun percentEncode(value: String): String {
        return URLEncoder.encode(value, StandardCharsets.UTF_8.name())
            .replace("+", "%20")
            .replace("*", "%2A")
            .replace("%7E", "~")
    }

    fun buildAuthorizationHeader(
        method: String,
        baseUrl: String,
        queryParams: Map<String, String>,
        consumerKey: String,
        consumerSecret: String,
        token: String? = null,
        tokenSecret: String? = null,
        extraOAuthParams: Map<String, String> = emptyMap()
    ): String {
        val oauthParams = linkedMapOf(
            "oauth_consumer_key" to consumerKey,
            "oauth_nonce" to UUID.randomUUID().toString().replace("-", ""),
            "oauth_signature_method" to "HMAC-SHA1",
            "oauth_timestamp" to (System.currentTimeMillis() / 1000L).toString(),
            "oauth_version" to "1.0"
        )
        if (!token.isNullOrBlank()) {
            oauthParams["oauth_token"] = token
        }
        oauthParams.putAll(extraOAuthParams)

        val allParams = mutableListOf<Pair<String, String>>()
        queryParams.forEach { (k, v) -> allParams.add(percentEncode(k) to percentEncode(v)) }
        oauthParams.forEach { (k, v) -> allParams.add(percentEncode(k) to percentEncode(v)) }

        allParams.sortWith(compareBy({ it.first }, { it.second }))
        val paramString = allParams.joinToString("&") { "${it.first}=${it.second}" }

        val baseString = listOf(
            method.uppercase(),
            percentEncode(baseUrl),
            percentEncode(paramString)
        ).joinToString("&")

        val signingKey = "${percentEncode(consumerSecret)}&${percentEncode(tokenSecret ?: "")}"
        val mac = Mac.getInstance("HmacSHA1")
        mac.init(SecretKeySpec(signingKey.toByteArray(StandardCharsets.UTF_8), "HmacSHA1"))
        val rawSig = mac.doFinal(baseString.toByteArray(StandardCharsets.UTF_8))
        val signature = Base64.getEncoder().encodeToString(rawSig)

        oauthParams["oauth_signature"] = signature
        return "OAuth " + oauthParams.entries.joinToString(", ") { (k, v) ->
            "${percentEncode(k)}=\"${percentEncode(v)}\""
        }
    }
}

class AuthPreferences(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("usos_prz_auth", Context.MODE_PRIVATE)

    var baseUrl: String
        get() = prefs.getString("base_url", DEFAULT_PRZ_USOS_API) ?: DEFAULT_PRZ_USOS_API
        set(value) = prefs.edit().putString("base_url", value.trim().trimEnd('/')).apply()

    var consumerKey: String
        get() = prefs.getString("consumer_key", null)?.takeIf { it.isNotBlank() }
            ?: BuildConfig.DEFAULT_USOS_CONSUMER_KEY
        set(value) = prefs.edit().putString("consumer_key", value.trim()).apply()

    var consumerSecret: String
        get() = prefs.getString("consumer_secret", null)?.takeIf { it.isNotBlank() }
            ?: BuildConfig.DEFAULT_USOS_CONSUMER_SECRET
        set(value) = prefs.edit().putString("consumer_secret", value.trim()).apply()

    var requestToken: String
        get() = prefs.getString("request_token", "") ?: ""
        set(value) = prefs.edit().putString("request_token", value).apply()

    var requestTokenSecret: String
        get() = prefs.getString("request_token_secret", "") ?: ""
        set(value) = prefs.edit().putString("request_token_secret", value).apply()

    var accessToken: String
        get() = prefs.getString("access_token", "") ?: ""
        set(value) = prefs.edit().putString("access_token", value).apply()

    var accessTokenSecret: String
        get() = prefs.getString("access_token_secret", "") ?: ""
        set(value) = prefs.edit().putString("access_token_secret", value).apply()

    var icalUrl: String
        get() = prefs.getString("ical_url", "") ?: ""
        set(value) = prefs.edit().putString("ical_url", value.trim()).apply()

    val isLoggedIn: Boolean
        get() = consumerKey.isNotBlank() && consumerSecret.isNotBlank() &&
            accessToken.isNotBlank() && accessTokenSecret.isNotBlank()

    fun logout() {
        prefs.edit()
            .remove("request_token")
            .remove("request_token_secret")
            .remove("access_token")
            .remove("access_token_secret")
            .apply()
    }

    companion object {
        const val DEFAULT_PRZ_USOS_API = "https://usosapps.prz.edu.pl"
        const val OAUTH_CALLBACK = "usosprz://oauth/callback"
    }
}
