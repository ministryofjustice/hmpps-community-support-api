package uk.gov.justice.digital.hmpps.communitysupportapi.dto

import java.util.UUID

data class DttSubmissionRequest(
  val versionId: UUID,
  val answers: List<DttAnswerRequest>,
)

data class DttAnswerRequest(
  val questionId: UUID,
  val possibleAnswerId: UUID? = null,
  val freeText: String? = null,
)

data class DttSubmissionResponse(
  val id: UUID,
  val versionId: UUID,
)
