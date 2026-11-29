package com.xxxx.emby_tv.data.remote

import okhttp3.OkHttpClient
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Test

class TrustAllCertificatesTest {

    @Test
    fun `trust all config accepts mismatched hostname`() {
        val builder = OkHttpClient.Builder()

        TrustAllCertificates.applyTo(builder)

        val client = builder.build()
        assertTrue(client.hostnameVerifier.verify("not-the-server.example", null))
    }

    @Test
    fun `trust all config installs non-default ssl socket factory`() {
        val builder = OkHttpClient.Builder()

        TrustAllCertificates.applyTo(builder)

        assertNotSame(OkHttpClient().sslSocketFactory, builder.build().sslSocketFactory)
    }
}
