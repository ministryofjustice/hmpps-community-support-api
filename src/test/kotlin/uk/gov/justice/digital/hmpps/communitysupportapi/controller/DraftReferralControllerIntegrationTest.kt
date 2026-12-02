package uk.gov.justice.digital.hmpps.communitysupportapi.controller

import com.github.tomakehurst.wiremock.client.WireMock.aResponse
import com.github.tomakehurst.wiremock.client.WireMock.get
import com.github.tomakehurst.wiremock.client.WireMock.stubFor
import com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo
import com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo
import com.github.tomakehurst.wiremock.client.WireMock.urlPathMatching
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.whenever
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpMethod.GET
import org.springframework.http.HttpMethod.PATCH
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.test.web.reactive.server.expectBody
import uk.gov.justice.digital.hmpps.communitysupportapi.authorization.UserMapper
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.AdditionalSupportNeedsBffResponseDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.AreaConfirmationBffResponseDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.CheckDraftReferralDetailsBffResponseDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.CodeDescriptionDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.CommunityServiceProviderBffResponseDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.ContactDetailsDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.NeedsInterpreterBffResponseDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.OffenceSentenceInfoBffResponseDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.ProbationPractitionerDetailsBffResponseDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.RefereeNameDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.ReferralCriminogenicNeedsDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.SelectionDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.TaskListStatusItem
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.TaskListStatusResponseDto
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.ProbationPractitionerDetails
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.Referral
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.ReferralCriminogenicNeeds
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.ReferralOffenceSentence
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.ReferralProviderAssignment
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.ReferralUser
import uk.gov.justice.digital.hmpps.communitysupportapi.integration.IntegrationTestBase
import uk.gov.justice.digital.hmpps.communitysupportapi.integration.ReferralTestSupport
import uk.gov.justice.digital.hmpps.communitysupportapi.model.AdditionalSupportNeedsRequest
import uk.gov.justice.digital.hmpps.communitysupportapi.model.CommunityServiceProviderRequest
import uk.gov.justice.digital.hmpps.communitysupportapi.model.CriminogenicNeedsRequest
import uk.gov.justice.digital.hmpps.communitysupportapi.model.NeedsInterpreterRequest
import uk.gov.justice.digital.hmpps.communitysupportapi.model.Pdu
import uk.gov.justice.digital.hmpps.communitysupportapi.model.ProbationOfficeSummary
import uk.gov.justice.digital.hmpps.communitysupportapi.model.UpdateOffenceSentenceRequest
import uk.gov.justice.digital.hmpps.communitysupportapi.model.UpdateProbationPractitionerDetailsRequest
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.CommunityServiceProviderRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.PduRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.PersonAdditionalSupportNeedsRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.PersonRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.ProbationPractitionerDetailsRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.ReferralCriminogenicNeedsRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.ReferralOffenceSentenceRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.ReferralProviderAssignmentRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.ReferralRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.RiskInformationRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.testdata.ExternalApiResponse.CRN
import uk.gov.justice.digital.hmpps.communitysupportapi.testdata.ExternalApiResponse.PRISONER_NUMBER
import uk.gov.justice.digital.hmpps.communitysupportapi.testdata.ExternalApiResponse.arnsRoshRiskJson
import uk.gov.justice.digital.hmpps.communitysupportapi.testdata.ExternalApiResponse.cprPrisonPersonJson
import uk.gov.justice.digital.hmpps.communitysupportapi.testdata.ExternalApiResponse.cprProbationPersonJson
import uk.gov.justice.digital.hmpps.communitysupportapi.testdata.ExternalApiResponse.createCommunityManagerDto
import uk.gov.justice.digital.hmpps.communitysupportapi.testdata.ExternalApiResponse.createHomeOfficeInterest
import uk.gov.justice.digital.hmpps.communitysupportapi.testdata.ExternalApiResponse.createPersonDetailsAndCircumstances
import uk.gov.justice.digital.hmpps.communitysupportapi.testdata.factory.NDeliusOffenceAndSentenceDtoFactory
import uk.gov.justice.digital.hmpps.communitysupportapi.testdata.factory.PersonAdditionalDetailsFactory
import uk.gov.justice.digital.hmpps.communitysupportapi.testdata.factory.PersonAdditionalSupportNeedsFactory
import uk.gov.justice.digital.hmpps.communitysupportapi.testdata.factory.ReferralCriminogenicNeedsFactory
import uk.gov.justice.digital.hmpps.communitysupportapi.testdata.factory.RiskInformationFactory
import uk.gov.justice.digital.hmpps.communitysupportapi.util.toFormattedDateOfBirthLong
import uk.gov.justice.hmpps.kotlin.auth.HmppsAuthenticationHolder
import java.time.LocalDate
import java.time.OffsetDateTime
import java.util.UUID

private val COUNTY_DURHAM_AND_DARLINGTON_PDU_ID = UUID.fromString("63805267-d75e-485c-b8cd-ce15d63b6e7c")
private val GATESHEAD_AND_SOUTH_TYNESIDE_PDU_ID = UUID.fromString("8b753a64-fdba-4c3a-9347-fd3d7dc5da06")
private const val DARLINGTON_PROBATION_OFFICE_ID = 90
private const val DARLINGTON_PROBATION_OFFICE_NAME = "County Durham: Darlington Probation Office"

class DraftReferralControllerIntegrationTest : IntegrationTestBase() {

  @Autowired
  private lateinit var personRepository: PersonRepository

  @Autowired
  private lateinit var referralRepository: ReferralRepository

  @Autowired
  private lateinit var personAdditionalSupportNeedsRepository: PersonAdditionalSupportNeedsRepository

  @Autowired
  private lateinit var riskInformationRepository: RiskInformationRepository

  @Autowired
  private lateinit var pduRepository: PduRepository

  @Autowired
  private lateinit var referralCriminogenicNeedsRepository: ReferralCriminogenicNeedsRepository

  @Autowired
  private lateinit var referralHelper: ReferralTestSupport

  @Autowired
  private lateinit var communityServiceProviderRepository: CommunityServiceProviderRepository

  @Autowired
  private lateinit var referralProviderAssignmentRepository: ReferralProviderAssignmentRepository

  @Autowired
  private lateinit var referralOffenceSentenceRepository: ReferralOffenceSentenceRepository

  @Autowired
  private lateinit var probationPractitionerDetailsRepository: ProbationPractitionerDetailsRepository

  @MockitoBean
  private lateinit var userMapper: UserMapper

  private lateinit var testUser: ReferralUser

  private fun stubOffenceAndSentenceCandidates(crn: String, vararg candidates: String) {
    stubFor(
      get(urlEqualTo("/case/$crn/offence-and-sentence"))
        .willReturn(
          aResponse()
            .withStatus(200)
            .withHeader("Content-Type", "application/json")
            .withBody(candidates.joinToString(prefix = "[", postfix = "]")),
        ),
    )
  }

  private fun offenceAndSentenceCandidate(
    eventId: Long,
    offence: String,
    offenceSubCategory: String,
    outcome: String,
    sentenceEndDate: String,
  ): String = NDeliusOffenceAndSentenceDtoFactory()
    .withEventId(eventId)
    .withOffence(CodeDescriptionDto("OFF-$eventId", offence))
    .withOffenceSubCategory(CodeDescriptionDto("SUB-$eventId", offenceSubCategory))
    .withOutcome(CodeDescriptionDto("OUT-$eventId", outcome))
    .withSentenceEndDate(sentenceEndDate)
    .createAsJson()

  private fun stubCprPrisonPerson(prisonNumber: String, hasCrns: Boolean = true) {
    stubFor(
      get(urlPathEqualTo("/person/prison/$prisonNumber"))
        .willReturn(
          aResponse()
            .withStatus(200)
            .withHeader("Content-Type", "application/json")
            .withBody(cprPrisonPersonJson(prisonNumber, hasCrns)),
        ),
    )
  }

  private fun persistSentenceSnapshot(
    referral: Referral,
    personId: UUID,
    createdBy: UUID,
    sentenceEventId: Long?,
    hasLicenceConditionsOrZones: Boolean? = null,
  ) {
    referralOffenceSentenceRepository.save(
      ReferralOffenceSentence(
        id = UUID.randomUUID(),
        referral = referral,
        personId = personId,
        sentenceEventId = sentenceEventId,
        offence = "Theft",
        offenceSubCategory = "Shoplifting",
        outcome = "Community order",
        sentenceEndDate = LocalDate.of(2026, 3, 1),
        hasLicenceConditionsOrZones = hasLicenceConditionsOrZones,
        createdAt = OffsetDateTime.now(),
        createdBy = createdBy,
      ),
    )
  }

  @Nested
  @DisplayName("GET /bff/draft-referral/check-draft-referral-details/{referralId}")
  inner class CheckDraftReferralDetailsEndpoint {

    @BeforeEach
    fun setup() {
      testDataCleaner.cleanAllTables()
      testUser = referralHelper.ensureReferralUser()
    }

    @Test
    fun `should return unauthorized if no token`() {
      assertUnauthorized(GET, "/bff/draft-referral/check-draft-referral-details/${UUID.randomUUID()}")
    }

    @Test
    fun `should return forbidden if no role`() {
      assertForbiddenNoRole(GET, "/bff/draft-referral/check-draft-referral-details/${UUID.randomUUID()}")
    }

    @Test
    fun `should return forbidden if wrong role`() {
      assertForbiddenWrongRole(GET, "/bff/draft-referral/check-draft-referral-details/${UUID.randomUUID()}")
    }

    @Test
    fun `should return OK with draft referral and person details`() {
      stubFor(
        get(urlEqualTo("/risks/crn/$CRN"))
          .willReturn(
            aResponse()
              .withStatus(200)
              .withHeader("Content-Type", "application/json")
              .withBody(arnsRoshRiskJson()),
          ),
      )
      stubFor(
        get(urlEqualTo("/person/probation/$CRN"))
          .willReturn(
            aResponse()
              .withStatus(200)
              .withHeader("Content-Type", "application/json")
              .withBody(cprProbationPersonJson(CRN)),
          ),
      )
      stubFor(
        get(urlEqualTo("/case/$CRN"))
          .willReturn(
            aResponse()
              .withStatus(200)
              .withHeader("Content-Type", "application/json")
              .withBody(createPersonDetailsAndCircumstances()),
          ),
      )

      stubFor(
        get(urlEqualTo("/case/$CRN/home-office-interest"))
          .willReturn(
            aResponse()
              .withStatus(200)
              .withHeader("Content-Type", "application/json")
              .withBody(createHomeOfficeInterest()),
          ),
      )

      val person = referralHelper.createPerson(identifier = CRN)
      person.additionalDetails = PersonAdditionalDetailsFactory()
        .withPerson(person)
        .withEthnicity("White")
        .withPreferredLanguage("")
        .withNeurodiverseConditions("None")
        .withReligionOrBelief("Christianity")
        .withAddress("1, Test Street, Testville, TE1 1ST")
        .withPhoneNumber("01234567890")
        .withEmailAddress("john.smith@example.com")
        .create()
      personRepository.save(person)
      val referral = referralHelper.createDraftReferral(person, createdBy = testUser.id)
      persistSentenceSnapshot(referral, person.id, testUser.id, sentenceEventId = 5101L)
      stubNDeliusPersonalDetails()

      val supportNeeds = PersonAdditionalSupportNeedsFactory()
        .withReferral(referral)
        .withPerson(person)
        .withCreatedBy(testUser.id)
        .withAdditionalSupportNeeded(true)
        .withCaringResponsibilitiesDetails("Lorem ipsum dolor sit amet")
        .create()
      personAdditionalSupportNeedsRepository.save(supportNeeds)

      val riskInfo = RiskInformationFactory()
        .withReferral(referral)
        .withUpdatedBy(testUser.id)
        .create()
      riskInformationRepository.save(riskInfo)

      val needs = ReferralCriminogenicNeedsFactory()
        .withReferral(referral)
        .withUpdatedBy(testUser.id)
        .create()
      referralCriminogenicNeedsRepository.save(needs)

      val communityServiceProvider = communityServiceProviderRepository.findById(UUID.fromString("bc852b9d-1997-4ce4-ba7f-cd1759e15d2b"))
        .orElseThrow()
      val referralAssignment = ReferralProviderAssignment(
        UUID.randomUUID(),
        referral,
        communityServiceProvider,
      )
      referralProviderAssignmentRepository.save(referralAssignment)

      probationPractitionerDetailsRepository.save(
        ProbationPractitionerDetails(
          UUID.randomUUID(),
          referral.id,
          "pp name",
          "role",
          "pp@email.com",
          COUNTY_DURHAM_AND_DARLINGTON_PDU_ID,
          42,
          "01234567890",
          "01234567890",
          true,
          OffsetDateTime.now(),
          testUser.id,
        ),
      )

      webTestClient.get()
        .uri("/bff/draft-referral/check-draft-referral-details/${referral.id}")
        .headers(setAuthorisation())
        .exchange()
        .expectStatus()
        .isOk
        .expectBody<CheckDraftReferralDetailsBffResponseDto>()
        .consumeWith { response ->
          val body = response.responseBody!!
          body.id shouldBe referral.id
          body.referenceNumber shouldBe referral.referenceNumber
          body.personDetailsTableData.name.firstName shouldBe person.firstName
          body.personDetailsTableData.name.lastName shouldBe person.lastName
          body.personDetailsTableData.crn shouldBe CRN
          body.personDetailsTableData.prisonNumber shouldBe null
          body.personDetailsTableData.dateOfBirth shouldBe person.dateOfBirth
          body.personDetailsTableData.preferredLanguage shouldBe "English"
          body.personDetailsTableData.disabilities.map { it.description } shouldBe listOf("Blind")
          body.personDetailsTableData.personalCircumstances.map { it.description } shouldBe listOf("Relationships", "Employment", "Dependants")
          body.equalityDetailsTableData.ethnicity shouldBe person.additionalDetails?.ethnicity
          body.equalityDetailsTableData.religionOrBelief shouldBe person.additionalDetails?.religionOrBelief
          body.equalityDetailsTableData.sex shouldBe person.gender
          body.contactDetailsTableData.phoneNumber shouldBe person.additionalDetails?.phoneNumber
          body.contactDetailsTableData.email shouldBe person.additionalDetails?.emailAddress
          body.contactDetailsTableData.address shouldBe person.additionalDetails?.address
          body.riskInformationDetailsTableData shouldBe CheckDraftReferralDetailsBffResponseDto.DraftRiskInformationDetailsTableDataDto(
            whoIsAtRisk = "Staff and public are at risk",
            natureOfRisk = "Risk of violence",
            riskImminence = "Risk is imminent in community",
            riskOfSelfHarm = "Current self harm concerns",
            riskOfSuicide = "Current suicide concerns",
            riskToSelfHostelSetting = "Don't know",
            riskToSelfVulnerability = "Vulnerability concerns noted",
          )
          body.additionalSupportNeedsDetailsTableData shouldBe CheckDraftReferralDetailsBffResponseDto.DraftAdditionalSupportNeedsDetailsTableDataDto(
            caringResponsibilities = "Lorem ipsum dolor sit amet",
          )
          body.personNeedsDetailsTableData shouldBe CheckDraftReferralDetailsBffResponseDto.DraftPersonNeedsDetailsTableDataDto()
          body.referralAreaTableData shouldBe CheckDraftReferralDetailsBffResponseDto.DraftReferralAreaTableDataDto("Cleveland")
          body.mainPocDetailsTableData shouldBe CheckDraftReferralDetailsBffResponseDto.DraftMainPOCDetailsTableDataDto(
            true,
            "pp name",
            "role",
            "pp@email.com",
            "01234567890",
            "County Durham and Darlington",
            "Greater Manchester: Moss Side Probation Office",
            "01234567890",
          )
          body.additionalInformationDetailsTableData.ofHomeOfficeInterest shouldBe true
          body.additionalInformationDetailsTableData.homeOfficeInterestNotes shouldBe "Is of interest"
          body.additionalInformationDetailsTableData.offenderPersonalityDisorderPathway shouldBe "N/A"
        }
    }

    @Test
    fun `should retrieve nDelius details using the CRN for a person identified by prison number`() {
      stubFor(
        get(urlEqualTo("/person/probation/$PRISONER_NUMBER"))
          .willReturn(
            aResponse()
              .withStatus(200)
              .withHeader("Content-Type", "application/json")
              .withBody(cprProbationPersonJson(PRISONER_NUMBER)),
          ),
      )
      val person = referralHelper.createPerson(identifier = PRISONER_NUMBER)
      val referral = referralHelper.createDraftReferral(person, createdBy = testUser.id)
      persistSentenceSnapshot(referral, person.id, testUser.id, sentenceEventId = 5102L)
      stubCprPrisonPerson(person.identifier)
      stubNDeliusPersonalDetails()

      val supportNeeds = PersonAdditionalSupportNeedsFactory()
        .withReferral(referral)
        .withPerson(person)
        .withCreatedBy(testUser.id)
        .create()
      personAdditionalSupportNeedsRepository.save(supportNeeds)

      val needs = ReferralCriminogenicNeedsFactory()
        .withReferral(referral)
        .withUpdatedBy(testUser.id)
        .create()
      referralCriminogenicNeedsRepository.save(needs)

      val communityServiceProvider = communityServiceProviderRepository.findById(UUID.fromString("bc852b9d-1997-4ce4-ba7f-cd1759e15d2b"))
        .orElseThrow()
      val referralAssignment = ReferralProviderAssignment(
        UUID.randomUUID(),
        referral,
        communityServiceProvider,
      )
      referralProviderAssignmentRepository.save(referralAssignment)

      probationPractitionerDetailsRepository.save(
        ProbationPractitionerDetails(
          UUID.randomUUID(),
          referral.id,
          "pp name",
          "role",
          "pp@email.com",
          COUNTY_DURHAM_AND_DARLINGTON_PDU_ID,
          42,
          "01234567890",
          "01234567890",
          true,
          updatedAt = OffsetDateTime.now(),
          testUser.id,
        ),
      )

      webTestClient.get()
        .uri("/bff/draft-referral/check-draft-referral-details/${referral.id}")
        .headers(setAuthorisation())
        .exchange()
        .expectStatus()
        .isOk
        .expectBody<CheckDraftReferralDetailsBffResponseDto>()
        .consumeWith { response ->
          val body = response.responseBody!!

          body.personDetailsTableData.crn shouldBe null
          body.personDetailsTableData.prisonNumber shouldBe person.identifier
          body.personDetailsTableData.disabilities.map { it.description } shouldBe listOf("Blind")
          body.personDetailsTableData.personalCircumstances.map { it.description } shouldBe listOf("Relationships", "Employment", "Dependants")
        }
    }

    @Test
    fun `should return empty list for circumstances and disabilities when prison person has no known CRNs`() {
      val cprPrisonPersonJson = cprPrisonPersonJson(PRISONER_NUMBER, false)
      stubFor(
        get(urlEqualTo("/person/probation/$PRISONER_NUMBER"))
          .willReturn(
            aResponse()
              .withStatus(200)
              .withHeader("Content-Type", "application/json")
              .withBody(cprPrisonPersonJson),
          ),
      )
      val person = referralHelper.createPerson(identifier = PRISONER_NUMBER)
      val referral = referralHelper.createDraftReferral(person, createdBy = testUser.id)
      persistSentenceSnapshot(referral, person.id, testUser.id, sentenceEventId = null)

      stubFor(
        get(urlEqualTo("/person/prison/$PRISONER_NUMBER"))
          .willReturn(
            aResponse()
              .withStatus(200)
              .withHeader("Content-Type", "application/json")
              .withBody(cprPrisonPersonJson),
          ),
      )

      val supportNeeds = PersonAdditionalSupportNeedsFactory()
        .withReferral(referral)
        .withPerson(person)
        .withCreatedBy(testUser.id)
        .create()
      personAdditionalSupportNeedsRepository.save(supportNeeds)

      val needs = ReferralCriminogenicNeedsFactory()
        .withReferral(referral)
        .withUpdatedBy(testUser.id)
        .create()
      referralCriminogenicNeedsRepository.save(needs)

      val communityServiceProvider = communityServiceProviderRepository.findById(UUID.fromString("bc852b9d-1997-4ce4-ba7f-cd1759e15d2b"))
        .orElseThrow()
      val referralAssignment = ReferralProviderAssignment(
        UUID.randomUUID(),
        referral,
        communityServiceProvider,
      )
      referralProviderAssignmentRepository.save(referralAssignment)

      probationPractitionerDetailsRepository.save(
        ProbationPractitionerDetails(
          UUID.randomUUID(),
          referral.id,
          "pp name",
          "role",
          "pp@email.com",
          COUNTY_DURHAM_AND_DARLINGTON_PDU_ID,
          42,
          "01234567890",
          "01234567890",
          true,
          updatedAt = OffsetDateTime.now(),
          testUser.id,
        ),
      )

      webTestClient.get()
        .uri("/bff/draft-referral/check-draft-referral-details/${referral.id}")
        .headers(setAuthorisation())
        .exchange()
        .expectStatus()
        .isOk
        .expectBody<CheckDraftReferralDetailsBffResponseDto>()
        .consumeWith { response ->
          val body = response.responseBody!!

          body.personDetailsTableData.crn shouldBe null
          body.personDetailsTableData.prisonNumber shouldBe person.identifier
          body.personDetailsTableData.personalCircumstances shouldBe emptyList()
          body.personDetailsTableData.disabilities shouldBe emptyList()
        }
    }

    private fun stubCprPrisonPerson(prisonNumber: String) {
      stubFor(
        get(urlPathEqualTo("/person/prison/$prisonNumber"))
          .willReturn(
            aResponse()
              .withStatus(200)
              .withHeader("Content-Type", "application/json")
              .withBody(cprPrisonPersonJson(prisonNumber)),
          ),
      )
    }

    private fun stubNDeliusPersonalDetails() {
      val identifierRegex = "[A-Z]\\d{6}"
      stubFor(
        get(urlPathMatching("/case/$identifierRegex"))
          .willReturn(
            aResponse()
              .withStatus(200)
              .withHeader("Content-Type", "application/json")
              .withBody(createPersonDetailsAndCircumstances()),
          ),
      )
      stubFor(
        get(urlPathMatching("/case/$identifierRegex/home-office-interest"))
          .willReturn(
            aResponse()
              .withStatus(200)
              .withHeader("Content-Type", "application/json")
              .withBody(createHomeOfficeInterest()),
          ),
      )
    }

    @Test
    fun `should return Not Found with invalid referral identifier`() {
      assertNotFound(GET, "/bff/draft-referral/check-draft-referral-details/${UUID.randomUUID()}")
    }
  }

  @Nested
  @DisplayName("PATCH /draft-referral/addition-support-needs/:referralId")
  inner class AdditionalSupportNeedsTest {

    @BeforeEach
    fun setup() {
      testDataCleaner.cleanAllTables()
      testUser = referralHelper.ensureReferralUser()
    }

    @Test
    fun `should return unauthorized if no token`() {
      assertUnauthorized(PATCH, "/draft-referral/addition-support-needs/${UUID.randomUUID()}")
    }

    @Test
    fun `should return OK and updated additional information for a draft referral - partial support needs`() {
      whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)

      val person = referralHelper.createPerson()
      val communityServiceProvider = referralHelper.getCommunityServiceProvider()
      val referral = referralHelper.createDraftReferral(
        person = person,
        createdBy = testUser.id,
      )
      referralHelper.createProviderAssignment(referral, communityServiceProvider)

      val request = AdditionalSupportNeedsRequest(
        needsAdditionalSupport = true,
        physicalHealth = "Requires wheelchair access",
      )

      webTestClient.patch()
        .uri("/draft-referral/additional-support-needs/${referral.id}")
        .headers(setAuthorisation())
        .bodyValue(request)
        .exchange()
        .expectStatus().isOk
        .expectBody<AdditionalSupportNeedsBffResponseDto>()

      val supportNeeds = personAdditionalSupportNeedsRepository.findByReferralId(referral.id)
      supportNeeds shouldNotBe null
      supportNeeds!!.physicalHealthDetails shouldBe "Requires wheelchair access"
    }

    @Test
    fun `should return OK and updated additional information for a draft referral - full support needs`() {
      whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)

      val person = referralHelper.createPerson()
      val communityServiceProvider = referralHelper.getCommunityServiceProvider()
      val referral = referralHelper.createDraftReferral(
        person = person,
        createdBy = testUser.id,
      )
      referralHelper.createProviderAssignment(referral, communityServiceProvider)

      val request = AdditionalSupportNeedsRequest(
        needsAdditionalSupport = true,
        physicalHealth = "Wheelchair access required",
        mentalEmotionalHealth = "Anxiety support needed",
        neurodiversity = "ADHD diagnosis",
        locationTravel = "Cannot use public transport",
        caringResponsibilities = "Caring for elderly parent",
        employmentResponsibilities = "Part-time work",
        diversity = "Requires cultural sensitivity",
        anythingElse = "Additional notes here",
      )

      webTestClient.patch()
        .uri("/draft-referral/additional-support-needs/${referral.id}")
        .headers(setAuthorisation())
        .bodyValue(request)
        .exchange()
        .expectStatus().isOk
        .expectBody<AdditionalSupportNeedsBffResponseDto>()

      val supportNeeds = personAdditionalSupportNeedsRepository.findByReferralId(referral.id)!!

      supportNeeds.additionalSupportNeeded shouldBe true
      supportNeeds.physicalHealthDetails shouldBe "Wheelchair access required"
      supportNeeds.mentalEmotionalHealthDetails shouldBe "Anxiety support needed"
      supportNeeds.neurodiversityDetails shouldBe "ADHD diagnosis"
      supportNeeds.locationTravelDetails shouldBe "Cannot use public transport"
      supportNeeds.caringResponsibilitiesDetails shouldBe "Caring for elderly parent"
      supportNeeds.employmentResponsibilitiesDetails shouldBe "Part-time work"
      supportNeeds.diversityDetails shouldBe "Requires cultural sensitivity"
      supportNeeds.anythingElseDetails shouldBe "Additional notes here"
    }

    @Test
    fun `should return OK and updated additional information for a draft referral - no additional needs`() {
      whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)

      val person = referralHelper.createPerson()
      val communityServiceProvider = referralHelper.getCommunityServiceProvider()
      val referral = referralHelper.createDraftReferral(
        person = person,
        createdBy = testUser.id,
      )
      referralHelper.createProviderAssignment(referral, communityServiceProvider)

      val request = AdditionalSupportNeedsRequest(
        needsAdditionalSupport = true,
        physicalHealth = "Wheelchair access required",
        mentalEmotionalHealth = "Anxiety support needed",
        neurodiversity = "ADHD diagnosis",
        locationTravel = "Cannot use public transport",
        caringResponsibilities = "Caring for elderly parent",
        employmentResponsibilities = "Part-time work",
        diversity = "Requires cultural sensitivity",
        anythingElse = "Additional notes here",
      )

      webTestClient.patch()
        .uri("/draft-referral/additional-support-needs/${referral.id}")
        .headers(setAuthorisation())
        .bodyValue(request)
        .exchange()
        .expectStatus().isOk
        .expectBody<AdditionalSupportNeedsBffResponseDto>()

      val supportNeeds = personAdditionalSupportNeedsRepository.findByReferralId(referral.id)!!

      supportNeeds.additionalSupportNeeded shouldBe true
      supportNeeds.physicalHealthDetails shouldBe "Wheelchair access required"
      supportNeeds.mentalEmotionalHealthDetails shouldBe "Anxiety support needed"
      supportNeeds.neurodiversityDetails shouldBe "ADHD diagnosis"
      supportNeeds.locationTravelDetails shouldBe "Cannot use public transport"
      supportNeeds.caringResponsibilitiesDetails shouldBe "Caring for elderly parent"
      supportNeeds.employmentResponsibilitiesDetails shouldBe "Part-time work"
      supportNeeds.diversityDetails shouldBe "Requires cultural sensitivity"
      supportNeeds.anythingElseDetails shouldBe "Additional notes here"

      val updateRequest = AdditionalSupportNeedsRequest(
        needsAdditionalSupport = false,
      )

      webTestClient.patch()
        .uri("/draft-referral/additional-support-needs/${referral.id}")
        .headers(setAuthorisation())
        .bodyValue(updateRequest)
        .exchange()
        .expectStatus().isOk
        .expectBody<AdditionalSupportNeedsBffResponseDto>()

      val updatedSupportNeeds = personAdditionalSupportNeedsRepository.findByReferralId(referral.id)!!

      updatedSupportNeeds.additionalSupportNeeded shouldBe false
      updatedSupportNeeds.physicalHealthDetails shouldBe null
      updatedSupportNeeds.mentalEmotionalHealthDetails shouldBe null
      updatedSupportNeeds.neurodiversityDetails shouldBe null
      updatedSupportNeeds.locationTravelDetails shouldBe null
      updatedSupportNeeds.caringResponsibilitiesDetails shouldBe null
      updatedSupportNeeds.employmentResponsibilitiesDetails shouldBe null
      updatedSupportNeeds.diversityDetails shouldBe null
      updatedSupportNeeds.anythingElseDetails shouldBe null
    }
  }

  @Nested
  @DisplayName("GET /bff/draft-referral/addition-support-needs/:referralId")
  inner class AdditionalSupportNeedsPageTest {

    @BeforeEach
    fun setup() {
      testDataCleaner.cleanAllTables()
      testUser = referralHelper.ensureReferralUser()
    }

    @Test
    fun `should return unauthorized if no token`() {
      assertUnauthorized(GET, "/bff/draft-referral/addition-support-needs/${UUID.randomUUID()}")
    }

    @Test
    fun `should return additional support needs for a draft referral`() {
      whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)

      val person = referralHelper.createPerson()
      val communityServiceProvider = referralHelper.getCommunityServiceProvider()
      val referral = referralHelper.createDraftReferral(
        person = person,
        createdBy = testUser.id,
      )
      referralHelper.createProviderAssignment(referral, communityServiceProvider)

      val supportNeeds = PersonAdditionalSupportNeedsFactory()
        .withReferral(referral)
        .withPerson(person)
        .withAdditionalSupportNeeded(true)
        .withPhysicalHealthDetails("Wheelchair access required")
        .withCreatedBy(testUser.id)
        .create()

      personAdditionalSupportNeedsRepository.save(supportNeeds)

      webTestClient.get()
        .uri("/bff/draft-referral/additional-support-needs/${referral.id}")
        .headers(setAuthorisation())
        .exchange()
        .expectStatus().isOk
        .expectBody<AdditionalSupportNeedsBffResponseDto>()
        .consumeWith { response ->
          val body = response.responseBody!!
          body.refereeName.firstName shouldBe person.firstName
          body.refereeName.lastName shouldBe person.lastName
          body.needsAdditionalSupport shouldBe true
          body.physicalHealth shouldBe SelectionDto.Yes("Wheelchair access required")
        }
    }
  }

  @Nested
  @DisplayName("PATCH /draft-referral/needs-interpreter/:referralId")
  inner class NeedsInterpreterTest {

    @BeforeEach
    fun setup() {
      testDataCleaner.cleanAllTables()
      testUser = referralHelper.ensureReferralUser()
    }

    @Test
    fun `should return unauthorized if no token`() {
      assertUnauthorized(PATCH, "/draft-referral/needs-interpreter/${UUID.randomUUID()}")
    }

    @Test
    fun `should return OK and updated needs-interpreter for a draft referral`() {
      whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)

      val person = referralHelper.createPerson()
      val communityServiceProvider = referralHelper.getCommunityServiceProvider()
      val referral = referralHelper.createDraftReferral(
        person = person,
        createdBy = testUser.id,
      )
      referralHelper.createProviderAssignment(referral, communityServiceProvider)

      val request = NeedsInterpreterRequest(
        needsInterpreter = true,
        language = "Italian",
      )

      webTestClient.patch()
        .uri("/draft-referral/needs-interpreter/${referral.id}")
        .headers(setAuthorisation())
        .bodyValue(request)
        .exchange()
        .expectStatus().isOk
        .expectBody<NeedsInterpreterBffResponseDto>()
        .consumeWith { response ->
          val body = response.responseBody!!
          body.refereeName.firstName shouldBe person.firstName
          body.refereeName.lastName shouldBe person.lastName
          body.language shouldBe SelectionDto.Yes("Italian")
        }
    }

    @Test
    fun `should return OK and interpreter needs for a draft referral - no interpreter needed`() {
      whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)

      val person = referralHelper.createPerson()
      val communityServiceProvider = referralHelper.getCommunityServiceProvider()
      val referral = referralHelper.createDraftReferral(
        person = person,
        createdBy = testUser.id,
      )
      referralHelper.createProviderAssignment(referral, communityServiceProvider)

      val request = NeedsInterpreterRequest(
        needsInterpreter = true,
        language = "German",
      )

      webTestClient.patch()
        .uri("/draft-referral/needs-interpreter/${referral.id}")
        .headers(setAuthorisation())
        .bodyValue(request)
        .exchange()
        .expectStatus().isOk
        .expectBody<NeedsInterpreterBffResponseDto>()

      val needs = personAdditionalSupportNeedsRepository.findByReferralId(referral.id)!!
      needs.interpreterLanguage shouldBe "German"
      needs.interpreterNeeded shouldBe true

      val updateRequest = NeedsInterpreterRequest(
        needsInterpreter = false,
      )

      webTestClient.patch()
        .uri("/draft-referral/needs-interpreter/${referral.id}")
        .headers(setAuthorisation())
        .bodyValue(updateRequest)
        .exchange()
        .expectStatus().isOk
        .expectBody<NeedsInterpreterBffResponseDto>()
        .consumeWith { response ->
          val body = response.responseBody!!
          body.refereeName.firstName shouldBe person.firstName
          body.refereeName.lastName shouldBe person.lastName
          body.language shouldBe SelectionDto.No
        }
    }
  }

  @Nested
  @DisplayName("GET /bff/draft-referral/:referralId/community-service-provider/:providerId")
  inner class AreaConfirmationTest {

    @BeforeEach
    fun setup() {
      testDataCleaner.cleanAllTables()
      testUser = referralHelper.ensureReferralUser()
    }

    @Test
    fun `should return unauthorized if no token`() {
      assertUnauthorized(GET, "/bff/draft-referral/${UUID.randomUUID()}/community-service-provider/${UUID.randomUUID()}")
    }

    @Test
    fun `should return 404 when referral does not exist`() {
      whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)

      val communityServiceProvider = referralHelper.getCommunityServiceProvider()

      webTestClient.get()
        .uri("/bff/draft-referral/${UUID.randomUUID()}/community-service-provider/${communityServiceProvider.id}")
        .headers(setAuthorisation())
        .exchange()
        .expectStatus().isNotFound
    }

    @Test
    fun `should return 404 when community service provider does not exist`() {
      whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)

      val person = referralHelper.createPerson()
      val referral = referralHelper.createDraftReferral(person = person, createdBy = testUser.id)

      webTestClient.get()
        .uri("/bff/draft-referral/${referral.id}/community-service-provider/${UUID.randomUUID()}")
        .headers(setAuthorisation())
        .exchange()
        .expectStatus().isNotFound
    }

    @Test
    fun `should return community service provider details with crn and dateOfBirth`() {
      whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)

      val person = referralHelper.createPerson()
      val communityServiceProvider = referralHelper.getCommunityServiceProvider()
      val referral = referralHelper.createDraftReferral(person = person, createdBy = testUser.id)

      val expectedAssociatedPdus = pduRepository.findByReferenceDataContractAreaId(communityServiceProvider.referenceDataContractArea.id)
        .map { it.name }
        .sorted()

      webTestClient.get()
        .uri("/bff/draft-referral/${referral.id}/community-service-provider/${communityServiceProvider.id}")
        .headers(setAuthorisation())
        .exchange()
        .expectStatus().isOk
        .expectBody<AreaConfirmationBffResponseDto>()
        .consumeWith { response ->
          val body = response.responseBody!!
          body.contractArea shouldBe communityServiceProvider.referenceDataContractArea.area
          body.deliveryPartner shouldBe communityServiceProvider.referenceDataServiceProvider.name
          body.associatedPdus shouldBe expectedAssociatedPdus
          body.crn shouldBe person.identifier
          body.dateOfBirth shouldBe person.dateOfBirth.toFormattedDateOfBirthLong()
        }
    }
  }

  @Nested
  @DisplayName("GET /bff/draft-referral/:referralId/probation-practitioner-details")
  inner class ProbationPractitionerDetailsTest {

    @BeforeEach
    fun setup() {
      testDataCleaner.cleanAllTables()
      testUser = referralHelper.ensureReferralUser()
    }

    @Test
    fun `should return unauthorized if no token`() {
      assertUnauthorized(GET, "/bff/draft-referral/${UUID.randomUUID()}/probation-practitioner-details")
    }

    @Test
    fun `should return 404 when referral does not exist`() {
      whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)

      webTestClient.get()
        .uri("/bff/draft-referral/${UUID.randomUUID()}/probation-practitioner-details")
        .headers(setAuthorisation())
        .exchange()
        .expectStatus().isNotFound
    }

    @Test
    fun `should return probation practitioner details for a draft referral`() {
      whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)

      val person = referralHelper.createPerson()
      val referral = referralHelper.createDraftReferral(person = person, createdBy = testUser.id)

      referralHelper.stubCommunityManagerForReferral(
        person,
        communityManager = createCommunityManagerDto(crn = person.identifier, pdu = "County Durham and Darlington"),
      )

      webTestClient.get()
        .uri("/bff/draft-referral/${referral.id}/probation-practitioner-details")
        .headers(setAuthorisation())
        .exchange()
        .expectStatus().isOk
        .expectBody<ProbationPractitionerDetailsBffResponseDto>()
        .consumeWith { response ->
          val body = response.responseBody!!
          body.name shouldBe "TestForename TestSurname"
          body.jobRole shouldBe "Probation practitioner"
          body.emailAddress shouldBe "testForename.testSurname@digital.justice.gov.uk"
          body.pdu shouldBe Pdu(id = COUNTY_DURHAM_AND_DARLINGTON_PDU_ID, name = "County Durham and Darlington")
        }
    }

    @Test
    fun `should return 400 when person is identified by prison number`() {
      whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)

      val person = referralHelper.createPerson(identifier = "A1234BC")
      val referral = referralHelper.createDraftReferral(person = person, createdBy = testUser.id)

      webTestClient.get()
        .uri("/bff/draft-referral/${referral.id}/probation-practitioner-details")
        .headers(setAuthorisation())
        .exchange()
        .expectStatus().isBadRequest
    }
  }

  @Nested
  @DisplayName("PATCH /draft-referral/{referralId}/probation-practitioner-details")
  inner class ProbationPractitionerDetailsPatchTest {

    @BeforeEach
    fun setup() {
      testDataCleaner.cleanAllTables()
      testUser = referralHelper.ensureReferralUser()
    }

    @Test
    fun `should return unauthorized if no token`() {
      assertUnauthorized(PATCH, "/draft-referral/${UUID.randomUUID()}/probation-practitioner-details")
    }

    @Test
    fun `should return 404 when referral does not exist`() {
      whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)

      val request = UpdateProbationPractitionerDetailsRequest(name = "Jane Doe")

      assertNotFound(PATCH, "/draft-referral/${UUID.randomUUID()}/probation-practitioner-details", request)
    }

    @Test
    fun `should return 200 and save probation practitioner details for a known referral`() {
      whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)

      val person = referralHelper.createPerson()
      val referral = referralHelper.createDraftReferral(person = person, createdBy = testUser.id)

      val request = UpdateProbationPractitionerDetailsRequest(
        name = "Jane Doe",
        jobRole = "Probation practitioner",
        emailAddress = "jane.doe@example.com",
        pduId = COUNTY_DURHAM_AND_DARLINGTON_PDU_ID,
        probationOfficeId = DARLINGTON_PROBATION_OFFICE_ID,
        teamPhoneNumber = "0123456789",
        ppDetailsFoundAndCorrect = false,
      )

      webTestClient.patch()
        .uri("/draft-referral/${referral.id}/probation-practitioner-details")
        .headers(setAuthorisation())
        .bodyValue(request)
        .exchange()
        .expectStatus().isOk
        .expectBody<ProbationPractitionerDetailsBffResponseDto>()
        .consumeWith { response ->
          val body = response.responseBody!!
          body.name shouldBe "Jane Doe"
          body.jobRole shouldBe "Probation practitioner"
          body.emailAddress shouldBe "jane.doe@example.com"
          body.pdu shouldBe Pdu(id = COUNTY_DURHAM_AND_DARLINGTON_PDU_ID, name = "County Durham and Darlington")
          body.probationOffice shouldBe ProbationOfficeSummary(id = DARLINGTON_PROBATION_OFFICE_ID, name = DARLINGTON_PROBATION_OFFICE_NAME)
          body.teamPhoneNumber shouldBe "0123456789"
          body.ppDetailsFoundAndCorrect shouldBe false
        }

      val persistedRecord = probationPractitionerDetailsRepository.findByReferralId(referral.id)
      persistedRecord shouldNotBe null
      persistedRecord!!.name shouldBe "Jane Doe"
      persistedRecord.jobRole shouldBe "Probation practitioner"
      persistedRecord.emailAddress shouldBe "jane.doe@example.com"
      persistedRecord.pdu shouldBe COUNTY_DURHAM_AND_DARLINGTON_PDU_ID
      persistedRecord.probationOffice shouldBe DARLINGTON_PROBATION_OFFICE_ID
      persistedRecord.teamPhoneNumber shouldBe "0123456789"
      persistedRecord.ppDetailsFoundAndCorrect shouldBe false
      persistedRecord.updatedBy shouldBe testUser.id
    }

    @Test
    fun `should update existing probation practitioner details when record already exists`() {
      whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)

      val person = referralHelper.createPerson()
      val referral = referralHelper.createDraftReferral(person = person, createdBy = testUser.id)

      val firstRequest = UpdateProbationPractitionerDetailsRequest(
        name = "Jane Doe",
        pduId = COUNTY_DURHAM_AND_DARLINGTON_PDU_ID,
      )

      webTestClient.patch()
        .uri("/draft-referral/${referral.id}/probation-practitioner-details")
        .headers(setAuthorisation())
        .bodyValue(firstRequest)
        .exchange()
        .expectStatus().isOk

      val initialRecord = probationPractitionerDetailsRepository.findByReferralId(referral.id)
      initialRecord shouldNotBe null
      initialRecord!!.name shouldBe "Jane Doe"
      initialRecord.pdu shouldBe COUNTY_DURHAM_AND_DARLINGTON_PDU_ID
      val existingRecordId = initialRecord.id

      val secondRequest = UpdateProbationPractitionerDetailsRequest(
        name = "John Smith",
        jobRole = "Senior Probation practitioner",
        pduId = GATESHEAD_AND_SOUTH_TYNESIDE_PDU_ID,
      )

      webTestClient.patch()
        .uri("/draft-referral/${referral.id}/probation-practitioner-details")
        .headers(setAuthorisation())
        .bodyValue(secondRequest)
        .exchange()
        .expectStatus().isOk
        .expectBody<ProbationPractitionerDetailsBffResponseDto>()
        .consumeWith { response ->
          val body = response.responseBody!!
          body.name shouldBe "John Smith"
          body.jobRole shouldBe "Senior Probation practitioner"
          body.pdu shouldBe Pdu(id = GATESHEAD_AND_SOUTH_TYNESIDE_PDU_ID, name = "Gateshead and South Tyneside")
        }

      val updatedRecord = probationPractitionerDetailsRepository.findByReferralId(referral.id)
      updatedRecord shouldNotBe null
      updatedRecord!!.id shouldBe existingRecordId
      updatedRecord.name shouldBe "John Smith"
      updatedRecord.jobRole shouldBe "Senior Probation practitioner"
      updatedRecord.pdu shouldBe GATESHEAD_AND_SOUTH_TYNESIDE_PDU_ID
      updatedRecord.updatedBy shouldBe testUser.id
      updatedRecord.updatedAt shouldNotBe null
    }
  }

  @Nested
  @DisplayName("PATCH /draft-referral/{referralId}/main-point-of-contact-details")
  inner class MainPointOfContactDetailsPatchTest {

    @BeforeEach
    fun setup() {
      testDataCleaner.cleanAllTables()
      testUser = referralHelper.ensureReferralUser()
    }

    @Test
    fun `should return unauthorized if no token`() {
      assertUnauthorized(PATCH, "/draft-referral/${UUID.randomUUID()}/main-point-of-contact-details")
    }

    @Test
    fun `should return 404 when referral does not exist`() {
      whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)

      val request = UpdateProbationPractitionerDetailsRequest(name = "Jane Doe")

      assertNotFound(PATCH, "/draft-referral/${UUID.randomUUID()}/main-point-of-contact-details", request)
    }

    @Test
    fun `should return 200 and save main point of contact details including the phone number for a known referral`() {
      whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)

      val person = referralHelper.createPerson()
      val referral = referralHelper.createDraftReferral(person = person, createdBy = testUser.id)

      val request = UpdateProbationPractitionerDetailsRequest(
        name = "Jane Doe",
        jobRole = "Probation practitioner",
        emailAddress = "jane.doe@example.com",
        pduId = COUNTY_DURHAM_AND_DARLINGTON_PDU_ID,
        probationOfficeId = DARLINGTON_PROBATION_OFFICE_ID,
        teamPhoneNumber = "0123456789",
        phoneNumber = "0987654321",
        ppDetailsFoundAndCorrect = false,
      )

      webTestClient.patch()
        .uri("/draft-referral/${referral.id}/main-point-of-contact-details")
        .headers(setAuthorisation())
        .bodyValue(request)
        .exchange()
        .expectStatus().isOk
        .expectBody<ProbationPractitionerDetailsBffResponseDto>()
        .consumeWith { response ->
          val body = response.responseBody!!
          body.name shouldBe "Jane Doe"
          body.jobRole shouldBe "Probation practitioner"
          body.emailAddress shouldBe "jane.doe@example.com"
          body.pdu shouldBe Pdu(id = COUNTY_DURHAM_AND_DARLINGTON_PDU_ID, name = "County Durham and Darlington")
          body.probationOffice shouldBe ProbationOfficeSummary(id = DARLINGTON_PROBATION_OFFICE_ID, name = DARLINGTON_PROBATION_OFFICE_NAME)
          body.teamPhoneNumber shouldBe "0123456789"
          body.phoneNumber shouldBe "0987654321"
          body.ppDetailsFoundAndCorrect shouldBe false
        }

      val persistedRecord = probationPractitionerDetailsRepository.findByReferralId(referral.id)
      persistedRecord shouldNotBe null
      persistedRecord!!.name shouldBe "Jane Doe"
      persistedRecord.teamPhoneNumber shouldBe "0123456789"
      persistedRecord.phoneNumber shouldBe "0987654321"
      persistedRecord.updatedBy shouldBe testUser.id
    }

    @Test
    fun `should update the phone number on an existing probation practitioner details record`() {
      whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)

      val person = referralHelper.createPerson()
      val referral = referralHelper.createDraftReferral(person = person, createdBy = testUser.id)

      probationPractitionerDetailsRepository.save(
        ProbationPractitionerDetails(
          id = UUID.randomUUID(),
          referralId = referral.id,
          name = "Jane Doe",
          phoneNumber = "0000000000",
          updatedAt = OffsetDateTime.now(),
          updatedBy = testUser.id,
        ),
      )

      val request = UpdateProbationPractitionerDetailsRequest(
        name = "Jane Doe",
        phoneNumber = "0987654321",
      )

      webTestClient.patch()
        .uri("/draft-referral/${referral.id}/main-point-of-contact-details")
        .headers(setAuthorisation())
        .bodyValue(request)
        .exchange()
        .expectStatus().isOk
        .expectBody<ProbationPractitionerDetailsBffResponseDto>()
        .consumeWith { response ->
          val body = response.responseBody!!
          body.phoneNumber shouldBe "0987654321"
        }

      val updatedRecord = probationPractitionerDetailsRepository.findByReferralId(referral.id)
      updatedRecord shouldNotBe null
      updatedRecord!!.phoneNumber shouldBe "0987654321"
    }
  }

  @Nested
  @DisplayName("PATCH /draft-referral/community-service-provider/:referralId")
  inner class CommunityReferenceDataServiceProviderTest {

    @BeforeEach
    fun setup() {
      testDataCleaner.cleanAllTables()
      testUser = referralHelper.ensureReferralUser()
    }

    @Test
    fun `should return unauthorized if no token`() {
      assertUnauthorized(PATCH, "/draft-referral/community-service-provider/${UUID.randomUUID()}")
    }

    @Test
    fun `should return OK and update the community service provider for a draft referral`() {
      whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)

      val person = referralHelper.createPerson()
      val communityServiceProvider = referralHelper.getCommunityServiceProvider()
      val referral = referralHelper.createDraftReferral(
        person = person,
        createdBy = testUser.id,
      )
      referralHelper.createProviderAssignment(referral, communityServiceProvider)

      val newCommunityServiceProvider = communityServiceProviderRepository.findAll()
        .first { it.id != communityServiceProvider.id }

      val request = CommunityServiceProviderRequest(
        communityServiceProviderId = newCommunityServiceProvider.id,
      )

      webTestClient.patch()
        .uri("/draft-referral/community-service-provider/${referral.id}")
        .headers(setAuthorisation())
        .bodyValue(request)
        .exchange()
        .expectStatus().isOk
        .expectBody<CommunityServiceProviderBffResponseDto>()
        .consumeWith { response ->
          val body = response.responseBody!!
          body.referralId shouldBe referral.id
          body.communityServiceProviderId shouldBe newCommunityServiceProvider.id
          body.communityServiceProviderName shouldBe newCommunityServiceProvider.name
        }

      val assignments = referralProviderAssignmentRepository.findByReferralId(referral.id)
      assignments.size shouldBe 1
      assignments.first().referenceDataCommunityServiceProvider.id shouldBe newCommunityServiceProvider.id
    }

    @Test
    fun `should return 404 when referral does not exist`() {
      whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)

      val communityServiceProvider = referralHelper.getCommunityServiceProvider()

      val request = CommunityServiceProviderRequest(
        communityServiceProviderId = communityServiceProvider.id,
      )

      webTestClient.patch()
        .uri("/draft-referral/community-service-provider/${UUID.randomUUID()}")
        .headers(setAuthorisation())
        .bodyValue(request)
        .exchange()
        .expectStatus().isNotFound
    }

    @Test
    fun `should return 404 when community service provider does not exist`() {
      whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)

      val person = referralHelper.createPerson()
      val communityServiceProvider = referralHelper.getCommunityServiceProvider()
      val referral = referralHelper.createDraftReferral(
        person = person,
        createdBy = testUser.id,
      )
      referralHelper.createProviderAssignment(referral, communityServiceProvider)

      val request = CommunityServiceProviderRequest(
        communityServiceProviderId = UUID.randomUUID(),
      )

      webTestClient.patch()
        .uri("/draft-referral/community-service-provider/${referral.id}")
        .headers(setAuthorisation())
        .bodyValue(request)
        .exchange()
        .expectStatus().isNotFound
    }
  }

  @Nested
  @DisplayName("GET /bff/task-list-status/{referralId}")
  inner class TaskListStatusEndPoint {
    @BeforeEach
    fun setup() {
      testDataCleaner.cleanAllTables()
    }

    @Test
    fun `should return 200 with all task list statuses as false`() {
      val testUser = referralHelper.createTestUser()
      val person = referralHelper.createPerson(identifier = "X123456")
      val additionalDetails = PersonAdditionalDetailsFactory()
        .withPerson(person)
        .withEthnicity("White")
        .withPreferredLanguage("English")
        .withNeurodiverseConditions("None")
        .withReligionOrBelief("None")
        .withAddress("123 Test Street /n Test Town /n Testshire")
        .withPhoneNumber("0191 234 5678")
        .withEmailAddress("test@test.com")
        .create()

      person.additionalDetails = additionalDetails
      personRepository.save(person)

      val savedReferral = referralHelper.createReferral(person = person, submittedBy = testUser, targetServiceCompletionDate = null, targetServiceCompletionDateReason = null)
      referralRepository.save(savedReferral)

      referralHelper.stubCommunityManagerForReferral(person, communityManager = null)

      webTestClient.get()
        .uri("/bff/task-list-status/${savedReferral.id}")
        .headers(setAuthorisation())
        .exchange()
        .expectStatus().isOk
        .expectBody<TaskListStatusResponseDto>()
        .consumeWith { response ->
          val body = response.responseBody!!

          body.refereeName shouldBe RefereeNameDto(firstName = "John", lastName = "Smith")
          body.confirmPersonalDetailsStatus shouldBe TaskListStatusItem.completed()
          body.checkRiskInformationStatus shouldBe TaskListStatusItem.notStarted()
          body.selectThePersonsNeedsStatus shouldBe TaskListStatusItem.notStarted()
          body.addAdditionalSupportNeedsStatus shouldBe TaskListStatusItem.notStarted()
          body.selectAnAreaForReferralStatus shouldBe TaskListStatusItem.notStarted()
          body.addAdditionalInformationStatus shouldBe TaskListStatusItem.notStarted()
          body.contactDetailsStatus shouldBe ContactDetailsDto(false, TaskListStatusItem.notStarted())
        }
    }

    @Test
    fun `should return notStarted for addDetailsOfAnyAdditionalSupportNeedsCompleted when additionalSupportNeeds is partially complete`() {
      val testUser = referralHelper.createTestUser()
      val person = referralHelper.createPerson(identifier = "X123456")
      val savedReferral = referralHelper.createReferral(person = person, submittedBy = testUser)
      referralRepository.save(savedReferral)

      val supportNeeds = PersonAdditionalSupportNeedsFactory()
        .withReferral(savedReferral)
        .withPerson(person)
        .withAdditionalSupportNeeded(true)
        .withCreatedBy(testUser.id)
        .create()
      personAdditionalSupportNeedsRepository.save(supportNeeds)

      referralHelper.stubCommunityManagerForReferral(person, communityManager = null)

      webTestClient.get()
        .uri("/bff/task-list-status/${savedReferral.id}")
        .headers(setAuthorisation())
        .exchange()
        .expectStatus().isOk
        .expectBody<TaskListStatusResponseDto>()
        .consumeWith { response ->
          val body = response.responseBody!!

          body.addAdditionalSupportNeedsStatus shouldBe TaskListStatusItem.notStarted()
        }
    }

    @Test
    fun `should return completed for addDetailsOfAnyAdditionalSupportNeedsCompleted when additionalSupportNeeds is fully complete`() {
      val testUser = referralHelper.createTestUser()
      val person = referralHelper.createPerson(identifier = "X123456")
      val savedReferral = referralHelper.createReferral(person = person, submittedBy = testUser)
      referralRepository.save(savedReferral)

      val supportNeeds = PersonAdditionalSupportNeedsFactory()
        .withReferral(savedReferral)
        .withPerson(person)
        .withAdditionalSupportNeeded(true)
        .withInterpreterNeeded(true)
        .withCreatedBy(testUser.id)
        .create()
      personAdditionalSupportNeedsRepository.save(supportNeeds)

      referralHelper.stubCommunityManagerForReferral(person, communityManager = null)

      webTestClient.get()
        .uri("/bff/task-list-status/${savedReferral.id}")
        .headers(setAuthorisation())
        .exchange()
        .expectStatus().isOk
        .expectBody<TaskListStatusResponseDto>()
        .consumeWith { response ->
          val body = response.responseBody!!

          body.addAdditionalSupportNeedsStatus shouldBe TaskListStatusItem.completed()
        }
    }

    @Test
    fun `should return completed for checkRiskInformationCompleted when risk info exists`() {
      val testUser = referralHelper.createTestUser()
      val person = referralHelper.createPerson(identifier = "X123456")
      val savedReferral = referralHelper.createReferral(person = person, submittedBy = testUser)
      referralRepository.save(savedReferral)

      val riskInfo = RiskInformationFactory()
        .withReferral(savedReferral)
        .withUpdatedBy(testUser.id)
        .create()
      riskInformationRepository.save(riskInfo)

      referralHelper.stubCommunityManagerForReferral(person, communityManager = null)

      webTestClient.get()
        .uri("/bff/task-list-status/${savedReferral.id}")
        .headers(setAuthorisation())
        .exchange()
        .expectStatus().isOk
        .expectBody<TaskListStatusResponseDto>()
        .consumeWith { response ->
          val body = response.responseBody!!

          body.checkRiskInformationStatus shouldBe TaskListStatusItem.completed()
        }
    }

    @Test
    fun `should return completed for selectAnAreaForReferralCompleted when community service provider is assigned`() {
      val testUser = referralHelper.createTestUser()
      val person = referralHelper.createPerson(identifier = "X123456")
      val savedReferral = referralHelper.createReferral(person = person, submittedBy = testUser)
      referralRepository.save(savedReferral)

      val communityServiceProvider = referralHelper.getCommunityServiceProvider()
      referralHelper.createProviderAssignment(savedReferral, communityServiceProvider)

      referralHelper.stubCommunityManagerForReferral(person, communityManager = null)

      webTestClient.get()
        .uri("/bff/task-list-status/${savedReferral.id}")
        .headers(setAuthorisation())
        .exchange()
        .expectStatus().isOk
        .expectBody<TaskListStatusResponseDto>()
        .consumeWith { response ->
          val body = response.responseBody!!

          body.selectAnAreaForReferralStatus shouldBe TaskListStatusItem.completed()
        }
    }

    @Test
    fun `should return not started for addAdditionalInformationCompleted when target date and reason exist without service days`() {
      val testUser = referralHelper.createTestUser()
      val person = referralHelper.createPerson(identifier = "X123456")
      val savedReferral = referralHelper.createReferral(
        person = person,
        submittedBy = testUser,
      )
      referralRepository.save(savedReferral)

      referralHelper.stubCommunityManagerForReferral(person, communityManager = null)

      webTestClient.get()
        .uri("/bff/task-list-status/${savedReferral.id}")
        .headers(setAuthorisation())
        .exchange()
        .expectStatus().isOk
        .expectBody<TaskListStatusResponseDto>()
        .consumeWith { response ->
          val body = response.responseBody!!

          body.addAdditionalInformationStatus shouldBe TaskListStatusItem.notStarted()
        }
    }

    @Test
    fun `should return completed for addAdditionalInformationCompleted when target date reason and service days exist`() {
      val testUser = referralHelper.createTestUser()
      val person = referralHelper.createPerson(identifier = "X123456")
      val savedReferral = referralHelper.createReferral(
        person = person,
        submittedBy = testUser,
        serviceDays = 40,
      )
      savedReferral.hasAdditionalInformationForTheDeliveryPartner = false
      referralRepository.save(savedReferral)
      persistSentenceSnapshot(
        savedReferral,
        person.id,
        testUser.id,
        sentenceEventId = 5103L,
        hasLicenceConditionsOrZones = false,
      )

      referralHelper.stubCommunityManagerForReferral(person, communityManager = null)

      webTestClient.get()
        .uri("/bff/task-list-status/${savedReferral.id}")
        .headers(setAuthorisation())
        .exchange()
        .expectStatus().isOk
        .expectBody<TaskListStatusResponseDto>()
        .consumeWith { response ->
          val body = response.responseBody!!

          body.addAdditionalInformationStatus shouldBe TaskListStatusItem.completed()
        }
    }

    @Test
    fun `should default to main point of contact when no probation practitioner found in nDelius`() {
      val testUser = referralHelper.createTestUser()
      val person = referralHelper.createPerson(identifier = "X123456")
      val savedReferral = referralHelper.createReferral(person = person, submittedBy = testUser)
      referralRepository.save(savedReferral)

      referralHelper.stubCommunityManagerForReferral(person, communityManager = null)

      webTestClient.get()
        .uri("/bff/task-list-status/${savedReferral.id}")
        .headers(setAuthorisation())
        .exchange()
        .expectStatus().isOk
        .expectBody<TaskListStatusResponseDto>()
        .consumeWith { response ->
          val body = response.responseBody!!
          body.contactDetailsStatus shouldBe ContactDetailsDto(false, TaskListStatusItem.notStarted())
        }
    }

    @Test
    fun `should default to main point of contact when probation practitioner in nDelius is unallocated`() {
      val testUser = referralHelper.createTestUser()
      val person = referralHelper.createPerson(identifier = "X123456")
      val savedReferral = referralHelper.createReferral(person = person, submittedBy = testUser)
      referralRepository.save(savedReferral)

      referralHelper.stubCommunityManagerForReferral(
        person,
        communityManager = createCommunityManagerDto(crn = person.identifier, forename = "Unallocated", surname = "Staff"),
      )

      webTestClient.get()
        .uri("/bff/task-list-status/${savedReferral.id}")
        .headers(setAuthorisation())
        .exchange()
        .expectStatus().isOk
        .expectBody<TaskListStatusResponseDto>()
        .consumeWith { response ->
          val body = response.responseBody!!
          body.contactDetailsStatus shouldBe ContactDetailsDto(false, TaskListStatusItem.notStarted())
        }
    }

    @Test
    fun `should return notStarted for probation practitioner check when found in nDelius but not saved`() {
      val testUser = referralHelper.createTestUser()
      val person = referralHelper.createPerson(identifier = "X123456")
      val savedReferral = referralHelper.createReferral(person = person, submittedBy = testUser)
      referralRepository.save(savedReferral)

      referralHelper.stubCommunityManagerForReferral(person)

      webTestClient.get()
        .uri("/bff/task-list-status/${savedReferral.id}")
        .headers(setAuthorisation())
        .exchange()
        .expectStatus().isOk
        .expectBody<TaskListStatusResponseDto>()
        .consumeWith { response ->
          val body = response.responseBody!!

          body.contactDetailsStatus shouldBe ContactDetailsDto(true, TaskListStatusItem.notStarted())
        }
    }

    @Test
    fun `should return completed for probation practitioner check when found in nDelius and saved`() {
      val testUser = referralHelper.createTestUser()
      val person = referralHelper.createPerson(identifier = "X123456")
      val savedReferral = referralHelper.createReferral(person = person, submittedBy = testUser)
      referralRepository.save(savedReferral)

      referralHelper.stubCommunityManagerForReferral(person)

      probationPractitionerDetailsRepository.save(
        ProbationPractitionerDetails(
          id = UUID.randomUUID(),
          referralId = savedReferral.id,
          name = "Jane Doe",
          updatedAt = OffsetDateTime.now(),
          updatedBy = testUser.id,
        ),
      )

      webTestClient.get()
        .uri("/bff/task-list-status/${savedReferral.id}")
        .headers(setAuthorisation())
        .exchange()
        .expectStatus().isOk
        .expectBody<TaskListStatusResponseDto>()
        .consumeWith { response ->
          val body = response.responseBody!!

          body.contactDetailsStatus shouldBe ContactDetailsDto(true, TaskListStatusItem.completed())
        }
    }

    @Test
    fun `should return null for checkProbationPractitionerDetails and completed for addMainPointOfContact when saved probation practitioner details are not correct`() {
      val testUser = referralHelper.createTestUser()
      val person = referralHelper.createPerson(identifier = "X123456")
      val savedReferral = referralHelper.createReferral(person = person, submittedBy = testUser)
      referralRepository.save(savedReferral)

      referralHelper.stubCommunityManagerForReferral(person)

      probationPractitionerDetailsRepository.save(
        ProbationPractitionerDetails(
          id = UUID.randomUUID(),
          referralId = savedReferral.id,
          name = "Jane Doe",
          ppDetailsFoundAndCorrect = false,
          updatedAt = OffsetDateTime.now(),
          updatedBy = testUser.id,
        ),
      )

      webTestClient.get()
        .uri("/bff/task-list-status/${savedReferral.id}")
        .headers(setAuthorisation())
        .exchange()
        .expectStatus().isOk
        .expectBody<TaskListStatusResponseDto>()
        .consumeWith { response ->
          val body = response.responseBody!!
          body.contactDetailsStatus shouldBe ContactDetailsDto(false, TaskListStatusItem.completed())
        }
    }
  }

  @Nested
  @DisplayName("PATCH /draft-referral/person-needs/:referralId")
  inner class CriminogenicNeedsPatchTest {

    @BeforeEach
    fun setup() {
      testDataCleaner.cleanAllTables()
      testUser = referralHelper.ensureReferralUser()
    }

    @Test
    fun `should return unauthorized if no token`() {
      assertUnauthorized(PATCH, "/draft-referral/person-needs/${UUID.randomUUID()}")
    }

    @Test
    fun `should return bad request when selected criminogenic need has no details`() {
      whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)

      val person = referralHelper.createPerson()
      val communityServiceProvider = referralHelper.getCommunityServiceProvider()
      val referral = referralHelper.createDraftReferral(person = person, createdBy = testUser.id)

      referralHelper.createProviderAssignment(referral, communityServiceProvider)

      val request = CriminogenicNeedsRequest(hasAccommodationNeeds = true)

      webTestClient.patch()
        .uri("/draft-referral/person-needs/${referral.id}")
        .headers(setAuthorisation())
        .bodyValue(request)
        .exchange()
        .expectStatus().isBadRequest

      referralCriminogenicNeedsRepository.findByReferralId(referral.id) shouldBe null
    }

    @Test
    fun `should return OK and create criminogenic needs for a draft referral`() {
      whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)

      val person = referralHelper.createPerson()
      val communityServiceProvider = referralHelper.getCommunityServiceProvider()
      val referral = referralHelper.createDraftReferral(person = person, createdBy = testUser.id)

      referralHelper.createProviderAssignment(referral, communityServiceProvider)

      val request = CriminogenicNeedsRequest(
        hasAccommodationNeeds = true,
        accommodationDetails = "Needs emergency housing",
        hasDrugUseNeeds = false,
      )

      webTestClient.patch()
        .uri("/draft-referral/person-needs/${referral.id}")
        .headers(setAuthorisation())
        .bodyValue(request)
        .exchange()
        .expectStatus().isOk
        .expectBody<ReferralCriminogenicNeedsDto>()
        .consumeWith { response ->
          val body = response.responseBody!!
          body.referralId shouldBe referral.id
          body.refereeName.firstName shouldBe person.firstName
          body.refereeName.lastName shouldBe person.lastName
          body.hasAccommodationNeeds shouldBe true
          body.accommodationDetails shouldBe "Needs emergency housing"
          body.hasDrugUseNeeds shouldBe false
          body.updatedBy shouldBe testUser.id
        }

      val savedCriminogenicNeedsRecord = referralCriminogenicNeedsRepository.findByReferralId(referral.id)
      savedCriminogenicNeedsRecord shouldNotBe null
      savedCriminogenicNeedsRecord!!.hasAccommodationNeeds shouldBe true
      savedCriminogenicNeedsRecord.accommodationDetails shouldBe "Needs emergency housing"
      savedCriminogenicNeedsRecord.hasDrugUseNeeds shouldBe false
      savedCriminogenicNeedsRecord.updatedBy shouldBe testUser.id
    }

    @Test
    fun `should return OK and update existing criminogenic needs for a draft referral`() {
      whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)

      val person = referralHelper.createPerson()
      val communityServiceProvider = referralHelper.getCommunityServiceProvider()
      val referral = referralHelper.createDraftReferral(person = person, createdBy = testUser.id)
      referralHelper.createProviderAssignment(referral, communityServiceProvider)

      val existing = referralCriminogenicNeedsRepository.save(
        ReferralCriminogenicNeeds(
          id = UUID.randomUUID(),
          referral = referral,
          hasAccommodationNeeds = false,
          updatedAt = OffsetDateTime.now().minusDays(1),
          updatedBy = testUser.id,
        ),
      )

      val request = CriminogenicNeedsRequest(hasAccommodationNeeds = true, accommodationDetails = "Updated accommodation details")

      webTestClient.patch()
        .uri("/draft-referral/person-needs/${referral.id}")
        .headers(setAuthorisation())
        .bodyValue(request)
        .exchange()
        .expectStatus().isOk
        .expectBody<ReferralCriminogenicNeedsDto>()
        .consumeWith { response ->
          val body = response.responseBody!!
          body.id shouldBe existing.id
          body.refereeName.firstName shouldBe person.firstName
          body.refereeName.lastName shouldBe person.lastName
          body.hasAccommodationNeeds shouldBe true
          body.accommodationDetails shouldBe "Updated accommodation details"
        }

      val savedCriminogenicNeedsRecord = referralCriminogenicNeedsRepository.findByReferralId(referral.id)
      savedCriminogenicNeedsRecord shouldNotBe null
      savedCriminogenicNeedsRecord!!.id shouldBe existing.id
      savedCriminogenicNeedsRecord.hasAccommodationNeeds shouldBe true
      savedCriminogenicNeedsRecord.accommodationDetails shouldBe "Updated accommodation details"
    }

    @Test
    fun `should clear previously saved needs when patch payload omits those fields`() {
      whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)

      val person = referralHelper.createPerson()
      val communityServiceProvider = referralHelper.getCommunityServiceProvider()
      val referral = referralHelper.createDraftReferral(person = person, createdBy = testUser.id)
      referralHelper.createProviderAssignment(referral, communityServiceProvider)

      val existing = referralCriminogenicNeedsRepository.save(
        ReferralCriminogenicNeeds(
          id = UUID.randomUUID(),
          referral = referral,
          hasAccommodationNeeds = true,
          accommodationDetails = "Needs emergency housing",
          hasFinancialNeeds = true,
          financialDetails = "Needs debt support",
          updatedAt = OffsetDateTime.now().minusDays(1),
          updatedBy = testUser.id,
        ),
      )

      val request = CriminogenicNeedsRequest(
        hasFinancialNeeds = true,
        financialDetails = "Updated debt support",
      )

      webTestClient.patch()
        .uri("/draft-referral/person-needs/${referral.id}")
        .headers(setAuthorisation())
        .bodyValue(request)
        .exchange()
        .expectStatus().isOk
        .expectBody<ReferralCriminogenicNeedsDto>()
        .consumeWith { response ->
          val body = response.responseBody!!
          body.id shouldBe existing.id
          body.refereeName.firstName shouldBe person.firstName
          body.refereeName.lastName shouldBe person.lastName
          body.hasAccommodationNeeds shouldBe null
          body.accommodationDetails shouldBe null
          body.hasFinancialNeeds shouldBe true
          body.financialDetails shouldBe "Updated debt support"
        }

      val savedCriminogenicNeedsRecord = referralCriminogenicNeedsRepository.findByReferralId(referral.id)
      savedCriminogenicNeedsRecord shouldNotBe null
      savedCriminogenicNeedsRecord!!.id shouldBe existing.id
      savedCriminogenicNeedsRecord.hasAccommodationNeeds shouldBe null
      savedCriminogenicNeedsRecord.accommodationDetails shouldBe null
      savedCriminogenicNeedsRecord.hasFinancialNeeds shouldBe true
      savedCriminogenicNeedsRecord.financialDetails shouldBe "Updated debt support"
    }
  }

  @Nested
  @DisplayName("GET /bff/draft-referral/person-needs/:referralId")
  inner class CriminogenicNeedsGetTest {

    @BeforeEach
    fun setup() {
      testDataCleaner.cleanAllTables()
      testUser = referralHelper.ensureReferralUser()
    }

    @Test
    fun `should return unauthorized if no token`() {
      assertUnauthorized(GET, "/bff/draft-referral/person-needs/${UUID.randomUUID()}")
    }

    @Test
    fun `should return not found when criminogenic needs do not exist for referral`() {
      val person = referralHelper.createPerson()
      val communityServiceProvider = referralHelper.getCommunityServiceProvider()
      val referral = referralHelper.createDraftReferral(person = person, createdBy = testUser.id)
      referralHelper.createProviderAssignment(referral, communityServiceProvider)

      assertNotFound(GET, "/bff/draft-referral/person-needs/${referral.id}")
    }

    @Test
    fun `should return criminogenic needs for a referral`() {
      val person = referralHelper.createPerson()
      val communityServiceProvider = referralHelper.getCommunityServiceProvider()
      val referral = referralHelper.createDraftReferral(person = person, createdBy = testUser.id)
      referralHelper.createProviderAssignment(referral, communityServiceProvider)

      referralCriminogenicNeedsRepository.save(
        ReferralCriminogenicNeeds(
          id = UUID.randomUUID(),
          referral = referral,
          hasFinancialNeeds = true,
          financialDetails = "Needs debt management support",
          updatedAt = OffsetDateTime.now(),
          updatedBy = testUser.id,
        ),
      )

      webTestClient.get()
        .uri("/bff/draft-referral/person-needs/${referral.id}")
        .headers(setAuthorisation())
        .exchange()
        .expectStatus().isOk
        .expectBody<ReferralCriminogenicNeedsDto>()
        .consumeWith { response ->
          val body = response.responseBody!!
          body.referralId shouldBe referral.id
          body.refereeName.firstName shouldBe person.firstName
          body.refereeName.lastName shouldBe person.lastName
          body.hasFinancialNeeds shouldBe true
          body.financialDetails shouldBe "Needs debt management support"
          body.updatedBy shouldBe testUser.id
        }
    }
  }

  @Nested
  @DisplayName("GET /bff/draft-referral/{referralId}/offence-sentence")
  inner class OffenceSentenceInfoEndPoint {

    @BeforeEach
    fun setup() {
      testDataCleaner.cleanAllTables()
      testUser = referralHelper.ensureReferralUser()
    }

    @Test
    fun `should return unauthorized if no token`() {
      assertUnauthorized(GET, "/bff/draft-referral/${UUID.randomUUID()}/offence-sentence")
    }

    @Test
    fun `should return 404 when referral does not exist`() {
      assertNotFound(GET, "/bff/draft-referral/${UUID.randomUUID()}/offence-sentence")
    }

    @Test
    fun `should return 200 with offence and sentence info for a known referral`() {
      val person = referralHelper.createPerson(identifier = CRN)
      val referral = referralHelper.createReferral(person, submittedBy = testUser)
      stubOffenceAndSentenceCandidates(
        CRN,
        offenceAndSentenceCandidate(101, "Theft", "Shoplifting", "Community order", "2026-03-01T00:00:00Z"),
      )

      webTestClient.get()
        .uri("/bff/draft-referral/${referral.id}/offence-sentence")
        .headers(setAuthorisation())
        .exchange()
        .expectStatus().isOk
        .expectBody<OffenceSentenceInfoBffResponseDto>()
        .consumeWith { response ->
          val body = response.responseBody!!
          body.crn shouldBe CRN
          body.dateOfBirth shouldBe person.dateOfBirth.toFormattedDateOfBirthLong()
          body.firstName shouldBe person.firstName
          body.lastName shouldBe person.lastName
          body.offenceSentenceInfo.offence shouldBe "Theft"
          body.offenceSentenceInfo.offenceSubCategory shouldBe "Shoplifting"
          body.offenceSentenceInfo.outcome shouldBe "Community order"
          body.offenceSentenceInfo.sentenceId shouldBe "101"
          body.offenceSentenceInfo.sentenceEndDate shouldBe LocalDate.of(2026, 3, 1)
          body.offenceSentenceInfo.expectedReleaseDate shouldBe null
          body.offenceSentenceInfo.hasLicenceConditionsOrZones shouldBe null
          body.offenceSentenceInfo.licenceConditionsOrZonesDetails shouldBe null
        }
    }

    @Test
    fun `should return 400 when person is identified by prison number`() {
      whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)

      val person = referralHelper.createPerson(identifier = "A1234BC")
      val referral = referralHelper.createReferral(person, submittedBy = testUser)
      stubCprPrisonPerson(person.identifier, hasCrns = false)

      webTestClient.get()
        .uri("/bff/draft-referral/${referral.id}/offence-sentence")
        .headers(setAuthorisation())
        .exchange()
        .expectStatus().isBadRequest
    }

    @Test
    fun `should return the single nDelius sentence without persisting it on get`() {
      val person = referralHelper.createPerson(identifier = CRN)
      val referral = referralHelper.createReferral(person, submittedBy = testUser)
      stubOffenceAndSentenceCandidates(
        CRN,
        offenceAndSentenceCandidate(102, "Burglary", "Domestic burglary", "Suspended sentence", "2025-11-30T00:00:00Z"),
      )

      webTestClient.get()
        .uri("/bff/draft-referral/${referral.id}/offence-sentence")
        .headers(setAuthorisation())
        .exchange()
        .expectStatus().isOk
        .expectBody()
        .jsonPath("$.offenceSentenceInfo.sentenceId").isEqualTo("102")
        .jsonPath("$.offenceSentenceInfo.offence").isEqualTo("Burglary")
        .jsonPath("$.offenceSentenceInfo.sentenceEndDate").isEqualTo("2025-11-30")
        .jsonPath("$.offenceSentenceInfo.expectedReleaseDate").doesNotExist()

      referralOffenceSentenceRepository.findByReferralId(referral.id) shouldBe null
    }

    @Test
    fun `should return the selected nDelius sentence and stored licence details`() {
      whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)

      val person = referralHelper.createPerson(identifier = CRN)
      val communityServiceProvider = referralHelper.getCommunityServiceProvider()
      val referral = referralHelper.createDraftReferral(person = person, createdBy = testUser.id)
      referralHelper.createProviderAssignment(referral, communityServiceProvider)
      stubOffenceAndSentenceCandidates(
        CRN,
        offenceAndSentenceCandidate(103, "Assault", "Common assault", "18 month community order", "2026-03-01T00:00:00Z"),
      )

      val request = UpdateOffenceSentenceRequest(
        sentenceId = "103",
        offence = "Request-only offence",
        offenceSubCategory = "Request-only category",
        outcome = "Request-only outcome",
        sentenceEndDate = LocalDate.of(2030, 1, 1),
        hasLicenceConditionsOrZones = true,
        licenceConditionsOrZonesDetails = "No contact with victim",
      )

      webTestClient.patch()
        .uri("/draft-referral/${referral.id}/offence-sentence")
        .headers(setAuthorisation())
        .bodyValue(request)
        .exchange()
        .expectStatus().isOk

      webTestClient.get()
        .uri("/bff/draft-referral/${referral.id}/offence-sentence")
        .headers(setAuthorisation())
        .exchange()
        .expectStatus().isOk
        .expectBody<OffenceSentenceInfoBffResponseDto>()
        .consumeWith { response ->
          val body = response.responseBody!!
          body.crn shouldBe CRN
          body.dateOfBirth shouldBe person.dateOfBirth.toFormattedDateOfBirthLong()
          body.offenceSentenceInfo.sentenceId shouldBe "103"
          body.offenceSentenceInfo.offence shouldBe "Assault"
          body.offenceSentenceInfo.offenceSubCategory shouldBe "Common assault"
          body.offenceSentenceInfo.outcome shouldBe "18 month community order"
          body.offenceSentenceInfo.sentenceEndDate shouldBe LocalDate.of(2026, 3, 1)
          body.offenceSentenceInfo.expectedReleaseDate shouldBe null
          body.offenceSentenceInfo.hasLicenceConditionsOrZones shouldBe true
          body.offenceSentenceInfo.licenceConditionsOrZonesDetails shouldBe "No contact with victim"
        }

      val persisted = referralOffenceSentenceRepository.findByReferralId(referral.id)!!
      persisted.sentenceEventId shouldBe 103L
      persisted.offence shouldBe "Assault"
      persisted.offenceSubCategory shouldBe "Common assault"
      persisted.outcome shouldBe "18 month community order"
      persisted.sentenceEndDate shouldBe LocalDate.of(2026, 3, 1)
    }
  }

  @Nested
  @DisplayName("PATCH /draft-referral/{referralId}/offence-sentence")
  inner class OffenceSentencePatchTest {

    @BeforeEach
    fun setup() {
      testDataCleaner.cleanAllTables()
      testUser = referralHelper.ensureReferralUser()
    }

    @Test
    fun `should return unauthorized if no token`() {
      assertUnauthorized(PATCH, "/draft-referral/${UUID.randomUUID()}/offence-sentence")
    }

    @Test
    fun `should return 404 when referral does not exist`() {
      whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)

      val request = UpdateOffenceSentenceRequest(offence = "Robbery")

      assertNotFound(PATCH, "/draft-referral/${UUID.randomUUID()}/offence-sentence", request)
    }

    @Test
    fun `should allow patch when person is identified by prison number`() {
      whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)

      val person = referralHelper.createPerson(identifier = "A1234BC")
      val communityServiceProvider = referralHelper.getCommunityServiceProvider()
      val referral = referralHelper.createDraftReferral(person = person, createdBy = testUser.id)
      referralHelper.createProviderAssignment(referral, communityServiceProvider)
      stubCprPrisonPerson(person.identifier)
      stubOffenceAndSentenceCandidates(
        "A123456",
        offenceAndSentenceCandidate(201, "Robbery", "Street robbery", "Community order", "2026-01-01T00:00:00Z"),
      )

      val request = UpdateOffenceSentenceRequest(
        sentenceId = "201",
        offence = "Request-only offence",
        offenceSubCategory = "Request-only category",
        outcome = "Request-only outcome",
        hasLicenceConditionsOrZones = false,
      )

      webTestClient.patch()
        .uri("/draft-referral/${referral.id}/offence-sentence")
        .headers(setAuthorisation())
        .bodyValue(request)
        .exchange()
        .expectStatus().isOk
        .expectBody<OffenceSentenceInfoBffResponseDto>()
        .consumeWith { response ->
          val body = response.responseBody!!
          body.crn shouldBe "A123456"
          body.offenceSentenceInfo.sentenceId shouldBe "201"
          body.offenceSentenceInfo.offence shouldBe "Robbery"
          body.offenceSentenceInfo.offenceSubCategory shouldBe "Street robbery"
          body.offenceSentenceInfo.outcome shouldBe "Community order"
        }
    }

    @Test
    fun `should return 400 when licence condition details are missing while question is yes`() {
      whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)

      val person = referralHelper.createPerson(identifier = "X123456")
      val communityServiceProvider = referralHelper.getCommunityServiceProvider()
      val referral = referralHelper.createDraftReferral(person = person, createdBy = testUser.id)
      referralHelper.createProviderAssignment(referral, communityServiceProvider)

      val request = UpdateOffenceSentenceRequest(
        sentenceId = "203",
        offence = "Robbery",
        hasLicenceConditionsOrZones = true,
        licenceConditionsOrZonesDetails = null,
      )

      webTestClient.patch()
        .uri("/draft-referral/${referral.id}/offence-sentence")
        .headers(setAuthorisation())
        .bodyValue(request)
        .exchange()
        .expectStatus().isBadRequest

      referralOffenceSentenceRepository.findByReferralId(referral.id) shouldBe null
    }

    @Test
    fun `should reject an update without a selected sentence`() {
      whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)

      val person = referralHelper.createPerson(identifier = CRN)
      val communityServiceProvider = referralHelper.getCommunityServiceProvider()
      val referral = referralHelper.createDraftReferral(person = person, createdBy = testUser.id)
      referralHelper.createProviderAssignment(referral, communityServiceProvider)

      val request = UpdateOffenceSentenceRequest(
        offence = "Request-only offence",
        offenceSubCategory = "Request-only category",
        outcome = "Request-only outcome",
        hasLicenceConditionsOrZones = false,
      )

      webTestClient.patch()
        .uri("/draft-referral/${referral.id}/offence-sentence")
        .headers(setAuthorisation())
        .bodyValue(request)
        .exchange()
        .expectStatus().isBadRequest

      referralOffenceSentenceRepository.findByReferralId(referral.id) shouldBe null
    }

    @Test
    fun `should return 200 and updated offence and sentence info for a known referral`() {
      whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)

      val person = referralHelper.createPerson(identifier = "X123456")
      val communityServiceProvider = referralHelper.getCommunityServiceProvider()
      val referral = referralHelper.createDraftReferral(person = person, createdBy = testUser.id)
      referralHelper.createProviderAssignment(referral, communityServiceProvider)

      val request = UpdateOffenceSentenceRequest(
        sentenceId = "202",
        offence = "Request-only offence",
        offenceSubCategory = "Request-only category",
        outcome = "Request-only outcome",
        sentenceEndDate = LocalDate.of(2030, 1, 1),
        expectedReleaseDate = LocalDate.of(2026, 2, 1),
        hasLicenceConditionsOrZones = true,
        licenceConditionsOrZonesDetails = "Cannot enter City Centre exclusion area",
      )
      stubOffenceAndSentenceCandidates(
        "X123456",
        offenceAndSentenceCandidate(202, "Theft", "Shoplifting", "Community order", "2025-12-15T00:00:00Z"),
      )

      webTestClient.patch()
        .uri("/draft-referral/${referral.id}/offence-sentence")
        .headers(setAuthorisation())
        .bodyValue(request)
        .exchange()
        .expectStatus().isOk
        .expectBody<OffenceSentenceInfoBffResponseDto>()
        .consumeWith { response ->
          val body = response.responseBody!!
          body.firstName shouldBe person.firstName
          body.lastName shouldBe person.lastName
          body.offenceSentenceInfo.sentenceId shouldBe "202"
          body.offenceSentenceInfo.offence shouldBe "Theft"
          body.offenceSentenceInfo.offenceSubCategory shouldBe "Shoplifting"
          body.offenceSentenceInfo.outcome shouldBe "Community order"
          body.offenceSentenceInfo.sentenceEndDate shouldBe LocalDate.of(2025, 12, 15)
          body.offenceSentenceInfo.expectedReleaseDate shouldBe null
          body.offenceSentenceInfo.hasLicenceConditionsOrZones shouldBe true
          body.offenceSentenceInfo.licenceConditionsOrZonesDetails shouldBe "Cannot enter City Centre exclusion area"
        }

      val persistedRecord = referralOffenceSentenceRepository.findByReferralId(referral.id)
      persistedRecord shouldNotBe null
      persistedRecord!!.sentenceEventId shouldBe 202L
      persistedRecord.offence shouldBe "Theft"
      persistedRecord.offenceSubCategory shouldBe "Shoplifting"
      persistedRecord.outcome shouldBe "Community order"
      persistedRecord.sentenceEndDate shouldBe LocalDate.of(2025, 12, 15)
      persistedRecord.expectedReleaseDate shouldBe null
      persistedRecord.hasLicenceConditionsOrZones shouldBe true
      persistedRecord.licenceConditionsOrZonesDetails shouldBe "Cannot enter City Centre exclusion area"
      persistedRecord.createdBy shouldBe testUser.id
      persistedRecord.updatedBy shouldBe testUser.id
    }

    @Test
    fun `should update existing offence and sentence details when record already exists`() {
      whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)

      val person = referralHelper.createPerson(identifier = CRN)
      val communityServiceProvider = referralHelper.getCommunityServiceProvider()
      val referral = referralHelper.createDraftReferral(person = person, createdBy = testUser.id)
      referralHelper.createProviderAssignment(referral, communityServiceProvider)

      val firstRequest = UpdateOffenceSentenceRequest(
        sentenceId = "301",
        offence = "Request-only offence",
        outcome = "Request-only outcome",
        hasLicenceConditionsOrZones = true,
        licenceConditionsOrZonesDetails = "Initial exclusion zone",
      )
      stubOffenceAndSentenceCandidates(
        CRN,
        offenceAndSentenceCandidate(301, "Robbery", "Street robbery", "Community order", "2026-01-01T00:00:00Z"),
        offenceAndSentenceCandidate(302, "Fraud", "Benefit fraud", "Suspended sentence", "2025-08-01T00:00:00Z"),
      )

      webTestClient.patch()
        .uri("/draft-referral/${referral.id}/offence-sentence")
        .headers(setAuthorisation())
        .bodyValue(firstRequest)
        .exchange()
        .expectStatus().isOk

      val initialRecord = referralOffenceSentenceRepository.findByReferralId(referral.id)
      initialRecord shouldNotBe null

      val existingRecordId = initialRecord!!.id

      val secondRequest = UpdateOffenceSentenceRequest(
        sentenceId = "302",
        offence = "Request-only replacement",
        offenceSubCategory = "Request-only category",
        outcome = "Request-only outcome",
        hasLicenceConditionsOrZones = false,
        licenceConditionsOrZonesDetails = "Should be removed",
      )

      webTestClient.patch()
        .uri("/draft-referral/${referral.id}/offence-sentence")
        .headers(setAuthorisation())
        .bodyValue(secondRequest)
        .exchange()
        .expectStatus().isOk
        .expectBody<OffenceSentenceInfoBffResponseDto>()
        .consumeWith { response ->
          val body = response.responseBody!!
          body.offenceSentenceInfo.hasLicenceConditionsOrZones shouldBe false
          body.offenceSentenceInfo.licenceConditionsOrZonesDetails shouldBe null
        }

      val updatedRecord = referralOffenceSentenceRepository.findByReferralId(referral.id)
      updatedRecord shouldNotBe null
      updatedRecord!!.id shouldBe existingRecordId
      updatedRecord.sentenceEventId shouldBe 302L
      updatedRecord.offence shouldBe "Fraud"
      updatedRecord.offenceSubCategory shouldBe "Benefit fraud"
      updatedRecord.outcome shouldBe "Suspended sentence"
      updatedRecord.hasLicenceConditionsOrZones shouldBe false
      updatedRecord.licenceConditionsOrZonesDetails shouldBe null
      updatedRecord.updatedBy shouldBe testUser.id
      updatedRecord.updatedAt shouldNotBe null
    }

    @Test
    fun `should persist the selected sentence dates rather than dates in the request`() {
      whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)

      val person = referralHelper.createPerson(identifier = "X123456")
      val communityServiceProvider = referralHelper.getCommunityServiceProvider()
      val referral = referralHelper.createDraftReferral(person = person, createdBy = testUser.id)
      referralHelper.createProviderAssignment(referral, communityServiceProvider)

      val request = UpdateOffenceSentenceRequest(
        sentenceId = "401",
        offence = "Request-only offence",
        offenceSubCategory = "Request-only category",
        outcome = "Request-only outcome",
        sentenceEndDate = LocalDate.of(2030, 1, 1),
        expectedReleaseDate = LocalDate.of(2030, 2, 1),
        hasLicenceConditionsOrZones = true,
        licenceConditionsOrZonesDetails = "Cannot enter City Centre exclusion area",
      )
      stubOffenceAndSentenceCandidates(
        "X123456",
        offenceAndSentenceCandidate(401, "Robbery", "Street robbery", "12 month community order", "2026-01-01T00:00:00Z"),
      )

      webTestClient.patch()
        .uri("/draft-referral/${referral.id}/offence-sentence")
        .headers(setAuthorisation())
        .bodyValue(request)
        .exchange()
        .expectStatus().isOk
        .expectBody<OffenceSentenceInfoBffResponseDto>()
        .consumeWith { response ->
          val body = response.responseBody!!
          body.offenceSentenceInfo.sentenceId shouldBe "401"
          body.offenceSentenceInfo.offence shouldBe "Robbery"
          body.offenceSentenceInfo.sentenceEndDate shouldBe LocalDate.of(2026, 1, 1)
          body.offenceSentenceInfo.expectedReleaseDate shouldBe null
        }

      val persistedRecord = referralOffenceSentenceRepository.findByReferralId(referral.id)
      persistedRecord shouldNotBe null
      persistedRecord!!.sentenceEventId shouldBe 401L
      persistedRecord.sentenceEndDate shouldBe LocalDate.of(2026, 1, 1)
      persistedRecord.expectedReleaseDate shouldBe null
    }
  }
}
