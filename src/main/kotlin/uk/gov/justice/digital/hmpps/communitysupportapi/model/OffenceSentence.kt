package uk.gov.justice.digital.hmpps.communitysupportapi.model

import uk.gov.justice.digital.hmpps.communitysupportapi.dto.delius.NDeliusOffenceAndSentenceDto
import java.time.LocalDate

data class OffenceSentence(
  val offenceDescription: String,
  val offenceSubCategoryDescription: String,
  val outcomeDescription: String,
  val sentenceEndDate: LocalDate? = null,
) {
  companion object {
    fun from(nDeliusData: NDeliusOffenceAndSentenceDto): OffenceSentence = OffenceSentence(
      offenceDescription = nDeliusData.offence.description!!,
      offenceSubCategoryDescription = nDeliusData.offenceSubCategory.description!!,
      outcomeDescription = nDeliusData.outcome.description!!,
      sentenceEndDate = nDeliusData.sentenceEndDate?.toLocalDate(),
    )
  }
}
