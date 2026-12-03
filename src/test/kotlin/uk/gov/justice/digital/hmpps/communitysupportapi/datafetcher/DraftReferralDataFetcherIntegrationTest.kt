package uk.gov.justice.digital.hmpps.communitysupportapi.datafetcher

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.Person
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.ProbationPractitionerDetails
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.ReferenceDataPdu
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.Referral
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.ReferralOffenceSentence
import uk.gov.justice.digital.hmpps.communitysupportapi.exception.NotFoundException
import uk.gov.justice.digital.hmpps.communitysupportapi.integration.IntegrationTestBase
import uk.gov.justice.digital.hmpps.communitysupportapi.integration.ReferralTestSupport
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.CommunityServiceProviderRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.PduRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.PersonAdditionalSupportNeedsRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.PersonRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.ProbationPractitionerDetailsRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.ReferralCriminogenicNeedsRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.ReferralOffenceSentenceRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.RiskInformationRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.testdata.factory.PersonAdditionalSupportNeedsFactory
import uk.gov.justice.digital.hmpps.communitysupportapi.testdata.factory.ReferralCriminogenicNeedsFactory
import uk.gov.justice.digital.hmpps.communitysupportapi.testdata.factory.RiskInformationFactory
import java.time.OffsetDateTime
import java.util.UUID

class DraftReferralDataFetcherIntegrationTest : IntegrationTestBase() {
  @Autowired
  private lateinit var dataFetcher: DraftReferralDataFetcher

  @Autowired
  private lateinit var referralHelper: ReferralTestSupport

  @Autowired
  private lateinit var personRepository: PersonRepository

  @Autowired
  private lateinit var providerRepository: CommunityServiceProviderRepository

  @Autowired
  private lateinit var supportNeedsRepository: PersonAdditionalSupportNeedsRepository

  @Autowired
  private lateinit var criminogenicNeedsRepository: ReferralCriminogenicNeedsRepository

  @Autowired
  private lateinit var riskInformationRepository: RiskInformationRepository

  @Autowired
  private lateinit var practitionerDetailsRepository: ProbationPractitionerDetailsRepository

  @Autowired
  private lateinit var offenceSentenceRepository: ReferralOffenceSentenceRepository

  @Autowired
  private lateinit var pduRepository: PduRepository

  @Test
  fun `gets the persisted referral and its person`() {
    val person = referralHelper.createPerson()
    val referral = createDraftReferral(person)

    val result = dataFetcher.getReferralData(referral.id)

    assertThat(result.referral.id).isEqualTo(referral.id)
    assertThat(result.person.id).isEqualTo(person.id)
    assertThat(result.person.identifier).isEqualTo(person.identifier)
    assertThat(dataFetcher.getReferral(referral.id).id).isEqualTo(referral.id)
  }

  @Test
  fun `rejects a missing referral before fetching related data`() {
    val referralId = UUID.randomUUID()

    assertThatThrownBy { dataFetcher.getSupportNeedsData(referralId) }
      .isInstanceOf(NotFoundException::class.java)
      .hasMessage("Referral not found for id $referralId")
  }

  @Nested
  inner class SupportNeeds {
    @Test
    fun `returns no support needs for a new draft without creating a record`() {
      val referral = createDraftReferral()

      val result = dataFetcher.getSupportNeedsData(referral.id)

      assertThat(result.referral.id).isEqualTo(referral.id)
      assertThat(result.person.id).isEqualTo(referral.personId)
      assertThat(result.additionalSupportNeeds).isNull()
      assertThat(supportNeedsRepository.findByReferralId(referral.id)).isNull()
    }

    @Test
    fun `fetches support and interpreter needs for the requested referral only`() {
      val person = referralHelper.createPerson()
      val referral = createDraftReferral(person)
      val otherReferral = createDraftReferral(person)
      saveSupportNeeds(otherReferral)
      val needs = saveSupportNeeds(referral)

      val result = dataFetcher.getSupportNeedsData(referral.id)

      assertThat(result.additionalSupportNeeds?.id).isEqualTo(needs.id)
      assertThat(result.additionalSupportNeeds?.physicalHealthDetails).isEqualTo("Mobility support")
      assertThat(result.additionalSupportNeeds?.interpreterNeeded).isTrue()
      assertThat(result.additionalSupportNeeds?.interpreterLanguage).isEqualTo("Spanish")
    }
  }

  @Nested
  inner class AreaConfirmation {
    @Test
    fun `fetches the selected provider and its contract area PDUs in alphabetical order`() {
      val referral = createDraftReferral()
      val provider = referralHelper.getCommunityServiceProvider()
      val otherProvider = providerRepository.findAll().first { it.id != provider.id }
      referralHelper.createProviderAssignment(referral, otherProvider)
      val area = provider.referenceDataContractArea
      val additionalPdus = listOf("ZZZ test PDU", "AAA test PDU")
        .map { pduRepository.save(ReferenceDataPdu(UUID.randomUUID(), area, it)) }

      try {
        val result = dataFetcher.getAreaConfirmationData(referral.id, provider.id)
        val expectedPdus = pduRepository.findAll()
          .filter { it.referenceDataContractArea.id == area.id }
          .map { it.name }
          .sorted()

        assertThat(result.person.id).isEqualTo(referral.personId)
        assertThat(result.communityServiceProvider.id).isEqualTo(provider.id)
        assertThat(result.associatedPdus).containsExactlyElementsOf(expectedPdus)
        assertThat(result.associatedPdus).contains("AAA test PDU", "ZZZ test PDU")
      } finally {
        pduRepository.deleteAll(additionalPdus)
      }
    }

    @Test
    fun `rejects a missing provider`() {
      val referral = createDraftReferral()
      val providerId = UUID.randomUUID()

      assertThatThrownBy { dataFetcher.getAreaConfirmationData(referral.id, providerId) }
        .isInstanceOf(NotFoundException::class.java)
        .hasMessage("Community Service Provider not found for id $providerId")
    }
  }

  @Nested
  inner class TaskList {
    @Test
    fun `allows incomplete drafts with no optional records`() {
      val referral = createDraftReferral()

      val result = dataFetcher.getTaskListData(referral.id)

      assertThat(result.referral.id).isEqualTo(referral.id)
      assertThat(result.person.id).isEqualTo(referral.personId)
      assertThat(result.additionalSupportNeeds).isNull()
      assertThat(result.riskInformation).isNull()
      assertThat(result.criminogenicNeeds).isNull()
      assertThat(result.communityServiceProvider).isNull()
      assertThat(result.probationPractitionerDetails).isNull()
      assertThat(result.offenceSentence).isNull()
    }

    @Test
    fun `fetches all saved task list data for the requested referral`() {
      val referral = createDraftReferral()
      val supportNeeds = saveSupportNeeds(referral)
      val criminogenicNeeds = saveCriminogenicNeeds(referral)
      val provider = referralHelper.getCommunityServiceProvider()
      referralHelper.createProviderAssignment(referral, provider)
      val risk = riskInformationRepository.save(
        RiskInformationFactory().withReferral(referral).withUpdatedBy(referral.createdBy).create(),
      )
      val practitioner = practitionerDetailsRepository.save(
        ProbationPractitionerDetails(
          id = UUID.randomUUID(),
          referralId = referral.id,
          name = "Jane Doe",
          updatedAt = OffsetDateTime.now(),
          updatedBy = referral.createdBy,
        ),
      )
      val offence = offenceSentenceRepository.save(
        ReferralOffenceSentence(
          id = UUID.randomUUID(),
          referralId = referral.id,
          personId = referral.personId,
          offence = "Theft",
          createdAt = OffsetDateTime.now(),
          createdBy = referral.createdBy,
        ),
      )
      val otherReferral = createDraftReferral(personRepository.findById(referral.personId).orElseThrow())
      saveSupportNeeds(otherReferral)
      saveCriminogenicNeeds(otherReferral)

      val result = dataFetcher.getTaskListData(referral.id)

      assertThat(result.referral.id).isEqualTo(referral.id)
      assertThat(result.person.id).isEqualTo(referral.personId)
      assertThat(result.additionalSupportNeeds?.id).isEqualTo(supportNeeds.id)
      assertThat(result.riskInformation?.id).isEqualTo(risk.id)
      assertThat(result.criminogenicNeeds?.id).isEqualTo(criminogenicNeeds.id)
      assertThat(result.communityServiceProvider?.id).isEqualTo(provider.id)
      assertThat(result.probationPractitionerDetails?.id).isEqualTo(practitioner.id)
      assertThat(result.offenceSentence?.id).isEqualTo(offence.id)
    }
  }

  @Nested
  inner class CheckDraftReferral {
    @Test
    fun `fetches the required data for checking the draft referral`() {
      val referral = createDraftReferral()
      val needs = saveSupportNeeds(referral)
      val criminogenicNeeds = saveCriminogenicNeeds(referral)
      val provider = referralHelper.getCommunityServiceProvider()
      referralHelper.createProviderAssignment(referral, provider)

      val result = dataFetcher.getCheckDraftReferralData(referral.id)

      assertThat(result.referral.id).isEqualTo(referral.id)
      assertThat(result.person.id).isEqualTo(referral.personId)
      assertThat(result.additionalSupportNeeds.id).isEqualTo(needs.id)
      assertThat(result.criminogenicNeeds.id).isEqualTo(criminogenicNeeds.id)
      assertThat(result.communityServiceProvider.id).isEqualTo(provider.id)
    }

    @Test
    fun `requires additional support needs`() {
      val referral = createDraftReferral()

      assertThatThrownBy { dataFetcher.getCheckDraftReferralData(referral.id) }
        .isInstanceOf(NotFoundException::class.java)
        .hasMessage("Additional support needs not found for referral ${referral.id}")
    }

    @Test
    fun `requires criminogenic needs`() {
      val referral = createDraftReferral()
      saveSupportNeeds(referral)

      assertThatThrownBy { dataFetcher.getCheckDraftReferralData(referral.id) }
        .isInstanceOf(NotFoundException::class.java)
        .hasMessage("Criminogenic needs not found for referral ${referral.id}")
    }

    @Test
    fun `requires a community service provider assignment`() {
      val referral = createDraftReferral()
      saveSupportNeeds(referral)
      saveCriminogenicNeeds(referral)

      assertThatThrownBy { dataFetcher.getCheckDraftReferralData(referral.id) }
        .isInstanceOf(NotFoundException::class.java)
        .hasMessage("Community service not found for referral ${referral.id}")
    }
  }

  private fun createDraftReferral(person: Person = referralHelper.createPerson()) = referralHelper.createDraftReferral(
    person,
    createdBy = referralHelper.ensureReferralUser().id,
  )

  private fun saveSupportNeeds(referral: Referral) = supportNeedsRepository.save(
    PersonAdditionalSupportNeedsFactory()
      .withReferral(referral)
      .withPerson(personRepository.findById(referral.personId).orElseThrow())
      .withCreatedBy(referral.createdBy)
      .withAdditionalSupportNeeded(true)
      .withPhysicalHealthDetails("Mobility support")
      .withInterpreterNeeded(true)
      .withInterpreterLanguage("Spanish")
      .create(),
  )

  private fun saveCriminogenicNeeds(referral: Referral) = criminogenicNeedsRepository.save(
    ReferralCriminogenicNeedsFactory()
      .withReferral(referral)
      .withUpdatedBy(referral.createdBy)
      .create(),
  )
}
