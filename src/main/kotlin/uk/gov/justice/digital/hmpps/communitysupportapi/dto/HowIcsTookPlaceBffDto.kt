package uk.gov.justice.digital.hmpps.communitysupportapi.dto

import uk.gov.justice.digital.hmpps.communitysupportapi.entity.AppointmentType
import uk.gov.justice.digital.hmpps.communitysupportapi.model.ProbationOffice

data class HowIcsTookPlaceBffDto(
  val appointmentType: AppointmentType,
  val probationOffices: List<ProbationOffice>,
)
