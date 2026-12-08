package application.dtos.queries

import java.time.LocalDate
import java.util.UUID

data class CertificationView(val certificateNumber: String, val issuedOn: LocalDate, val expiresOn: LocalDate, val organizerLevel: String)

data class HikerProfileView(
    val hikerId: UUID, val name: String, val email: String, val phone: String,
    val address: String, val dateOfBirth: LocalDate, val emergencyContactName: String,
    val emergencyContactPhone: String, val skillLevel: String, val membershipStatus: String,
    val roles: Set<String>, val certifications: List<CertificationView>,
    val waiverAccepted: Boolean, val legalGuardianName: String?,
)

data class AdminHikerView(
    val hikerId: UUID, val name: String, val email: String,
    val membershipStatus: String, val roles: Set<String>, val certifications: List<CertificationView>,
)
