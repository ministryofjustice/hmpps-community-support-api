package uk.gov.justice.digital.hmpps.communitysupportapi.util

private val EMAIL_ADDRESS_PATTERN = Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+$")

fun String.isEmailAddress(): Boolean = EMAIL_ADDRESS_PATTERN.matches(this)
