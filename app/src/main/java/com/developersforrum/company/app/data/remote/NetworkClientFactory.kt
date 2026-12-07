package com.developersforrum.company.app.data.remote

import com.developersforrum.company.app.security.DeviceIdentityProvider
import com.example.BuildConfig
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.CertificatePinner
import okhttp3.ConnectionSpec
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.TlsVersion
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit

object NetworkClientFactory {

    val moshi: Moshi by lazy {
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    fun createAuthApi(deviceIdentityProvider: DeviceIdentityProvider): DevHubAuthApi? {
        val rawBaseUrl = BuildConfig.DEVHUB_API_BASE_URL.trim()
        if (rawBaseUrl.isEmpty() || rawBaseUrl == "UNCONFIGURED") return null
        val parsed = rawBaseUrl.toHttpUrlOrNull() ?: return null
        if (!parsed.isHttps) return null

        val spec = ConnectionSpec.Builder(ConnectionSpec.MODERN_TLS)
            .tlsVersions(TlsVersion.TLS_1_3, TlsVersion.TLS_1_2)
            .build()

        val clientBuilder = OkHttpClient.Builder()
            .connectionSpecs(listOf(spec))
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .addInterceptor(Interceptor { chain ->
                val req = chain.request().newBuilder()
                    .header("X-Device-Id", deviceIdentityProvider.getStableDeviceIdHash())
                    .header("X-App-Package", "com.developersforrum.company.app")
                    .header("Cache-Control", "no-store")
                    .build()
                chain.proceed(req)
            })

        val certPin = BuildConfig.DEVHUB_CERT_PIN_SHA256.trim()
        if (certPin.startsWith("sha256/")) {
            clientBuilder.certificatePinner(
                CertificatePinner.Builder()
                    .add(parsed.host, certPin)
                    .build()
            )
        }

        if (BuildConfig.DEBUG) {
            val logger = HttpLoggingInterceptor().apply {
                level = HttpLoggingInterceptor.Level.BASIC
                redactHeader("Authorization")
            }
            clientBuilder.addInterceptor(logger)
        }

        return Retrofit.Builder()
            .baseUrl(if (rawBaseUrl.endsWith("/")) rawBaseUrl else "$rawBaseUrl/")
            .client(clientBuilder.build())
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(DevHubAuthApi::class.java)
    }
}
