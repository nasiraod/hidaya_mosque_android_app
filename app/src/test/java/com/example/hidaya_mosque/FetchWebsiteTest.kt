package com.example.hidaya_mosque

import org.junit.Test
import java.net.HttpURLConnection
import java.net.URL
import javax.net.ssl.*
import java.security.SecureRandom
import java.security.cert.X509Certificate

class FetchWebsiteTest {

    @Test
    fun verifyRangeApi() {
        val startDate = "2026-07-01"
        val endDate = "2026-07-07"
        val url = "https://iqama.theisbc.ca/api/v1/schedule?start_date=$startDate&end_date=$endDate"
        
        val content = fetchRawHtml(url) ?: "FAILED"
        
        assert(false) { "RANGE_FETCH_RESULT\nURL: $url\nCONTENT:\n$content\nEND_RANGE_FETCH" }
    }

    private fun fetchRawHtml(urlStr: String): String? {
        var connection: HttpURLConnection? = null
        return try {
            val url = URL(urlStr)
            connection = url.openConnection() as HttpURLConnection
            if (connection is HttpsURLConnection) {
                connection.sslSocketFactory = getUnsafeSSLSocketFactory()
                connection.hostnameVerifier = HostnameVerifier { _, _ -> true }
            }
            connection.apply {
                connectTimeout = 8000
                readTimeout = 8000
                setRequestProperty("User-Agent", "Mozilla/5.0")
            }
            if (connection.responseCode == HttpURLConnection.HTTP_OK) {
                connection.inputStream.bufferedReader().use { it.readText() }
            } else "Status: ${connection.responseCode}"
        } catch (e: Exception) { "Error: ${e.message}" }
        finally { connection?.disconnect() }
    }

    private fun getUnsafeSSLSocketFactory(): SSLSocketFactory {
        val trustAllCerts = arrayOf<TrustManager>(object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) {}
            override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {}
            override fun getAcceptedIssuers(): Array<X509Certificate> = arrayOf()
        })
        val sslContext = SSLContext.getInstance("SSL")
        sslContext.init(null, trustAllCerts, SecureRandom())
        return sslContext.socketFactory
    }
}
