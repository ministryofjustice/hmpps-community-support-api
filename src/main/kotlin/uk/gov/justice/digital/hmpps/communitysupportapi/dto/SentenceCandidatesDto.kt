package uk.gov.justice.digital.hmpps.communitysupportapi.dto

import uk.gov.justice.digital.hmpps.communitysupportapi.dto.delius.NDeliusOffenceAndSentenceDto
import java.time.LocalDate

data class SentenceCandidateDto(
  val sentenceId: String,
  val offence: String?,
  val offenceSubCategory: String?,
  val outcome: String?,
  val sentenceEndDate: LocalDate?,
) {
  companion object {
    fun from(candidate: NDeliusOffenceAndSentenceDto) = SentenceCandidateDto(
      sentenceId = candidate.eventId.toString(),
      offence = candidate.offence.description,
      offenceSubCategory = candidate.offenceSubCategory.description,
      outcome = candidate.outcome.description,
      sentenceEndDate = candidate.sentenceEndDate?.toLocalDate(),
    )
  }
}

data class SentenceCandidatesDto(
  val candidates: List<SentenceCandidateDto>,
  val selectedSentenceId: String?,
)

data class SelectSentenceRequest(val sentenceId: String)
