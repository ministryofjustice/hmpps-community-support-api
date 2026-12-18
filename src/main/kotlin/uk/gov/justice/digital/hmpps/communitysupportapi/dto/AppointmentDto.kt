package uk.gov.justice.digital.hmpps.communitysupportapi.dto

import com.fasterxml.jackson.annotation.JsonIgnore
import com.fasterxml.jackson.annotation.JsonInclude
import com.fasterxml.jackson.annotation.JsonSubTypes
import com.fasterxml.jackson.annotation.JsonTypeInfo
import io.swagger.v3.oas.annotations.media.DiscriminatorMapping
import io.swagger.v3.oas.annotations.media.Schema
import jakarta.validation.constraints.AssertTrue
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.AppointmentDelivery
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.AppointmentDeliveryMethod
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.AppointmentHistory
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.AppointmentType
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.ChangeRequesterType
import uk.gov.justice.digital.hmpps.communitysupportapi.model.AppointmentStatusHistoryType
import uk.gov.justice.digital.hmpps.communitysupportapi.validation.appointments.ChangeIcsAppointment
import java.time.LocalDate
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.UUID

data class CreateAppointmentRequest(
  /** Required by POST /referral/{caseIdentifier}/appointment; ignored by the ICS endpoints, which always use ICS. */
  val appointmentType: AppointmentType? = null,
  val date: LocalDate,
  val time: AppointmentTimeRequest,
  val sessionMethodRequest: SessionMethodRequest,
  /** "How was [first name] informed about the session?" – not asked for pre-release or handover sessions. */
  val sessionCommunication: List<String> = emptyList(),
  /** "Is this a Meet at the Gate session?" – required for POST_RELEASE_SESSION only. */
  val meetAtTheGate: Boolean? = null,
  var changeAppointmentDetails: ChangeAppointmentDetails? = null,
) {
  @get:JsonIgnore
  @get:Schema(hidden = true)
  @get:AssertTrue(
    message = "Session method IN_PERSON_PRISON is not allowed for appointment type ICS",
    groups = [ChangeIcsAppointment::class],
  )
  val isValidIcsChangeSessionMethod: Boolean
    get() = sessionMethodRequest.type != SessionMethodType.IN_PERSON_PRISON
}

data class ChangeAppointmentDetails(
  val changeRequestedBy: ChangeRequesterType? = null,
  val reasonForChange: String? = null,
)

data class AppointmentTimeRequest(
  /** 1–12 */
  val hour: Int,
  /** 0–59, defaults to 0 */
  val minute: Int? = 0,
  val amPm: String,
)

data class SessionMethodRequest(
  /**
   * Matches the UI options.
   * "PHONE" | "VIDEO" | "IN_PERSON" | "IN_PERSON_PROBATION_OFFICE" | "IN_PERSON_OTHER_LOCATION" | "IN_PERSON_PRISON"
   * IN_PERSON (no location recorded) is only valid for HANDOVER_SESSION.
   */
  val type: SessionMethodType,
  val additionalDetails: String? = null,
  /** Prison agency code – required for IN_PERSON_PRISON. */
  val prisonCode: String? = null,
  // PDU – only relevant when type is PROBATION_OFFICE
  val pdu: String? = null,
  // Address fields – only relevant when type is IN_PERSON_OTHER_LOCATION
  val addressLine1: String? = null,
  val addressLine2: String? = null,
  val townOrCity: String? = null,
  val county: String? = null,
  val postcode: String? = null,
)

enum class SessionMethodType {
  PHONE,
  VIDEO,
  IN_PERSON,
  IN_PERSON_PROBATION_OFFICE,
  IN_PERSON_OTHER_LOCATION,
  IN_PERSON_PRISON,
}

// ── Session-method sealed hierarchy ──────────────────────────────────────────

/**
 * Discriminated union that the UI consumes to render the session-method section.
 *
 * ```
 * val enriched = ics.sessionMethod
 * when (enriched) {
 *   is VirtualAppointment   -> enriched.type        // "PHONE" | "VIDEO"
 *                              enriched.extraDetails // optional freetext
 *   is InPersonAppointment  -> enriched.type        // "IN_PERSON_PROBATION_OFFICE" | "IN_PERSON_OTHER_LOCATION"
 *                              enriched.address      // formatted address string
 * }
 * ```
 */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, include = JsonTypeInfo.As.PROPERTY, property = "appointmentCategory")
@JsonSubTypes(
  JsonSubTypes.Type(value = VirtualAppointment::class, name = "VIRTUAL"),
  JsonSubTypes.Type(value = InPersonAppointment::class, name = "IN_PERSON"),
)
@Schema(
  discriminatorProperty = "appointmentCategory",
  oneOf = [VirtualAppointment::class, InPersonAppointment::class],
  discriminatorMapping = [
    DiscriminatorMapping(value = "VIRTUAL", schema = VirtualAppointment::class),
    DiscriminatorMapping(value = "IN_PERSON", schema = InPersonAppointment::class),
  ],
)
sealed class SessionMethod {
  abstract val type: String
}

@JsonInclude(JsonInclude.Include.NON_NULL)
data class VirtualAppointment(
  /** "PHONE" or "VIDEO" */
  override val type: String,
  /** e.g. "Why was this not in person?" */
  val whyNotInPersonReason: String? = null,
) : SessionMethod()

@JsonInclude(JsonInclude.Include.NON_NULL)
data class InPersonAppointment(
  /** "IN_PERSON", "IN_PERSON_PROBATION_OFFICE", "IN_PERSON_OTHER_LOCATION" or "IN_PERSON_PRISON" */
  override val type: String,
  // For IN_PERSON_PROBATION_OFFICE cases
  val probationOfficeName: String? = null,
  // For IN_PERSON_PRISON cases
  val prisonCode: String? = null,
  val prisonName: String? = null,
  // Structured address fields – only populated for IN_PERSON_OTHER_LOCATION
  val addressLine1: String? = null,
  val addressLine2: String? = null,
  val townOrCity: String? = null,
  val county: String? = null,
  val postcode: String? = null,
) : SessionMethod()

@JsonInclude(JsonInclude.Include.NON_NULL)
data class AppointmentIcsResponse(
  val appointmentIcsId: UUID,
  val appointmentId: UUID,
  val referralId: UUID,
  val caseReference: String? = null,
  val appointmentType: AppointmentType,
  val appointmentDate: LocalDate,
  val appointmentTime: AppointmentTimeResponse,
  val appointmentStatus: AppointmentStatusHistoryType,
  val sessionMethod: SessionMethod,
  val sessionCommunications: List<String>,
  val meetAtTheGate: Boolean? = null,
  val referralFirstName: String,
  val referralLastName: String,
  val createdAt: OffsetDateTime,
  val changeAppointmentDetails: ChangeAppointmentDetails? = null,
) {

  companion object {
    fun from(ics: AppointmentHistory, status: AppointmentStatusHistoryType, referralName: ReferralNameDto): AppointmentIcsResponse {
      val appointmentDateTime = ics.appointmentDateTime
      return AppointmentIcsResponse(
        appointmentIcsId = ics.id,
        appointmentId = ics.appointment.id,
        referralId = ics.appointment.referral.id,
        caseReference = ics.appointment.referral.referenceNumber,
        appointmentType = ics.appointment.type,
        appointmentDate = appointmentDateTime.toLocalDate(),
        appointmentTime = appointmentDateTime.toLocalTime().toAppointmentTimeResponse(),
        appointmentStatus = status,
        sessionMethod = buildSessionMethod(ics.appointmentDelivery),
        sessionCommunications = ics.sessionCommunication,
        meetAtTheGate = ics.meetAtTheGate,
        referralFirstName = referralName.firstName,
        referralLastName = referralName.lastName,
        createdAt = ics.createdAt.atOffset(ZoneOffset.UTC),
        changeAppointmentDetails = ChangeAppointmentDetails(
          changeRequestedBy = ics.changeRequestedBy,
          reasonForChange = ics.changeReason,
        ),
      )
    }

    internal fun buildSessionMethod(delivery: AppointmentDelivery?): SessionMethod {
      if (delivery == null) return VirtualAppointment(type = "UNKNOWN")
      return when (delivery.method) {
        AppointmentDeliveryMethod.PHONE_CALL ->
          VirtualAppointment(type = "PHONE", whyNotInPersonReason = delivery.methodDetails)

        AppointmentDeliveryMethod.VIDEO_CALL ->
          VirtualAppointment(type = "VIDEO", whyNotInPersonReason = delivery.methodDetails)

        AppointmentDeliveryMethod.IN_PERSON ->
          InPersonAppointment(type = "IN_PERSON")

        AppointmentDeliveryMethod.IN_PERSON_PROBATION_OFFICE ->
          InPersonAppointment(
            type = "IN_PERSON_PROBATION_OFFICE",
            // Office name is carried in methodDetails for probation-office appointments
            probationOfficeName = delivery.methodDetails,
          )

        AppointmentDeliveryMethod.IN_PERSON_OTHER_LOCATION ->
          InPersonAppointment(
            type = "IN_PERSON_OTHER_LOCATION",
            addressLine1 = delivery.addressLine1,
            addressLine2 = delivery.addressLine2,
            townOrCity = delivery.townOrCity,
            county = delivery.county,
            postcode = delivery.postcode,
          )

        AppointmentDeliveryMethod.IN_PERSON_PRISON ->
          InPersonAppointment(
            type = "IN_PERSON_PRISON",
            prisonCode = delivery.prisonCode,
            prisonName = delivery.methodDetails,
          )
      }
    }
  }
}

@JsonInclude(JsonInclude.Include.NON_NULL)
data class ReferralAppointmentsBffResponseDto(
  val personDetails: ReferralAppointmentsPersonDetailsDto,
  val upcomingAppointments: List<ReferralAppointmentSummaryDto>,
  val pastAppointments: List<ReferralAppointmentSummaryDto>,
)

data class ReferralAppointmentsPersonDetailsDto(
  val firstName: String,
  val lastName: String,
  val dateOfBirth: String,
  val crn: String,
)

data class ReferralAppointmentSummaryDto(
  val id: UUID,
  val icsFeedbackId: UUID?,
  val label: String,
  val appointmentDate: LocalDate,
  val appointmentTime: AppointmentTimeResponse,
  val appointmentStatus: AppointmentStatusHistoryType,
) {
  companion object {
    fun from(
      appointmentHistory: AppointmentHistory,
      status: AppointmentStatusHistoryType,
      icsFeedbackId: UUID?,
    ): ReferralAppointmentSummaryDto {
      val appointmentDateTime = appointmentHistory.appointmentDateTime
      return ReferralAppointmentSummaryDto(
        id = appointmentHistory.id,
        icsFeedbackId = icsFeedbackId,
        label = appointmentHistory.appointment.type.toDisplayLabel(),
        appointmentDate = appointmentDateTime.toLocalDate(),
        appointmentTime = appointmentDateTime.toLocalTime().toAppointmentTimeResponse(),
        appointmentStatus = status,
      )
    }
  }
}

fun AppointmentType.toDisplayLabel(): String = when (this) {
  AppointmentType.ICS -> "Initial contact session"
  AppointmentType.CONTACT_SESSION -> "Contact session"
  AppointmentType.POST_RELEASE_SESSION -> "Post-release session"
  AppointmentType.PRE_RELEASE_SESSION -> "Pre-release session"
  AppointmentType.HANDOVER_SESSION -> "Handover session"
}

data class AppointmentTimeResponse(
  val hour: Int,
  val minute: Int,
  val amPm: String,
)

/**
 * Converts a [LocalTime] into the 12-hour split format used in responses.
 */
fun LocalTime.toAppointmentTimeResponse(): AppointmentTimeResponse = AppointmentTimeResponse(
  hour = when {
    hour == 0 -> 12
    hour > 12 -> hour - 12
    else -> hour
  },
  minute = minute,
  amPm = if (hour < 12) "am" else "pm",
)

/**
 * Converts the split date/time request fields into a [LocalTime].
 * The [AppointmentTimeRequest.hour] is a 12-hour value (1–12).
 */
fun AppointmentTimeRequest.toLocalTime(): LocalTime {
  val minuteValue = minute ?: 0
  val hour24 = when {
    amPm.lowercase() == "am" && hour == 12 -> 0
    amPm.lowercase() == "pm" && hour != 12 -> hour + 12
    else -> hour
  }
  return LocalTime.of(hour24, minuteValue)
}

/**
 * Maps [SessionMethodType] to the internal [AppointmentDeliveryMethod] enum.
 */
fun SessionMethodType.toDeliveryMethod(): AppointmentDeliveryMethod = when (this) {
  SessionMethodType.PHONE -> AppointmentDeliveryMethod.PHONE_CALL
  SessionMethodType.VIDEO -> AppointmentDeliveryMethod.VIDEO_CALL
  SessionMethodType.IN_PERSON -> AppointmentDeliveryMethod.IN_PERSON
  SessionMethodType.IN_PERSON_PROBATION_OFFICE -> AppointmentDeliveryMethod.IN_PERSON_PROBATION_OFFICE
  SessionMethodType.IN_PERSON_OTHER_LOCATION -> AppointmentDeliveryMethod.IN_PERSON_OTHER_LOCATION
  SessionMethodType.IN_PERSON_PRISON -> AppointmentDeliveryMethod.IN_PERSON_PRISON
}

/**
 * Returns a human-readable label for the session method type, used when persisting
 * feedback for how a session took place.
 */
fun SessionMethodType.toSessionDisplayString(): String = when (this) {
  SessionMethodType.PHONE -> "Phone call"
  SessionMethodType.VIDEO -> "Video call"
  SessionMethodType.IN_PERSON -> "In person"
  SessionMethodType.IN_PERSON_PROBATION_OFFICE -> "In person (probation office)"
  SessionMethodType.IN_PERSON_OTHER_LOCATION -> "In person (other location)"
  SessionMethodType.IN_PERSON_PRISON -> "In person (prison)"
}
