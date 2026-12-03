package uk.gov.justice.digital.hmpps.communitysupportapi.dto

import uk.gov.justice.digital.hmpps.communitysupportapi.entity.AppointmentType

data class IcsFeedbackDidSessionTakePlaceBffDto(
  val appointmentType: AppointmentType,
  val sessionMethod: SessionMethod,
)
