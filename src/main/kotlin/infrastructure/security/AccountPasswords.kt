package infrastructure.security

import application.services.PasswordHasher
import application.services.PasswordVerifier
import domain.shared.RequestRejected
import org.springframework.security.crypto.password.Pbkdf2PasswordEncoder

class AccountPasswords : PasswordHasher, PasswordVerifier {
    private val encoder = Pbkdf2PasswordEncoder.defaultsForSpringSecurity_v5_8()
    private val missingAccountHash = encoder.encode("not-a-real-account")

    override fun hash(password: String): String {
        if (password.isBlank() || password.length > 1024) throw RequestRejected("the password is invalid")
        return encoder.encode(password)
    }

    override fun matches(password: String, hash: String?): Boolean {
        if (password.isBlank() || password.length > 1024) return false
        val valid = encoder.matches(password, hash ?: missingAccountHash)
        return hash != null && valid
    }
}
