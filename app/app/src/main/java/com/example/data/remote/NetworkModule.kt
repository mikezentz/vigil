package com.example.data.remote

import com.example.data.remote.api.ArxivApi
import com.example.data.remote.api.CisaKevApi
import com.example.data.remote.api.GdeltDocApi
import com.example.data.remote.api.HuggingFaceApi
import com.example.data.remote.api.ManifoldMarketsApi
import com.example.data.remote.api.FaaTfrApi
import com.example.data.remote.api.NasaEonetApi
import com.example.data.remote.api.NoaaSwpcApi
import com.example.data.remote.api.NwsAlertsApi
import com.example.data.remote.api.OpenMeteoAirQualityApi
import com.example.data.remote.api.OpenMeteoForecastApi
import com.example.data.remote.api.OpenMeteoGeocodingApi
import com.example.data.remote.api.OverpassApi
import com.example.data.remote.api.StatuspageApi
import com.example.data.remote.api.UsgsEarthquakeApi
import com.example.domain.util.PrivacyRequestSanitizer
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.CookieJar
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit

object NetworkModule {

    private const val ANONYMOUS_USER_AGENT = "Vigil/1.0 (read-only)"

    private val moshi: Moshi by lazy {
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    /**
     * Strictly enforces request-only read-only GET/HEAD traffic with zero cookies,
     * zero auth/tracking headers, and no device or user identifiers.
     */
    private val readOnlyPrivacyInterceptor = Interceptor { chain ->
        val original = chain.request()
        PrivacyRequestSanitizer.validateReadOnlyMethod(original.method)
        PrivacyRequestSanitizer.validateRequestHost(original.url.host)

        val sanitized = original.newBuilder()
            .removeHeader("Cookie")
            .removeHeader("Authorization")
            .removeHeader("Referer")
            .removeHeader("Origin")
            .removeHeader("X-Requested-With")
            .removeHeader("X-Forwarded-For")
            .header("User-Agent", ANONYMOUS_USER_AGENT)
            .header("Accept", "application/json, application/geo+json")
            .header("DNT", "1")
            .build()
        chain.proceed(sanitized)
    }

    private val readOnlyTilePrivacyInterceptor = Interceptor { chain ->
        val original = chain.request()
        PrivacyRequestSanitizer.validateReadOnlyMethod(original.method)
        PrivacyRequestSanitizer.validateRequestHost(original.url.host)

        val sanitized = original.newBuilder()
            .removeHeader("Cookie")
            .removeHeader("Authorization")
            .removeHeader("Referer")
            .removeHeader("Origin")
            .header("User-Agent", ANONYMOUS_USER_AGENT)
            .header("DNT", "1")
            .build()
        chain.proceed(sanitized)
    }

    private val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .cookieJar(CookieJar.NO_COOKIES)
            .cache(null)
            .addInterceptor(readOnlyPrivacyInterceptor)
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    /**
     * The shared privacy-enforcing client. Exposed for the Blitzortung WebSocket:
     * a WS upgrade is a GET, so it passes the read-only interceptor unchanged.
     */
    val privacyOkHttpClient: OkHttpClient
        get() = okHttpClient

    /** Overpass public endpoints can take ~40 s; give them a longer read window. */
    private val overpassClient: OkHttpClient by lazy {
        okHttpClient.newBuilder()
            .readTimeout(45, TimeUnit.SECONDS)
            .build()
    }

    val tileClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .cookieJar(CookieJar.NO_COOKIES)
            .cache(null)
            .addInterceptor(readOnlyTilePrivacyInterceptor)
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .build()
    }

    private fun buildRetrofit(baseUrl: String, client: OkHttpClient = okHttpClient): Retrofit =
        Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()

    val forecastApi: OpenMeteoForecastApi by lazy {
        buildRetrofit("https://api.open-meteo.com/").create(OpenMeteoForecastApi::class.java)
    }

    val airQualityApi: OpenMeteoAirQualityApi by lazy {
        buildRetrofit("https://air-quality-api.open-meteo.com/").create(OpenMeteoAirQualityApi::class.java)
    }

    val geocodingApi: OpenMeteoGeocodingApi by lazy {
        buildRetrofit("https://geocoding-api.open-meteo.com/").create(OpenMeteoGeocodingApi::class.java)
    }

    val usgsApi: UsgsEarthquakeApi by lazy {
        buildRetrofit("https://earthquake.usgs.gov/").create(UsgsEarthquakeApi::class.java)
    }

    val nwsApi: NwsAlertsApi by lazy {
        buildRetrofit("https://api.weather.gov/").create(NwsAlertsApi::class.java)
    }

    val eonetApi: NasaEonetApi by lazy {
        buildRetrofit("https://eonet.gsfc.nasa.gov/").create(NasaEonetApi::class.java)
    }

    val swpcApi: NoaaSwpcApi by lazy {
        buildRetrofit("https://services.swpc.noaa.gov/").create(NoaaSwpcApi::class.java)
    }

    val cisaKevApi: CisaKevApi by lazy {
        buildRetrofit("https://www.cisa.gov/").create(CisaKevApi::class.java)
    }

    val cloudflareStatusApi: StatuspageApi by lazy {
        buildRetrofit("https://www.cloudflarestatus.com/").create(StatuspageApi::class.java)
    }

    val githubStatusApi: StatuspageApi by lazy {
        buildRetrofit("https://www.githubstatus.com/").create(StatuspageApi::class.java)
    }

    val gdeltApi: GdeltDocApi by lazy {
        buildRetrofit("https://api.gdeltproject.org/").create(GdeltDocApi::class.java)
    }

    val manifoldApi: ManifoldMarketsApi by lazy {
        buildRetrofit("https://api.manifold.markets/").create(ManifoldMarketsApi::class.java)
    }

    val huggingFaceApi: HuggingFaceApi by lazy {
        buildRetrofit("https://huggingface.co/").create(HuggingFaceApi::class.java)
    }

    val arxivApi: ArxivApi by lazy {
        buildRetrofit("https://export.arxiv.org/").create(ArxivApi::class.java)
    }

    val faaTfrApi: FaaTfrApi by lazy {
        buildRetrofit("https://tfr.faa.gov/").create(FaaTfrApi::class.java)
    }

    val overpassApi: OverpassApi by lazy {
        buildRetrofit("https://overpass-api.de/", overpassClient).create(OverpassApi::class.java)
    }

    val overpassFallbackApi: OverpassApi by lazy {
        buildRetrofit("https://overpass.private.coffee/", overpassClient).create(OverpassApi::class.java)
    }
}
