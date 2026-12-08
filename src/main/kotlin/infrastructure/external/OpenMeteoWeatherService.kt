package infrastructure.external

import application.services.ExternalServiceUnavailable
import application.services.WeatherService
import com.fasterxml.jackson.databind.ObjectMapper
import domain.trailinformation.TrailRepository
import java.io.IOException
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.time.LocalDate

class OpenMeteoWeatherService(
    private val trails: TrailRepository,
    private val json: ObjectMapper,
    private val endpoint: String,
    private val http: HttpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build(),
) : WeatherService {
    override fun forecast(trailId: String, date: LocalDate): String? {
        val trail = trails.findById(trailId) ?: return null
        val latitude = trail.latitude ?: return null
        val longitude = trail.longitude ?: return null
        val separator = if ('?' in endpoint) '&' else '?'
        val url = "$endpoint${separator}latitude=$latitude&longitude=$longitude" +
            "&daily=rain_sum,showers_sum,snowfall_sum,weather_code&timezone=America%2FToronto" +
            "&start_date=$date&end_date=$date"
        try {
            val request = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(5)).GET().build()
            val response = http.send(request, HttpResponse.BodyHandlers.ofString())
            if (response.statusCode() != 200) throw ExternalServiceUnavailable("Weather")
            val daily = json.readTree(response.body())?.path("daily") ?: throw ExternalServiceUnavailable("Weather")
            val dates = daily.path("time").map { it.asText() }
            val index = dates.indexOf(date.toString())
            if (index < 0) throw ExternalServiceUnavailable("Weather")
            fun value(name: String): Double {
                val node = daily.path(name).path(index)
                if (!node.isNumber || !node.asDouble().isFinite()) throw ExternalServiceUnavailable("Weather")
                return node.asDouble()
            }
            val code = value("weather_code").toInt()
            val rain = value("rain_sum") + value("showers_sum") > 0 || code in setOf(51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 80, 81, 82, 95, 96, 99)
            val snow = value("snowfall_sum") > 0 || code in setOf(71, 73, 75, 77, 85, 86)
            return when {
                rain && snow -> "rain and snow"
                rain -> "rain"
                snow -> "snow"
                else -> "dry"
            }
        } catch (_: IOException) {
            throw ExternalServiceUnavailable("Weather")
        } catch (_: IllegalArgumentException) {
            throw ExternalServiceUnavailable("Weather")
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            throw ExternalServiceUnavailable("Weather")
        }
    }
}
