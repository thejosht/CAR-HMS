package infrastructure

import application.services.ExternalServiceUnavailable
import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import com.sun.net.httpserver.HttpServer
import contracts.StubHikerRepository
import contracts.StubTrailRepository
import domain.hikermanagement.Hiker
import domain.hikermanagement.LiabilityWaiver
import domain.hikermanagement.Profile
import domain.notifications.Notification
import domain.shared.RequestRejected
import infrastructure.external.NccTrailSnapshot
import infrastructure.external.OpenMeteoWeatherService
import infrastructure.external.SmtpEmailService
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.mockito.ArgumentCaptor
import org.mockito.Mockito.*
import org.springframework.core.io.ByteArrayResource
import org.springframework.core.io.ClassPathResource
import org.springframework.mail.MailSendException
import org.springframework.mail.SimpleMailMessage
import org.springframework.mail.javamail.JavaMailSender
import java.net.InetSocketAddress
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

class ExternalAdaptersTest {
    private val json = jacksonObjectMapper().findAndRegisterModules()
    private val clock = Clock.fixed(Instant.parse("2026-12-07T17:00:00Z"), ZoneId.of("America/Toronto"))
    private val snapshot = NccTrailSnapshot(ClassPathResource("data/ncc-trails.json"), json, clock)

    @Test
    fun `NCC catalog uses real published trail IDs and coordinates`() {
        val trails = snapshot.listTrails()
        assertTrue(trails.size > 100)
        assertEquals(trails.size, trails.map { it.id }.distinct().size)
        assertTrue(trails.all { it.hikingPermitted && it.latitude != null && it.longitude != null })
        val beaver = requireNotNull(snapshot.findTrail("ncc-3"))
        assertTrue(beaver.name.startsWith("Beaver / Chipmunk Trail"))
        assertEquals("EASY", beaver.difficulty)
        assertEquals(45.297831, beaver.latitude)
        assertEquals(-75.821749, beaver.longitude)
        assertTrue(beaver.meetingPoint.contains("45.297831"))
        assertNull(snapshot.findTrail("not-a-trail"))
    }

    @Test
    fun `published season categories apply to the requested hike date`() {
        val summer = requireNotNull(snapshot.findTrail("ncc-2"))
        assertEquals(LocalDate.of(2027, 5, 1), summer.opensOn)
        assertEquals(LocalDate.of(2027, 11, 30), summer.closesOn)
        val july = LocalDate.of(2028, 7, 1)
        requireNotNull(snapshot.findTrail("ncc-2", july)).validateForHike(july)
        val december = LocalDate.of(2027, 12, 7)
        assertThrows(RequestRejected::class.java) {
            requireNotNull(snapshot.findTrail("ncc-2", december)).validateForHike(december)
        }
        val january = LocalDate.of(2027, 1, 15)
        val winter = requireNotNull(snapshot.findTrail("ncc-1032", january))
        assertEquals(LocalDate.of(2026, 12, 1), winter.opensOn)
        assertEquals(LocalDate.of(2027, 4, 30), winter.closesOn)
        winter.validateForHike(january)
        val yearRound = requireNotNull(snapshot.findTrail("ncc-3", july))
        yearRound.validateForHike(july)
    }

    @Test
    fun `invalid NCC files fail as an unavailable service`() {
        val invalid = NccTrailSnapshot(ByteArrayResource("not json".toByteArray()), json, clock)
        assertThrows(ExternalServiceUnavailable::class.java) { invalid.listTrails() }
    }

    @Test
    fun `weather adapter uses the stored starting point and handles missing forecasts`() {
        val trail = requireNotNull(snapshot.findTrail("ncc-3"))
        val repo = StubTrailRepository().apply { save(trail) }
        var status = 200
        var body = """{"daily":{"time":["2026-12-08"],"rain_sum":[1.2],"showers_sum":[0],"snowfall_sum":[0.21],"weather_code":[73]}}"""
        var query = ""
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/forecast") { exchange ->
            query = exchange.requestURI.query
            val bytes = body.toByteArray()
            exchange.sendResponseHeaders(status, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        try {
            val weather = OpenMeteoWeatherService(repo, json, "http://127.0.0.1:${server.address.port}/forecast")
            val date = LocalDate.of(2026, 12, 8)
            assertEquals("rain and snow", weather.forecast(trail.id, date))
            assertTrue(query.contains("latitude=45.297831"))
            assertTrue(query.contains("longitude=-75.821749"))
            assertTrue(query.contains("start_date=2026-12-08"))
            body = """{"daily":{"time":["2026-12-08"],"rain_sum":[0],"showers_sum":[0],"snowfall_sum":[0],"weather_code":[3]}}"""
            assertEquals("dry", weather.forecast(trail.id, date))
            body = """{"daily":{"time":["2026-12-08"],"rain_sum":[0],"showers_sum":[0],"snowfall_sum":[0],"weather_code":[55]}}"""
            assertEquals("rain", weather.forecast(trail.id, date))
            assertNull(weather.forecast("unknown", date))
            body = """{"error":true}"""
            assertThrows(ExternalServiceUnavailable::class.java) { weather.forecast(trail.id, date) }
            status = 503
            assertThrows(ExternalServiceUnavailable::class.java) { weather.forecast(trail.id, date) }
            status = 200
            body = "not json"
            assertThrows(ExternalServiceUnavailable::class.java) { weather.forecast(trail.id, date) }
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `SMTP sends to the saved recipient and reports delivery failures`() {
        val hiker = Hiker(UUID.randomUUID(), Profile("Demo Hiker", "test@example.test", "6135550100", "Test Street",
            LocalDate.of(2000, 1, 1), "Contact", "6135550101", "INTERMEDIATE"), UUID.randomUUID(), LiabilityWaiver(true, clock.instant()))
        val hikers = StubHikerRepository().apply { save(hiker) }
        val mail = mock(JavaMailSender::class.java)
        val service = SmtpEmailService(hikers, mail, "notifications@example.test")
        val notification = Notification(UUID.randomUUID(), hiker.id, UUID.randomUUID(), "HIKE_REMINDER",
            "Reminder", "Bring a jacket. Weather warning: rain expected.", null, "rain")
        service.send(notification)
        val captured = ArgumentCaptor.forClass(SimpleMailMessage::class.java)
        verify(mail).send(captured.capture())
        assertArrayEquals(arrayOf("test@example.test"), captured.value.to)
        assertEquals("notifications@example.test", captured.value.from)
        assertTrue(requireNotNull(captured.value.text).contains("Open-Meteo"))
        doThrow(MailSendException("Unavailable")).`when`(mail).send(any(SimpleMailMessage::class.java))
        assertThrows(ExternalServiceUnavailable::class.java) { service.send(notification) }
    }
}
