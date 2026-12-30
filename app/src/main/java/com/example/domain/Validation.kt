package com.example.domain

import kotlinx.serialization.Serializable

@Serializable
enum class Role {
    CUSTOMER,
    OWNER,
}

@Serializable
enum class AuthMode {
    LOGIN,
    REGISTER,
}

data class AuthFields(
    val name: String = "",
    val email: String = "",
    val password: String = "",
)

data class AuthErrors(
    val name: String? = null,
    val email: String? = null,
    val password: String? = null,
) {
    val isEmpty: Boolean
        get() = name == null && email == null && password == null
}

private val EMAIL_REGEX = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")

fun validateAuth(mode: AuthMode, fields: AuthFields): AuthErrors {
    var nameError: String? = null
    var emailError: String? = null
    var passwordError: String? = null

    if (mode == AuthMode.REGISTER && fields.name.trim().length < 2) {
        nameError = "Enter your name."
    }
    if (!EMAIL_REGEX.matches(fields.email.trim())) {
        emailError = "Enter a valid email address."
    }
    if (mode == AuthMode.REGISTER && fields.password.length < 8) {
        passwordError = "Use at least 8 characters."
    } else if (fields.password.isEmpty()) {
        passwordError = "Enter your password."
    }

    return AuthErrors(
        name = nameError,
        email = emailError,
        password = passwordError,
    )
}
