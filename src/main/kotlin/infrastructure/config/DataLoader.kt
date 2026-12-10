package infrastructure.config

import application.services.NccTrailService
import domain.hikemanagement.HikeDetails
import domain.hikemanagement.HikeFactory
import domain.hikemanagement.HikeRepository
import domain.hikermanagement.*
import domain.identityandaccess.UserAccount
import domain.identityandaccess.UserAccountRepository
import domain.trailinformation.TrailRepository
import org.springframework.boot.CommandLineRunner
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.stereotype.Component
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID

@Component
@ConditionalOnProperty(prefix = "carhms", name = ["domain-enabled"], havingValue = "true")
class DataLoader(
    private val trailRepository: TrailRepository,
    private val hikeRepository: HikeRepository,
    private val hikeFactory: HikeFactory,
    private val hikerRepository: HikerRepository,
    private val hikerFactory: HikerFactory,
    private val userAccountRepository: UserAccountRepository,
    private val nccTrailService: NccTrailService
) : CommandLineRunner {

    override fun run(vararg args: String?) {
        // 1. Seed trails from NCC snapshot if none exist
        if (trailRepository.all().isEmpty()) {
            val trails = nccTrailService.listTrails()
            trails.forEach { trailRepository.save(it) }
            println("Seeded ${trails.size} trails from NCC snapshot")
        } else {
            println("Trails already exist, skipping trail seeding")
        }

        // 2. Ensure at least one Hiker (organizer) exists
        val organizer: Hiker
        if (hikerRepository.all().isEmpty()) {
            val accountId = UUID.fromString("00000000-0000-0000-0000-000000000001")
            val userAccount = UserAccount(
                id = accountId,
                hikerId = null,
                email = "organizer@example.com",
                passwordHash = "dummy",
                roles = setOf("ORGANIZER")
            )
            userAccountRepository.save(userAccount)

            val profile = Profile(
                name = "Demo Organizer",
                email = "organizer@example.com",
                phone = "555-0100",
                address = "123 Demo St",
                dateOfBirth = LocalDate.of(1990, 1, 1),
                emergencyContactName = "Emergency Contact",
                emergencyContactPhone = "555-0101",
                skillLevel = SkillLevel.EXPERT.name
            )
            val waiver = LiabilityWaiver(accepted = true, acceptedAt = Instant.now())
            organizer = hikerFactory.create(profile, accountId, waiver)
            hikerRepository.save(organizer)

            userAccountRepository.save(userAccount.copy(hikerId = organizer.id))
            println("Seeded demo organizer with ID: ${organizer.id}")
        } else {
            organizer = hikerRepository.all().first()
            println("Using existing hiker as organizer: ${organizer.id}")
        }

        // 3. Seed hikes if none exist, using the first two trails from the repository
        if (hikeRepository.all().isEmpty()) {
            val trails = trailRepository.all()
            if (trails.isNotEmpty()) {
                val hike1Details = HikeDetails(
                    title = "Sunrise Ridge Morning Hike",
                    description = "A beautiful morning hike along the ridge.",
                    startsAt = LocalDateTime.now().plusDays(7).withHour(7).withMinute(0),
                    expectedDurationMinutes = 180,
                    registrationDeadline = LocalDateTime.now().plusDays(5),
                    capacity = 15
                )
                val hike1 = hikeFactory.create(hike1Details, trails[0], organizer.id)
                hikeRepository.save(hike1)

                val hike2Details = HikeDetails(
                    title = "Pinecrest Creek Easy Walk",
                    description = "A leisurely walk suitable for beginners.",
                    startsAt = LocalDateTime.now().plusDays(10).withHour(9).withMinute(30),
                    expectedDurationMinutes = 120,
                    registrationDeadline = LocalDateTime.now().plusDays(8),
                    capacity = 20
                )
                val hike2 = hikeFactory.create(hike2Details, trails[1], organizer.id)
                hikeRepository.save(hike2)

                println("Seeded 2 hikes")
            } else {
                println("No trails found, cannot seed hikes")
            }
        } else {
            println("Hikes already exist, skipping hike seeding")
        }
    }
}