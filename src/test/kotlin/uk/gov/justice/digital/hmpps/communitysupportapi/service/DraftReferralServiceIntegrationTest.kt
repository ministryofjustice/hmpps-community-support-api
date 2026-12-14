package uk.gov.justice.digital.hmpps.communitysupportapi.service

import com.github.tomakehurst.wiremock.client.WireMock.aResponse
import com.github.tomakehurst.wiremock.client.WireMock.get
import com.github.tomakehurst.wiremock.client.WireMock.stubFor
import com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo
import com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo
import jakarta.validation.ValidationException
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.CodeDescriptionDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.SelectionDto
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.ProbationPractitionerDetails
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.ReferralOffenceSentence
import uk.gov.justice.digital.hmpps.communitysupportapi.exception.NotFoundException
import uk.gov.justice.digital.hmpps.communitysupportapi.integration.IntegrationTestBase
import uk.gov.justice.digital.hmpps.communitysupportapi.integration.ReferralTestSupport
import uk.gov.justice.digital.hmpps.communitysupportapi.model.AdditionalSupportNeedsRequest
import uk.gov.justice.digital.hmpps.communitysupportapi.model.CommunityServiceProviderRequest
import uk.gov.justice.digital.hmpps.communitysupportapi.model.CreateReferralRequest
import uk.gov.justice.digital.hmpps.communitysupportapi.model.NeedsInterpreterRequest
import uk.gov.justice.digital.hmpps.communitysupportapi.model.Pdu
import uk.gov.justice.digital.hmpps.communitysupportapi.model.ProbationOfficeSummary
import uk.gov.justice.digital.hmpps.communitysupportapi.model.UpdateProbationPractitionerDetailsRequest
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.CommunityServiceProviderRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.PersonAdditionalSupportNeedsRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.ProbationPractitionerDetailsRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.ReferralOffenceSentenceRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.ReferralProviderAssignmentRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.ReferralRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.testdata.ExternalApiResponse.CRN
import uk.gov.justice.digital.hmpps.communitysupportapi.testdata.ExternalApiResponse.createCprProbationPersonDto
import uk.gov.justice.digital.hmpps.communitysupportapi.testdata.ExternalApiResponse.createHomeOfficeInterest
import uk.gov.justice.digital.hmpps.communitysupportapi.testdata.ExternalApiResponse.createPersonDetailsAndCircumstances
import uk.gov.justice.digital.hmpps.communitysupportapi.testdata.factory.NDeliusOffenceAndSentenceDtoFactory
import uk.gov.justice.digital.hmpps.communitysupportapi.util.toJson
import java.time.OffsetDateTime
import java.util.*

private val COUNTY_DURHAM_AND_DARLINGTON_PDU_ID = UUID.fromString("63805267-d75e-485c-b8cd-ce15d63b6e7c")
private const val DARLINGTON_PROBATION_OFFICE_ID = 90
private const val DARLINGTON_PROBATION_OFFICE_NAME = "County Durham: Darlington Probation Office"

class DraftReferralServiceIntegrationTest : IntegrationTestBase() {

  @Autowired
  private lateinit var referralService: ReferralService

  @Autowired
  private lateinit var draftReferralService: DraftReferralService

  @Autowired
  private lateinit var referralHelper: ReferralTestSupport

  @Autowired
  private lateinit var personAdditionSupportNeedsRepository: PersonAdditionalSupportNeedsRepository

  @Autowired
  private lateinit var communityServiceProviderRepository: CommunityServiceProviderRepository

  @Autowired
  private lateinit var referralProviderAssignmentRepository: ReferralProviderAssignmentRepository

  @Autowired
  private lateinit var referralRepository: ReferralRepository

  @Autowired
  private lateinit var referralOffenceSentenceRepository: ReferralOffenceSentenceRepository

  @Autowired
  private lateinit var probationPractitionerDetailsRepository: ProbationPractitionerDetailsRepository

  @Autowired
  private lateinit var cprProbationService: CprProbationService

  @Autowired
  private lateinit var nDeliusService: NDeliusService

  @Autowired
  private lateinit var riskInformationService: RiskInformationService

  @Autowired
  private lateinit var referenceDataService: ReferenceDataService

  @Test
  fun `update additional information should be saved`() {
    val referralUser = referralHelper.ensureReferralUser()
    val createReferralRequest = setUpData()

    val result = referralService.createReferral(referralUser.id, createReferralRequest)
    val savedReferral = result.referral

    val supportNeeds = AdditionalSupportNeedsRequest(
      employmentResponsibilities = "Test employment responsibilities",
      caringResponsibilities = "Test caring responsibilities",
      needsAdditionalSupport = true,
    )

    val updatedResult = draftReferralService.upsertAdditionalSupportNeeds(
      savedReferral.id,
      referralUser.id,
      supportNeeds,
    )
    assertThat(updatedResult).isNotNull()

    val savedSupportNeeds = personAdditionSupportNeedsRepository.findByReferralId(savedReferral.id)
    assertThat(savedSupportNeeds).isNotNull()
    assertThat(savedSupportNeeds?.referralId).isEqualTo(savedReferral.id)
    assertThat(savedSupportNeeds?.personId).isEqualTo(savedReferral.personId)
    assertThat(savedSupportNeeds?.caringResponsibilitiesDetails).isEqualTo("Test caring responsibilities")
    assertThat(savedSupportNeeds?.additionalSupportNeeded).isTrue()
    assertThat(savedSupportNeeds?.physicalHealthDetails).isNull()
    assertThat(savedSupportNeeds?.mentalEmotionalHealthDetails).isNull()
    assertThat(savedSupportNeeds?.diversityDetails).isNull()
    assertThat(savedSupportNeeds?.employmentResponsibilitiesDetails).isEqualTo("Test employment responsibilities")
    assertThat(savedSupportNeeds?.locationTravelDetails).isNull()
    assertThat(savedSupportNeeds?.neurodiversityDetails).isNull()
    assertThat(savedSupportNeeds?.anythingElseDetails).isNull()
    assertThat(savedSupportNeeds?.interpreterNeeded).isNull()
    assertThat(savedSupportNeeds?.interpreterLanguage).isNull()
    assertThat(savedSupportNeeds?.createdBy).isEqualTo(referralUser.id)
  }

  @Test
  fun `update interpreter needs should be saved`() {
    val referralUser = referralHelper.ensureReferralUser()
    val createReferralRequest = setUpData()

    val result = referralService.createReferral(referralUser.id, createReferralRequest)
    val savedReferral = result.referral

    val interpreterNeeds = NeedsInterpreterRequest(
      needsInterpreter = true,
      language = "Spanish",
    )

    val updatedResult = draftReferralService.upsertNeedsInterpreter(
      savedReferral.id,
      referralUser.id,
      interpreterNeeds,
    )
    assertThat(updatedResult).isNotNull()

    val savedInterpreterNeeds = personAdditionSupportNeedsRepository.findByReferralId(savedReferral.id)
    assertThat(savedInterpreterNeeds).isNotNull()
    assertThat(savedInterpreterNeeds?.referralId).isEqualTo(savedReferral.id)
    assertThat(savedInterpreterNeeds?.personId).isEqualTo(savedReferral.personId)
    assertThat(savedInterpreterNeeds?.interpreterLanguage).isEqualTo("Spanish")
    assertThat(savedInterpreterNeeds?.interpreterNeeded).isTrue()
    assertThat(savedInterpreterNeeds?.createdBy).isEqualTo(referralUser.id)
  }

  @Test
  fun `update additional information should be saved without clearing needs interpreter information`() {
    val referralUser = referralHelper.ensureReferralUser()
    val createReferralRequest = setUpData()

    val result = referralService.createReferral(referralUser.id, createReferralRequest)
    val savedReferral = result.referral

    val interpreterNeeds = NeedsInterpreterRequest(
      needsInterpreter = true,
      language = "Spanish",
    )

    val updatedNeedsInterpreterResult = draftReferralService.upsertNeedsInterpreter(
      savedReferral.id,
      referralUser.id,
      interpreterNeeds,
    )
    assertThat(updatedNeedsInterpreterResult).isNotNull()

    val supportNeeds = AdditionalSupportNeedsRequest(
      employmentResponsibilities = "Test employment responsibilities",
      caringResponsibilities = "Test caring responsibilities",
      needsAdditionalSupport = true,
    )

    val updatedResult = draftReferralService.upsertAdditionalSupportNeeds(
      savedReferral.id,
      referralUser.id,
      supportNeeds,
    )
    assertThat(updatedResult).isNotNull()

    val savedResult = personAdditionSupportNeedsRepository.findByReferralId(savedReferral.id)
    assertThat(savedResult).isNotNull()
    assertThat(savedResult?.referralId).isEqualTo(savedReferral.id)
    assertThat(savedResult?.personId).isEqualTo(savedReferral.personId)
    assertThat(savedResult?.caringResponsibilitiesDetails).isEqualTo("Test caring responsibilities")
    assertThat(savedResult?.additionalSupportNeeded).isTrue()
    assertThat(savedResult?.physicalHealthDetails).isNull()
    assertThat(savedResult?.mentalEmotionalHealthDetails).isNull()
    assertThat(savedResult?.diversityDetails).isNull()
    assertThat(savedResult?.employmentResponsibilitiesDetails).isEqualTo("Test employment responsibilities")
    assertThat(savedResult?.locationTravelDetails).isNull()
    assertThat(savedResult?.neurodiversityDetails).isNull()
    assertThat(savedResult?.anythingElseDetails).isNull()
    assertThat(savedResult?.interpreterLanguage).isEqualTo("Spanish")
    assertThat(savedResult?.interpreterNeeded).isTrue()
    assertThat(savedResult?.createdBy).isEqualTo(referralUser.id)
  }

  @Test
  fun `update community service provider should be saved`() {
    val referralUser = referralHelper.ensureReferralUser()
    val createReferralRequest = setUpData()
    val communityServiceProvider = referralHelper.getCommunityServiceProvider()

    val result = referralService.createReferral(referralUser.id, createReferralRequest)
    val savedReferral = result.referral

    val newCommunityServiceProvider = communityServiceProviderRepository.findAll()
      .first { it.id != communityServiceProvider.id }

    val request = CommunityServiceProviderRequest(
      communityServiceProviderId = newCommunityServiceProvider.id,
    )

    val updatedResult = draftReferralService.upsertCommunityServiceProvider(savedReferral.id, request)
    assertThat(updatedResult).isNotNull()
    assertThat(updatedResult.communityServiceProviderId).isEqualTo(newCommunityServiceProvider.id)
    assertThat(updatedResult.communityServiceProviderName).isEqualTo(newCommunityServiceProvider.name)

    val assignments = referralProviderAssignmentRepository.findByReferralId(savedReferral.id)
    assertThat(assignments).hasSize(1)
    assertThat(assignments.first().referenceDataCommunityServiceProvider.id).isEqualTo(newCommunityServiceProvider.id)
  }

  @Test
  fun `update community service provider should throw not found for unknown referral`() {
    val unknownCommunityServiceProvider = referralHelper.getCommunityServiceProvider()

    val request = CommunityServiceProviderRequest(
      communityServiceProviderId = unknownCommunityServiceProvider.id,
    )

    assertThatThrownBy { draftReferralService.upsertCommunityServiceProvider(UUID.randomUUID(), request) }
      .isInstanceOf(NotFoundException::class.java)
  }

  @Test
  fun `update community service provider should throw not found for unknown community service provider`() {
    val referralUser = referralHelper.ensureReferralUser()
    val createReferralRequest = setUpData()

    val result = referralService.createReferral(referralUser.id, createReferralRequest)
    val savedReferral = result.referral

    val request = CommunityServiceProviderRequest(
      communityServiceProviderId = UUID.randomUUID(),
    )

    assertThatThrownBy { draftReferralService.upsertCommunityServiceProvider(savedReferral.id, request) }
      .isInstanceOf(NotFoundException::class.java)
  }

  @Test
  fun getAdditionalInformationForTheDeliveryPartnerSmokeTest() {
    val referralUser = referralHelper.ensureReferralUser()
    val createReferralRequest = setUpData()

    val referralCreationResult = referralService.createReferral(referralUser.id, createReferralRequest)
    val savedReferral = referralCreationResult.referral
    // create the selection to the database
    val yesSelectedRequest = SelectionDto.Yes("extra information for delivery partner")
    val response1 = draftReferralService.updateAdditionalInformationForTheDeliveryPartner(
      savedReferral.id,
      yesSelectedRequest,
      OffsetDateTime.now(),
    )
    assertThat(response1.details).isEqualTo(SelectionDto.Yes("extra information for delivery partner"))

    // retrieve the selection from the database
    val response2 = draftReferralService.getAdditionalInformationForTheDeliveryPartner(savedReferral.id)
    assertThat(response2.details).isEqualTo(SelectionDto.Yes("extra information for delivery partner"))

    // update the selection in the database
    val noSelectionRequest = SelectionDto.No
    val response3 = draftReferralService.updateAdditionalInformationForTheDeliveryPartner(
      savedReferral.id,
      noSelectionRequest,
      OffsetDateTime.now(),
    )
    assertThat(response3.details).isEqualTo(SelectionDto.No)

    // check the selection in the database
    val response4 = draftReferralService.getAdditionalInformationForTheDeliveryPartner(savedReferral.id)
    assertThat(response4.details).isEqualTo(SelectionDto.No)
  }

  @Nested
  inner class AdditionalInformationForTheDeliveryPartner {

    @Test
    fun `should give unanswered when unpopulated in referral`() {
      val referralUser = referralHelper.ensureReferralUser()
      val person = referralHelper.createPerson(firstName = "Robert", lastName = "Smith")
      val referral = referralHelper.createDraftReferral(person = person, createdBy = referralUser.id)

      val result = draftReferralService.getAdditionalInformationForTheDeliveryPartner(referral.id)

      assertThat(result.refereeName.firstName).isEqualTo("Robert")
      assertThat(result.refereeName.lastName).isEqualTo("Smith")
      assertThat(result.refereeName.middleName).isNull()
      assertThat(result.details).isEqualTo(SelectionDto.Unanswered)
    }

    @Test
    fun `should give no when hasAdditionalInformationForTheDeliveryPartner is false`() {
      val referralUser = referralHelper.ensureReferralUser()
      val person = referralHelper.createPerson(firstName = "Robert", lastName = "Smith")
      val referral = referralHelper.createDraftReferral(person = person, createdBy = referralUser.id)

      draftReferralService.updateAdditionalInformationForTheDeliveryPartner(referral.id, SelectionDto.No, OffsetDateTime.now())

      val result = draftReferralService.getAdditionalInformationForTheDeliveryPartner(referral.id)

      assertThat(result.refereeName.firstName).isEqualTo("Robert")
      assertThat(result.refereeName.lastName).isEqualTo("Smith")
      assertThat(result.refereeName.middleName).isNull()
      assertThat(result.details).isEqualTo(SelectionDto.No)
    }

    @Test
    fun `should give yes with the stored value when hasAdditionalInformationForTheDeliveryPartner is true`() {
      val referralUser = referralHelper.ensureReferralUser()
      val person = referralHelper.createPerson(firstName = "Robert", lastName = "Smith")
      val referral = referralHelper.createDraftReferral(person = person, createdBy = referralUser.id)
      val value = "extra information for delivery partner"

      draftReferralService.updateAdditionalInformationForTheDeliveryPartner(referral.id, SelectionDto.Yes(value), OffsetDateTime.now())

      val result = draftReferralService.getAdditionalInformationForTheDeliveryPartner(referral.id)

      assertThat(result.refereeName.firstName).isEqualTo("Robert")
      assertThat(result.refereeName.lastName).isEqualTo("Smith")
      assertThat(result.refereeName.middleName).isNull()
      assertThat(result.details).isEqualTo(SelectionDto.Yes(value))
    }

    @Test
    fun `updateAdditionalInformationForTheDeliveryPartner with no additional information should be saved`() {
      val referralUser = referralHelper.ensureReferralUser()
      val person = referralHelper.createPerson(firstName = "Robert", lastName = "Smith")
      val referral = referralHelper.createDraftReferral(person = person, createdBy = referralUser.id)
      val updatedAt = OffsetDateTime.parse("2026-08-26T12:00:00Z")

      val result = draftReferralService.updateAdditionalInformationForTheDeliveryPartner(referral.id, SelectionDto.No, updatedAt)

      val saved = referralRepository.findById(referral.id).get()
      assertThat(saved.id).isEqualTo(referral.id)
      assertThat(saved.personId).isEqualTo(person.id)
      assertThat(saved.personIdentifier).isEqualTo(person.identifier)
      assertThat(saved.createdBy).isEqualTo(referralUser.id)
      assertThat(saved.updatedAt).isEqualTo(updatedAt)
      assertThat(saved.hasAdditionalInformationForTheDeliveryPartner).isFalse()
      assertThat(saved.additionalInformationForTheDeliveryPartner).isNull()

      assertThat(result.refereeName.firstName).isEqualTo("Robert")
      assertThat(result.refereeName.lastName).isEqualTo("Smith")
      assertThat(result.refereeName.middleName).isNull()
      assertThat(result.details).isEqualTo(SelectionDto.No)
    }

    @Test
    fun `should throw when referral is in an invalid selection state`() {
      val referralUser = referralHelper.ensureReferralUser()
      val person = referralHelper.createPerson(firstName = "Robert", lastName = "Smith")
      val referral = referralHelper.createDraftReferral(person = person, createdBy = referralUser.id)

      referral.hasAdditionalInformationForTheDeliveryPartner = true
      referral.additionalInformationForTheDeliveryPartner = null
      referralRepository.save(referral)

      assertThatThrownBy { draftReferralService.getAdditionalInformationForTheDeliveryPartner(referral.id) }
        .isInstanceOf(IllegalStateException::class.java)
        .hasMessage("Invalid Selection state: selected=true, value=null")
    }
  }

  @Nested
  inner class UpsertProbationPractitionerDetails {

    @Test
    fun `should create a new record including the phone number when none exists`() {
      val referralUser = referralHelper.ensureReferralUser()
      val person = referralHelper.createPerson()
      val referral = referralHelper.createDraftReferral(person = person, createdBy = referralUser.id)

      val request = UpdateProbationPractitionerDetailsRequest(
        name = "Jane Doe",
        jobRole = "Probation practitioner",
        emailAddress = "jane.doe@example.com",
        pduId = COUNTY_DURHAM_AND_DARLINGTON_PDU_ID,
        probationOfficeId = DARLINGTON_PROBATION_OFFICE_ID,
        teamPhoneNumber = "0123456789",
        phoneNumber = "0987654321",
        ppDetailsFoundAndCorrect = true,
      )

      val result = draftReferralService.upsertProbationPractitionerDetails(referral.id, referralUser.id, request)

      val saved = probationPractitionerDetailsRepository.findByReferralId(referral.id)
      assertThat(saved).isNotNull()
      assertThat(saved?.referralId).isEqualTo(referral.id)
      assertThat(saved?.name).isEqualTo("Jane Doe")
      assertThat(saved?.pdu).isEqualTo(COUNTY_DURHAM_AND_DARLINGTON_PDU_ID)
      assertThat(saved?.probationOffice).isEqualTo(DARLINGTON_PROBATION_OFFICE_ID)
      assertThat(saved?.teamPhoneNumber).isEqualTo("0123456789")
      assertThat(saved?.phoneNumber).isEqualTo("0987654321")
      assertThat(saved?.updatedBy).isEqualTo(referralUser.id)

      assertThat(result.pdu).isEqualTo(Pdu(id = COUNTY_DURHAM_AND_DARLINGTON_PDU_ID, name = "County Durham and Darlington"))
      assertThat(result.probationOffice).isEqualTo(ProbationOfficeSummary(id = DARLINGTON_PROBATION_OFFICE_ID, name = DARLINGTON_PROBATION_OFFICE_NAME))
      assertThat(result.phoneNumber).isEqualTo("0987654321")
      assertThat(result.teamPhoneNumber).isEqualTo("0123456789")
    }

    @Test
    fun `should update the phone number on an existing record`() {
      val referralUser = referralHelper.ensureReferralUser()
      val person = referralHelper.createPerson()
      val referral = referralHelper.createDraftReferral(person = person, createdBy = referralUser.id)

      probationPractitionerDetailsRepository.save(
        ProbationPractitionerDetails(
          id = UUID.randomUUID(),
          referralId = referral.id,
          name = "Jane Doe",
          phoneNumber = "0000000000",
          updatedAt = OffsetDateTime.now(),
          updatedBy = referralUser.id,
        ),
      )

      val request = UpdateProbationPractitionerDetailsRequest(
        name = "Jane Doe",
        phoneNumber = "0987654321",
      )

      val result = draftReferralService.upsertProbationPractitionerDetails(referral.id, referralUser.id, request)

      val updated = probationPractitionerDetailsRepository.findByReferralId(referral.id)
      assertThat(updated).isNotNull()
      assertThat(updated?.phoneNumber).isEqualTo("0987654321")
      assertThat(updated?.updatedBy).isEqualTo(referralUser.id)
      assertThat(result.phoneNumber).isEqualTo("0987654321")
    }
  }

  @Nested
  inner class SentenceSelection {
    @Test
    fun `returns candidates including null dates without saving`() {
      val referralUser = referralHelper.ensureReferralUser()
      val person = referralHelper.createPerson()
      val referral = referralHelper.createDraftReferral(person = person, createdBy = referralUser.id)
      val jsonRecord = NDeliusOffenceAndSentenceDtoFactory()
        .withEventId(1L)
        .withOffence(CodeDescriptionDto("THEFT", "Theft"))
        .withOffenceSubCategory(CodeDescriptionDto("SHOP", "Shoplifting"))
        .withOutcome(CodeDescriptionDto("CO", "Community order"))
        .withoutSentenceEndDate()
        .createAsJson()

      stubFor(
        get(urlEqualTo("/case/$CRN/offence-and-sentence"))
          .willReturn(
            aResponse()
              .withStatus(200)
              .withHeader("Content-Type", "application/json")
              .withBody("[$jsonRecord]"),
          ),
      )

      val result = draftReferralService.getSentenceCandidates(referral.id)

      assertThat(result.candidates.single().sentenceId).isEqualTo("9007199254740993")
      assertThat(result.candidates.single().sentenceEndDate).isNull()
      assertThat(referralOffenceSentenceRepository.findByReferralId(referral.id)).isNull()
    }

    @Test
    fun `changing selection keeps licence details`() {
      val referralUser = referralHelper.ensureReferralUser()
      val person = referralHelper.createPerson()
      val referral = referralHelper.createDraftReferral(person = person, createdBy = referralUser.id)
      val existing = referralOffenceSentenceRepository.save(
        ReferralOffenceSentence(
          id = UUID.randomUUID(),
          referral = referral,
          personId = person.id,
          sentenceEventId = 1,
          hasLicenceConditionsOrZones = true,
          licenceConditionsOrZonesDetails = "Existing details",
          createdAt = OffsetDateTime.now(),
          createdBy = referralUser.id,
        ),
      )
      val jsonRecord = NDeliusOffenceAndSentenceDtoFactory()
        .withEventId(1L)
        .withOffence(CodeDescriptionDto("THEFT", "Theft"))
        .withOffenceSubCategory(CodeDescriptionDto("SHOP", "Shoplifting"))
        .withOutcome(CodeDescriptionDto("CO", "Community order"))
        .withoutSentenceEndDate()
        .createAsJson()

      stubFor(
        get(urlEqualTo("/case/$CRN/offence-and-sentence"))
          .willReturn(
            aResponse()
              .withStatus(200)
              .withHeader("Content-Type", "application/json")
              .withBody("[$jsonRecord]"),
          ),
      )

      val result = draftReferralService.selectSentence(
        referral.id,
        referralUser.id,
        "9007199254740993",
      )

      assertThat(result.offenceSentenceInfo.sentenceId).isEqualTo("9007199254740993")
      assertThat(result.offenceSentenceInfo.licenceConditionsOrZonesDetails).isEqualTo("Existing details")
      assertThat(referralOffenceSentenceRepository.findByReferralId(referral.id)?.id).isEqualTo(existing.id)
    }

    @Test
    fun `rejects a sentence not returned for the person`() {
      val referralUser = referralHelper.ensureReferralUser()
      val person = referralHelper.createPerson()
      val referral = referralHelper.createDraftReferral(person = person, createdBy = referralUser.id)
      val jsonRecord = NDeliusOffenceAndSentenceDtoFactory()
        .withEventId(1L)
        .withOffence(CodeDescriptionDto("THEFT", "Theft"))
        .withOffenceSubCategory(CodeDescriptionDto("SHOP", "Shoplifting"))
        .withOutcome(CodeDescriptionDto("CO", "Community order"))
        .withoutSentenceEndDate()
        .createAsJson()

      stubFor(
        get(urlEqualTo("/case/$CRN/offence-and-sentence"))
          .willReturn(
            aResponse()
              .withStatus(200)
              .withHeader("Content-Type", "application/json")
              .withBody("[$jsonRecord]"),
          ),
      )

      assertThatThrownBy {
        draftReferralService.selectSentence(referral.id, referralUser.id, "999")
      }.isInstanceOf(ValidationException::class.java)
        .hasMessage("Selected sentence is no longer available")

      assertThat(referralOffenceSentenceRepository.findByReferralId(referral.id)).isNull()
    }
  }

  @Nested
  inner class GetOffenceSentenceDetails {
    @Test
    fun `should return offence and sentence details from nDelius`() {
      val referralUser = referralHelper.ensureReferralUser()
      val person = referralHelper.createPerson()
      val referral = referralHelper.createDraftReferral(person = person, createdBy = referralUser.id)

      val jsonRecord = NDeliusOffenceAndSentenceDtoFactory()
        .withEventId(1)
        .withOffence(CodeDescriptionDto("OFF", "Offence"))
        .withOffenceSubCategory(CodeDescriptionDto("SUB", "Sub category"))
        .withOutcome(CodeDescriptionDto("OUT", "Outcome"))
        .withSentenceEndDate("2026-11-26T09:00Z")
        .createAsJson()

      stubFor(
        get(urlEqualTo("/case/$CRN/offence-and-sentence"))
          .willReturn(
            aResponse()
              .withStatus(200)
              .withHeader("Content-Type", "application/json")
              .withBody("[$jsonRecord]"),
          ),
      )

      // When
      val result = draftReferralService.getOffenceSentenceDetails(referral.id)

      assertThat(result).isNotNull
      assertThat(result.offenceSentenceInfo.offence).isEqualTo("Offence")
      assertThat(result.offenceSentenceInfo.sentenceId).isEqualTo("1")
    }
  }

  private fun setUpData(): CreateReferralRequest {
    val crn = "X123456"
    stubFor(
      get(urlPathEqualTo("/person/probation/$crn"))
        .willReturn(
          aResponse()
            .withStatus(200)
            .withHeader("Content-Type", "application/json")
            .withBody(createCprProbationPersonDto(crn).toJson()),
        ),
    )
    stubFor(
      get(urlEqualTo("/case/$crn"))
        .willReturn(
          aResponse()
            .withStatus(200)
            .withHeader("Content-Type", "application/json")
            .withBody(createPersonDetailsAndCircumstances()),
        ),
    )
    stubFor(
      get(urlEqualTo("/case/$crn/home-office-interest"))
        .willReturn(
          aResponse()
            .withStatus(200)
            .withHeader("Content-Type", "application/json")
            .withBody(createHomeOfficeInterest()),
        ),
    )
    return CreateReferralRequest(personIdentifier = crn)
  }
}
