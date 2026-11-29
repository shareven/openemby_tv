package com.xxxx.emby_tv.data.remote

import okhttp3.OkHttpClient
import java.security.cert.X509Certificate
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

/**
 * 用户显式开启“信任所有 SSL 证书”时使用的 TLS 配置。
 *
 * 注意：这会同时跳过证书链校验和域名校验，存在中间人攻击风险。
 * 仅用于老设备缺少 Let's Encrypt 根证书、或服务器使用自签名证书等场景。
 */
object TrustAllCertificates {
    private val trustManager = object : X509TrustManager {
        override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
        override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
        override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
    }

    fun applyTo(builder: OkHttpClient.Builder) {
        val sslContext = SSLContext.getInstance("TLS")
        sslContext.init(null, arrayOf<TrustManager>(trustManager), null)
        builder.sslSocketFactory(sslContext.socketFactory, trustManager)
        builder.hostnameVerifier { _, _ -> true }
    }
}
