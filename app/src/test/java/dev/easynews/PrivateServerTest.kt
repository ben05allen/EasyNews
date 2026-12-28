package dev.easynews

import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.security.KeyStore
import java.security.cert.CertificateFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

class PrivateServerTest {
    @Test fun loadsPrivateFeedWithBundledCertificate() {
        assumeTrue(System.getenv("EASY_NEWS_PRIVATE") == "1")
        val state = File(System.getProperty("user.home"), ".local/share/easynews")
        val host = state.resolve("server.env").readLines()
            .single { it.startsWith("SERVER_IP=") }.substringAfter('=')
        val address = serverAddress(host)
        val certificate = state.resolve("android-res/raw/easynews_server.crt").inputStream().use {
            CertificateFactory.getInstance("X.509").generateCertificate(it)
        }
        val store = KeyStore.getInstance(KeyStore.getDefaultType()).apply {
            load(null, null)
            setCertificateEntry("server", certificate)
        }
        val trust = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
            .apply { init(store) }.trustManagers.single() as X509TrustManager
        val tls = SSLContext.getInstance("TLS").apply { init(null, arrayOf(trust), null) }
        val client = OkHttpClient.Builder().sslSocketFactory(tls.socketFactory, trust).build()
        val stories = runBlocking { NewsSource(client).articles(address) }
        assertEquals(12, stories.size)
        assertTrue(stories.all { "<p>" in it.body && "<rt>" in it.body })
    }
}
