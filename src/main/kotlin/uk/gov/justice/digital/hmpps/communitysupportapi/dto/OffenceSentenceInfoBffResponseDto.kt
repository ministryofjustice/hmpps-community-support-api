package uk.gov.justice.digital.hmpps.communitysupportapi.dto

import com.fasterxml.jackson.annotation.JsonInclude
import com.fasterxml.jackson.annotation.JsonInclude.Include
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.Person
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.ReferralOffenceSentence
import uk.gov.justice.digital.hmpps.communitysupportapi.util.toFormattedDateOfBirthLong
import java.time.LocalDate

data class OffenceSentenceInfoBffResponseDto(
  val firstName: String,
  val lastName: String,
  val crn: String,
  val dateOfBirth: String,
  val offenceSentenceInfo: OffenceSentenceInfoBffResponseDtoInfo,
) {
  companion object {
    fun from(
      person: Person,
      crn: String,
      referralOffence: ReferralOffenceSentence,
    ): OffenceSentenceInfoBffResponseDto = OffenceSentenceInfoBffResponseDto(
      firstName = person.firstName,
      lastName = person.lastName,
      crn = crn,
      dateOfBirth = person.dateOfBirth.toFormattedDateOfBirthLong(),
      offenceSentenceInfo = OffenceSentenceInfoBffResponseDtoInfo.from(referralOffence),
    )
  }
}

data class OffenceSentenceInfoBffResponseDtoInfo(
  val sentenceId: String? = null,
  val offence: String? = null,
  val offenceSubCategory: String? = null,
  val outcome: String? = null,
  @JsonInclude(Include.NON_NULL)
  val sentenceEndDate: LocalDate? = null,
  @JsonInclude(Include.NON_NULL)
  val expectedReleaseDate: LocalDate? = null,
  val hasLicenceConditionsOrZones: Boolean? = null,
  val licenceConditionsOrZonesDetails: String? = null,
) {
  companion object {
    fun from(offenceSentence: ReferralOffenceSentence): OffenceSentenceInfoBffResponseDtoInfo = OffenceSentenceInfoBffResponseDtoInfo(
      sentenceId = offenceSentence.sentenceEventId?.toString(),
      offence = offenceSentence.offence,
      offenceSubCategory = offenceSentence.offenceSubCategory,
      outcome = offenceSentence.outcome,
      sentenceEndDate = offenceSentence.sentenceEndDate,
      expectedReleaseDate = offenceSentence.expectedReleaseDate,
      hasLicenceConditionsOrZones = offenceSentence.hasLicenceConditionsOrZones,
      licenceConditionsOrZonesDetails = offenceSentence.licenceConditionsOrZonesDetails,
    )
  }
}
