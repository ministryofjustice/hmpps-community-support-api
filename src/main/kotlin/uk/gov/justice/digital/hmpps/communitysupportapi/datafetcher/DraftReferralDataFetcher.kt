package uk.gov.justice.digital.hmpps.communitysupportapi.datafetcher

import org.springframework.stereotype.Component
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.Person
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.PersonAdditionalSupportNeeds
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.ProbationPractitionerDetails
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.ReferenceDataCommunityServiceProvider
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.Referral
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.ReferralCriminogenicNeeds
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.ReferralOffenceSentence
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.RiskInformation
import uk.gov.justice.digital.hmpps.communitysupportapi.exception.NotFoundException
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.CommunityServiceProviderRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.PduRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.PersonAdditionalSupportNeedsRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.PersonRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.ProbationPractitionerDetailsRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.ReferralCriminogenicNeedsRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.ReferralOffenceSentenceRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.ReferralRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.RiskInformationRepository
import java.util.UUID

@Component
class DraftReferralDataFetcher(
  private val referralRepository: ReferralRepository,
  private val personRepository: PersonRepository,
  private val personAdditionalSupportNeedsRepository: PersonAdditionalSupportNeedsRepository,
  private val riskInformationRepository: RiskInformationRepository,
  private val referralCriminogenicNeedsRepository: ReferralCriminogenicNeedsRepository,
  private val communityServiceProviderRepository: CommunityServiceProviderRepository,
  private val pduRepository: PduRepository,
  private val probationPractitionerDetailsRepository: ProbationPractitionerDetailsRepository,
  private val referralOffenceSentenceRepository: ReferralOffenceSentenceRepository,
) {
  fun getReferral(referralId: UUID): Referral = referralRepository.findById(referralId)
    .orElseThrow { NotFoundException("Referral not found for id $referralId") }

  fun getReferralData(referralId: UUID): DraftReferralData {
    val referral = getReferral(referralId)
    val person = personRepository.findById(referral.personId)
      .orElseThrow { NotFoundException("Person not found for referral $referralId") }

    return DraftReferralData(referral, person)
  }

  fun getSupportNeedsData(referralId: UUID): ReferralSupportNeedsData {
    val (referral, person) = getReferralData(referralId)
    return ReferralSupportNeedsData(
      referral,
      person,
      personAdditionalSupportNeedsRepository.findByReferralId(referralId),
    )
  }

  fun getCommunityServiceProvider(providerId: UUID): ReferenceDataCommunityServiceProvider = communityServiceProviderRepository.findById(providerId)
    .orElseThrow { NotFoundException("Community Service Provider not found for id $providerId") }

  fun getAreaConfirmationData(referralId: UUID, providerId: UUID): AreaConfirmationData {
    val (_, person) = getReferralData(referralId)
    val provider = getCommunityServiceProvider(providerId)
    val associatedPdus = pduRepository.findByReferenceDataContractAreaId(provider.referenceDataContractArea.id)
      .map { it.name }
      .sorted()

    return AreaConfirmationData(person, provider, associatedPdus)
  }

  fun getTaskListData(referralId: UUID): DraftReferralTaskListData {
    val (referral, person, additionalSupportNeeds) = getSupportNeedsData(referralId)
    return DraftReferralTaskListData(
      referral,
      person,
      additionalSupportNeeds,
      riskInformationRepository.findByReferralId(referralId),
      referralCriminogenicNeedsRepository.findByReferralId(referralId),
      communityServiceProviderRepository.findByReferralId(referralId),
      probationPractitionerDetailsRepository.findByReferralId(referralId),
      referralOffenceSentenceRepository.findByReferralId(referralId),
    )
  }

  fun getCheckDraftReferralData(referralId: UUID): CheckDraftReferralData {
    val (referral, person, additionalSupportNeeds) = getSupportNeedsData(referralId)
    val requiredSupportNeeds = additionalSupportNeeds
      ?: throw NotFoundException("Additional support needs not found for referral $referralId")
    val criminogenicNeeds = referralCriminogenicNeedsRepository.findByReferralId(referralId)
      ?: throw NotFoundException("Criminogenic needs not found for referral $referralId")
    val provider = communityServiceProviderRepository.findByReferralId(referralId)
      ?: throw NotFoundException("Community service not found for referral $referralId")

    return CheckDraftReferralData(referral, person, requiredSupportNeeds, criminogenicNeeds, provider)
  }
}

data class DraftReferralData(
  val referral: Referral,
  val person: Person,
)

data class ReferralSupportNeedsData(
  val referral: Referral,
  val person: Person,
  val additionalSupportNeeds: PersonAdditionalSupportNeeds?,
)

data class AreaConfirmationData(
  val person: Person,
  val communityServiceProvider: ReferenceDataCommunityServiceProvider,
  val associatedPdus: List<String>,
)

data class DraftReferralTaskListData(
  val referral: Referral,
  val person: Person,
  val additionalSupportNeeds: PersonAdditionalSupportNeeds?,
  val riskInformation: RiskInformation?,
  val criminogenicNeeds: ReferralCriminogenicNeeds?,
  val communityServiceProvider: ReferenceDataCommunityServiceProvider?,
  val probationPractitionerDetails: ProbationPractitionerDetails?,
  val offenceSentence: ReferralOffenceSentence?,
)

data class CheckDraftReferralData(
  val referral: Referral,
  val person: Person,
  val additionalSupportNeeds: PersonAdditionalSupportNeeds,
  val criminogenicNeeds: ReferralCriminogenicNeeds,
  val communityServiceProvider: ReferenceDataCommunityServiceProvider,
)
