package uk.gov.justice.digital.hmpps.communitysupportapi.dto

import uk.gov.justice.digital.hmpps.communitysupportapi.entity.AppointmentHistory
import uk.gov.justice.digital.hmpps.communitysupportapi.model.AppointmentStatusHistoryType
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID

data class IcsAppointmentDetailsBffDto(
  val icsFeedbackId: UUID?,
  val referralFirstName: String,
  val bookedByName: String,
  val bookedByEmailAddress: String,
  val date: LocalDate,
  val startTime: AppointmentTimeResponse,
  val sessionMethod: SessionMethod,
  val sessionCommunications: List<String>,
  val icsHistory: List<IcsAppointmentHistoryItemDto>,
) {
  companion object {
    fun from(
      appointmentHistory: AppointmentHistory,
      referralName: ReferralNameDto,
      icsHistory: List<IcsAppointmentHistoryItemDto>,
      icsFeedbackId: UUID?,
    ) = IcsAppointmentDetailsBffDto(
      icsFeedbackId = icsFeedbackId,
      referralFirstName = referralName.firstName,
      bookedByName = appointmentHistory.createdBy.fullName,
      bookedByEmailAddress = appointmentHistory.createdBy.hmppsAuthUsername,
      date = appointmentHistory.appointmentDateTime.toLocalDate(),
      startTime = appointmentHistory.appointmentDateTime.toLocalTime().toAppointmentTimeResponse(),
      sessionMethod = AppointmentIcsResponse.buildSessionMethod(appointmentHistory.appointmentDelivery),
      sessionCommunications = appointmentHistory.sessionCommunication,
      icsHistory = icsHistory,
    )
  }
}

data class IcsAppointmentHistoryItemDto(
  val appointmentIcsId: UUID,
  val dateAndTime: LocalDateTime,
  val status: AppointmentStatusHistoryType,
) {
  companion object {
    fun from(appointmentHistory: AppointmentHistory, appointmentStatus: AppointmentStatusHistoryType) = IcsAppointmentHistoryItemDto(
      appointmentIcsId = appointmentHistory.id,
      dateAndTime = appointmentHistory.appointmentDateTime,
      status = appointmentStatus,
    )
  }
}
