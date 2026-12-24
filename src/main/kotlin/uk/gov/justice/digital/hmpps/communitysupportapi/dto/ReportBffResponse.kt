package uk.gov.justice.digital.hmpps.communitysupportapi.dto

import java.time.OffsetDateTime
import java.util.UUID

data class ReportContent(
  val id: UUID,
  val type: String,
  val createdAt: OffsetDateTime,
)

data class ReportBffResponse(
  val reports: List<ReportContent>,
)
