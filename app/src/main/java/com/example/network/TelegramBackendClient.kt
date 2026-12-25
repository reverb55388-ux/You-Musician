package com.example.network

import com.squareup.moshi.Moshi
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit

object TelegramBackendClient {

    private val moshi: Moshi = Moshi.Builder().build()

    fun create(baseUrl: String, clientKey: String): TelegramBackendApi {
        val validation = SecurityValidator.validateBackendBaseUrl(baseUrl)
        val safeBase = when (validation) {
            is UrlValidationResult.Valid -> validation.normalizedUrl + "/"
            is UrlValidationResult.Invalid -> throw IllegalArgumentException(validation.reason)
        }

        val okHttp = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val reqBuilder = chain.request().newBuilder()
                    .header("Accept", "application/json")
                if (clientKey.isNotBlank()) {
                    reqBuilder.header("X-Client-Key", clientKey.trim())
                }
                chain.proceed(reqBuilder.build())
            }
            .build()

        return Retrofit.Builder()
            .baseUrl(safeBase)
            .client(okHttp)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(TelegramBackendApi::class.java)
    }
}
