package uk.gov.justice.digital.hmpps.communitysupportapi.dto.delius

import java.time.OffsetDateTime
import java.util.UUID

data class NDeliusReferralRequest(
  val referralId: UUID,
  val startedAt: OffsetDateTime,
  val sentenceId: Long,
  val notes: String,
  val urn: String,
)
