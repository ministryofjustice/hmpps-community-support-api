package uk.gov.justice.digital.hmpps.communitysupportapi.controller

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.whenever
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpMethod.GET
import org.springframework.http.HttpMethod.POST
import org.springframework.http.MediaType
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.test.web.reactive.server.expectBody
import uk.gov.justice.digital.hmpps.communitysupportapi.authorization.UserMapper
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.AppointmentIcsFeedbackResponse
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.CaseWorkerSummaryDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.CreateIcsFeedbackRequest
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.IcsFeedbackAttendanceBffDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.IcsFeedbackCheckAnswersBffDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.IcsFeedbackHowSessionTookPlaceBffDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.IcsFeedbackIdentifiedAdditionalSupportNeedsBffResponseDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.IcsFeedbackSessionDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.RecordSessionRequest
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.SessionDurationRequest
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.SessionMethodRequest
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.SessionMethodType
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.SessionNotHappenReason
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.SessionNotHappenReasonRequest
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.ActorType
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.AppointmentDeliveryMethod
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.AppointmentType
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.Referral
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.ReferralEventType
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.ReferralUser
import uk.gov.justice.digital.hmpps.communitysupportapi.integration.AppointmentTestSupport
import uk.gov.justice.digital.hmpps.communitysupportapi.integration.IntegrationTestBase
import uk.gov.justice.digital.hmpps.communitysupportapi.integration.ReferralTestSupport
import uk.gov.justice.digital.hmpps.communitysupportapi.model.AppointmentStatusHistoryType
import uk.gov.justice.digital.hmpps.communitysupportapi.model.ProbationOffice
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.AppointmentIcsFeedbackRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.AppointmentIcsRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.AppointmentStatusHistoryRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.PersonAdditionalSupportNeedsRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.PersonRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.ReferralEventRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.ReferralRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.testdata.ExternalApiResponse.CRN
import uk.gov.justice.digital.hmpps.communitysupportapi.testdata.factory.PersonAdditionalDetailsFactory
import uk.gov.justice.digital.hmpps.communitysupportapi.testdata.factory.PersonAdditionalSupportNeedsFactory
import uk.gov.justice.hmpps.kotlin.auth.HmppsAuthenticationHolder
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID

class AppointmentIcsFeedbackControllerIntegrationTest : IntegrationTestBase() {

  @Autowired
  private lateinit var referralRepository: ReferralRepository

  @Autowired
  private lateinit var appointmentIcsRepository: AppointmentIcsRepository

  @Autowired
  private lateinit var appointmentIcsFeedbackRepository: AppointmentIcsFeedbackRepository

  @Autowired
  private lateinit var appointmentStatusHistoryRepository: AppointmentStatusHistoryRepository

  @Autowired
  private lateinit var referralEventRepository: ReferralEventRepository

  @Autowired
  private lateinit var referralHelper: ReferralTestSupport

  @Autowired
  private lateinit var appointmentHelper: AppointmentTestSupport

  @Autowired
  private lateinit var personRepository: PersonRepository

  @Autowired
  private lateinit var personAdditionalSupportNeedsRepository: PersonAdditionalSupportNeedsRepository

  @MockitoBean
  private lateinit var userMapper: UserMapper

  private lateinit var referral: Referral
  private lateinit var referralId: UUID
  private lateinit var referralCaseReference: String
  private lateinit var testUser: ReferralUser

  @BeforeEach
  fun setUp() {
    val person = referralHelper.createPerson(firstName = "Alex", lastName = "Jones", identifier = "X654321")
    testUser = referralHelper.ensureReferralUser()
    referral = referralHelper.createReferral(person, submittedBy = testUser)
    referralId = referral.id
    referralCaseReference = referral.referenceNumber!!
  }

  // ── Helpers ───────────────────────────────────────────────────────────────

  private fun createIcsAppointmentId(
    appointmentDateTime: LocalDateTime = LocalDateTime.of(2026, 4, 9, 10, 0),
    method: AppointmentDeliveryMethod = AppointmentDeliveryMethod.PHONE_CALL,
    createdAt: LocalDateTime = LocalDateTime.of(2026, 4, 8, 9, 0),
  ): UUID {
    val referral = referralRepository.findById(referralId).orElseThrow()
    val appointment = appointmentHelper.createAppointment(referral)
    appointmentHelper.createAppointmentStatusHistory(appointment)
    val delivery = appointmentHelper.createAppointmentDelivery(method, methodDetails = "Not feeling well enough to attend in person")
    val ics = appointmentHelper.createAppointmentIcs(
      appointment,
      delivery,
      testUser,
      appointmentDateTime,
      createdAt,
      listOf("Phone call"),
    )
    return ics.id
  }

  // ── Tests ─────────────────────────────────────────────────────────────────

  @Nested
  @DisplayName("ICS feedback appointment selection")
  inner class LatestCreatedFeedback {
    @Test
    fun `should return page data for the selected appointment rather than the newest booking`() {
      val phoneId = createIcsAppointmentId()
      val videoId = createIcsAppointmentId(
        LocalDateTime.of(2026, 4, 10, 11, 0),
        AppointmentDeliveryMethod.VIDEO_CALL,
        createdAt = LocalDateTime.of(2026, 4, 9, 9, 0),
      )

      listOf(phoneId to "PHONE", videoId to "VIDEO").forEachIndexed { index, (id, method) ->
        webTestClient.post()
          .uri("/bff/ics-feedback/$referralCaseReference/did-session-take-place")
          .headers(setAuthorisation())
          .contentType(MediaType.APPLICATION_JSON)
          .bodyValue(mapOf("icsId" to id))
          .exchange()
          .expectStatus().isOk
          .expectBody()
          .jsonPath("$.appointmentType").isEqualTo("ICS")
          .jsonPath("$.sessionMethod.type").isEqualTo(method)
          .jsonPath("$.date").doesNotExist()

        webTestClient.post()
          .uri("/bff/ics-feedback/$referralCaseReference/session-details")
          .headers(setAuthorisation())
          .contentType(MediaType.APPLICATION_JSON)
          .bodyValue(mapOf("icsId" to id))
          .exchange()
          .expectStatus().isOk
          .expectBody()
          .jsonPath("$.date").isEqualTo(LocalDate.of(2026, 4, 9 + index).toString())
          .jsonPath("$.time.hour").isEqualTo(10 + index)
          .jsonPath("$.referralFirstName").isEqualTo("Alex")
          .jsonPath("$.sessionMethod").doesNotExist()
      }
    }

    @Test
    fun `should reject a missing appointment ID instead of using the newest booking`() {
      createIcsAppointmentId()

      listOf("did-session-take-place", "session-details").forEach { page ->
        listOf("{}", """{"icsId":"invalid"}""").forEach { body ->
          webTestClient.post()
            .uri("/bff/ics-feedback/$referralCaseReference/$page")
            .headers(setAuthorisation())
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(body)
            .exchange()
            .expectStatus().isBadRequest
        }
      }
    }

    @Test
    fun `should not return page data for an appointment on another referral`() {
      val selectedId = createIcsAppointmentId()
      val otherPerson = referralHelper.createPerson(firstName = "Sam", lastName = "Jones", identifier = "X654322")
      val otherReferral = referralHelper.createReferral(otherPerson, referenceNumber = "AB1235CD", submittedBy = testUser)

      listOf("did-session-take-place", "session-details").forEach { page ->
        webTestClient.post()
          .uri("/bff/ics-feedback/${otherReferral.referenceNumber}/$page")
          .headers(setAuthorisation())
          .contentType(MediaType.APPLICATION_JSON)
          .bodyValue(mapOf("icsId" to selectedId))
          .exchange()
          .expectStatus().isNotFound
      }
    }

    @Test
    fun `should submit feedback for a retrospective appointment after a later session already has feedback`() {
      whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)
      val laterId = createIcsAppointmentId()
      val feedback = appointmentHelper.buildIcsFeedbackRequest()

      webTestClient.post()
        .uri("/referral/$referralCaseReference/ics/$laterId/feedback")
        .headers(setAuthorisation())
        .contentType(MediaType.APPLICATION_JSON)
        .bodyValue(feedback)
        .exchange()
        .expectStatus().isCreated

      val retrospectiveId = createIcsAppointmentId(
        LocalDateTime.of(2026, 4, 1, 9, 0),
        AppointmentDeliveryMethod.VIDEO_CALL,
        createdAt = LocalDateTime.of(2026, 4, 10, 9, 0),
      )

      webTestClient.get()
        .uri("/bff/ics-feedback/$referralCaseReference/check-answers")
        .headers(setAuthorisation())
        .exchange()
        .expectStatus().isOk
        .expectBody<IcsFeedbackCheckAnswersBffDto>()
        .consumeWith { result ->
          assertThat(result.responseBody!!.appointmentIcsId).isEqualTo(retrospectiveId)
        }

      webTestClient.get()
        .uri("/bff/ics-feedback/$referralCaseReference/ics/$retrospectiveId/attendance")
        .headers(setAuthorisation())
        .exchange()
        .expectStatus().isOk
        .expectBody<IcsFeedbackAttendanceBffDto>()
        .consumeWith { result ->
          val body = result.responseBody!!
          assertThat(body.date).isEqualTo(LocalDate.of(2026, 4, 1))
          assertThat(body.time.hour).isEqualTo(9)
        }

      webTestClient.post()
        .uri("/bff/ics-feedback/$referralCaseReference/session-details")
        .headers(setAuthorisation())
        .contentType(MediaType.APPLICATION_JSON)
        .bodyValue(mapOf("icsId" to retrospectiveId))
        .exchange()
        .expectStatus().isOk
        .expectBody()
        .jsonPath("$.date").isEqualTo("2026-04-01")
        .jsonPath("$.time.hour").isEqualTo(9)

      webTestClient.get()
        .uri("/bff/referral/$referralCaseReference/ics_appointment_feedback_details")
        .headers(setAuthorisation())
        .exchange()
        .expectStatus().isOk
        .expectBody<IcsFeedbackSessionDto>()
        .consumeWith { result ->
          assertThat(result.responseBody!!.appointmentDetails?.date).isEqualTo("01/04/2026")
        }

      webTestClient.post()
        .uri("/referral/$referralCaseReference/ics/$retrospectiveId/feedback")
        .headers(setAuthorisation())
        .contentType(MediaType.APPLICATION_JSON)
        .bodyValue(feedback)
        .exchange()
        .expectStatus().isCreated

      assertThat(appointmentIcsFeedbackRepository.findByAppointmentIcsId(laterId)).isNotNull()
      assertThat(appointmentIcsFeedbackRepository.findByAppointmentIcsId(retrospectiveId)).isNotNull()

      webTestClient.post()
        .uri("/referral/$referralCaseReference/ics/$retrospectiveId/feedback")
        .headers(setAuthorisation())
        .contentType(MediaType.APPLICATION_JSON)
        .bodyValue(feedback)
        .exchange()
        .expectStatus().isEqualTo(409)
    }
  }

  @Nested
  @DisplayName("POST /referral/{caseReference}/ics/{icsAppointmentId}/feedback")
  inner class SubmitIcsFeedbackEndpoint {

    @Test
    fun `should return 401 unauthorized when no token provided`() {
      assertUnauthorized(POST, "/referral/$referralCaseReference/ics/${UUID.randomUUID()}/feedback")
    }

    @Test
    fun `should return 403 forbidden when no roles provided`() {
      assertForbiddenNoRole(
        POST,
        "/referral/$referralCaseReference/ics/${UUID.randomUUID()}/feedback",
        appointmentHelper.buildIcsFeedbackRequest(),
      )
    }

    @Test
    fun `should return 403 forbidden when wrong role provided`() {
      assertForbiddenWrongRole(
        POST,
        "/referral/$referralCaseReference/ics/${UUID.randomUUID()}/feedback",
        appointmentHelper.buildIcsFeedbackRequest(),
      )
    }

    @Test
    fun `should return 404 when referral does not exist`() {
      whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)
      assertNotFound(
        POST,
        "/referral/ZZ9999ZZ/ics/${UUID.randomUUID()}/feedback",
        appointmentHelper.buildIcsFeedbackRequest(),
      )
    }

    @Test
    fun `should return 404 when ics appointment does not exist`() {
      whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)
      assertNotFound(
        POST,
        "/referral/$referralCaseReference/ics/${UUID.randomUUID()}/feedback",
        appointmentHelper.buildIcsFeedbackRequest(),
      )
    }

    @Test
    fun `should return 404 when ics appointment belongs to a different referral`() {
      whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)

      val otherPerson = referralHelper.createPerson(identifier = "Y999999")
      val otherReferral = referralHelper.createReferral(otherPerson, referenceNumber = "AB1234EF", submittedBy = testUser)
      val otherAppointment = appointmentHelper.createAppointment(otherReferral)
      val createdAt = LocalDateTime.now()
      appointmentHelper.createAppointmentStatusHistory(otherAppointment, createdAt = createdAt)
      val delivery = appointmentHelper.createAppointmentDelivery()
      val otherIcs = appointmentHelper.createAppointmentIcs(
        otherAppointment,
        delivery,
        testUser,
        createdAt.plusDays(1),
        createdAt,
        listOf("Email"),
      )

      assertNotFound(
        POST,
        "/referral/$referralCaseReference/ics/${otherIcs.id}/feedback",
        appointmentHelper.buildIcsFeedbackRequest(),
      )
    }

    @Test
    fun `should return 201 and persist all feedback fields`() {
      whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)
      val icsId = createIcsAppointmentId()

      val request = appointmentHelper.buildIcsFeedbackRequest(
        didSessionHappen = true,
        howSessionTookPlace = SessionMethodRequest(
          type = SessionMethodType.PHONE,
          additionalDetails = "Client preferred phone",
        ),
        wasPersonLate = true,
        lateReason = "Car trouble",
        duration = SessionDurationRequest(hours = 1, minutes = 45),
        whatHappened = "Reviewed progress on employment goals",
        behaviour = "Engaged and motivated",
        strengthsIdentified = "Excellent communication skills",
        issuesConcernsIdentified = "Risk of housing loss",
        notifyProbationPractitioner = true,
        newlyIdentifiedAdditionalSupportNeeds = "Requires large-print materials and interpreter",
        plannedForNextSession = "Review housing options",
        actionsBeforeNextSession = "Contact housing officer",
      )

      webTestClient.post()
        .uri("/referral/$referralCaseReference/ics/$icsId/feedback")
        .contentType(MediaType.APPLICATION_JSON)
        .headers(setAuthorisation())
        .bodyValue(request)
        .exchange()
        .expectStatus().isCreated
        .expectBody<AppointmentIcsFeedbackResponse>()
        .consumeWith { result ->
          val body = result.responseBody!!

          assertThat(body.id).isNotNull()
          assertThat(body.appointmentIcsId).isEqualTo(icsId)
          assertThat(body.recordSessionDidSessionHappen).isTrue()
          assertThat(body.recordSessionHowSessionTookPlace).isEqualTo("Phone call")
          assertThat(body.recordSessionNotInPersonReason).isEqualTo("Client preferred phone")
          assertThat(body.sessionDetailsWasPersonLate).isTrue()
          assertThat(body.sessionDetailsLateReason).isEqualTo("Car trouble")
          assertThat(body.sessionDetailsDuration).isEqualTo("1 hour and 45 minutes")
          assertThat(body.sessionFeedbackWhatHappened).isEqualTo("Reviewed progress on employment goals")
          assertThat(body.sessionFeedbackBehaviour).isEqualTo("Engaged and motivated")
          assertThat(body.sessionFeedbackStrengthsIdentified).isEqualTo("Excellent communication skills")
          assertThat(body.issuesOrConcernsIdentified).isEqualTo("Risk of housing loss")
          assertThat(body.issuesOrConcernsNotifyProbationPractitioner).isTrue()
          assertThat(body.additionalSupportNeeds).isEqualTo("Requires large-print materials and interpreter")
          assertThat(body.nextStepsPlannedForNextSession).isEqualTo("Review housing options")
          assertThat(body.nextStepsActionsBeforeNextSession).isEqualTo("Contact housing officer")
          val saved = appointmentIcsFeedbackRepository.findById(body.id).orElseThrow()
          assertThat(saved.appointmentIcs.id).isEqualTo(icsId)
          assertThat(saved.recordSessionDidSessionHappen).isTrue()
          assertThat(saved.sessionDetailsDuration).isEqualTo("1 hour and 45 minutes")
          assertThat(saved.issuesConcernsNotifyProbationPractitioner).isTrue()
          assertThat(saved.additionalSupportNeeds).isEqualTo("Requires large-print materials and interpreter")
          assertThat(saved.createdBy?.id).isEqualTo(testUser.id)
          val events = referralEventRepository.findAll()
            .filter { it.eventType == ReferralEventType.APPOINTMENT_FEEDBACK_SENT }
          assertThat(events).hasSize(1)
          assertThat(events.first().referral.id).isEqualTo(referralId)
          assertThat(events.first().actorType).isEqualTo(ActorType.EXTERNAL)
          assertThat(events.first().actorId).isEqualTo(testUser.id)
        }
    }

    @Test
    fun `should return 201 when session did not happen with only required fields`() {
      whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)
      val icsId = createIcsAppointmentId()

      val request = CreateIcsFeedbackRequest(record = RecordSessionRequest(didSessionHappen = false))

      webTestClient.post()
        .uri("/referral/$referralCaseReference/ics/$icsId/feedback")
        .contentType(MediaType.APPLICATION_JSON)
        .headers(setAuthorisation())
        .bodyValue(request)
        .exchange()
        .expectStatus().isCreated
        .expectBody<AppointmentIcsFeedbackResponse>()
        .consumeWith { result ->
          val body = result.responseBody!!
          assertThat(body.recordSessionDidSessionHappen).isFalse()
          assertThat(body.recordSessionHowSessionTookPlace).isNull()
          assertThat(body.sessionDetailsWasPersonLate).isNull()
          assertThat(body.issuesOrConcernsIdentified).isNull()
          assertThat(body.additionalSupportNeeds).isNull()
          assertThat(body.nextStepsPlannedForNextSession).isNull()
        }
    }

    @Test
    fun `should return 201 when person was not late and no late reason given`() {
      whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)
      val icsId = createIcsAppointmentId()

      webTestClient.post()
        .uri("/referral/$referralCaseReference/ics/$icsId/feedback")
        .contentType(MediaType.APPLICATION_JSON)
        .headers(setAuthorisation())
        .bodyValue(appointmentHelper.buildIcsFeedbackRequest(wasPersonLate = false, lateReason = null))
        .exchange()
        .expectStatus().isCreated
        .expectBody<AppointmentIcsFeedbackResponse>()
        .consumeWith { result ->
          val body = result.responseBody!!
          assertThat(body.sessionDetailsWasPersonLate).isFalse()
          assertThat(body.sessionDetailsLateReason).isNull()
          assertThat(body.additionalSupportNeeds).isNull()
        }
    }

    @Test
    fun `should return 201 when issues identified and probation practitioner should be notified`() {
      whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)
      val icsId = createIcsAppointmentId()

      webTestClient.post()
        .uri("/referral/$referralCaseReference/ics/$icsId/feedback")
        .contentType(MediaType.APPLICATION_JSON)
        .headers(setAuthorisation())
        .bodyValue(
          appointmentHelper.buildIcsFeedbackRequest(
            issuesConcernsIdentified = "Substance misuse concern",
            notifyProbationPractitioner = true,
          ),
        )
        .exchange()
        .expectStatus().isCreated
        .expectBody<AppointmentIcsFeedbackResponse>()
        .consumeWith { result ->
          val body = result.responseBody!!
          assertThat(body.issuesOrConcernsIdentified).isEqualTo("Substance misuse concern")
          assertThat(body.issuesOrConcernsNotifyProbationPractitioner).isTrue()
        }
    }

    @Test
    fun `should return 201 and persist pdu when session happened at probation office`() {
      whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)
      val icsId = createIcsAppointmentId()

      val request = appointmentHelper.buildIcsFeedbackRequest(
        howSessionTookPlace = SessionMethodRequest(
          type = SessionMethodType.IN_PERSON_PROBATION_OFFICE,
          pdu = "PDU-North-West",
        ),
      )

      webTestClient.post()
        .uri("/referral/$referralCaseReference/ics/$icsId/feedback")
        .contentType(MediaType.APPLICATION_JSON)
        .headers(setAuthorisation())
        .bodyValue(request)
        .exchange()
        .expectStatus().isCreated
        .expectBody<AppointmentIcsFeedbackResponse>()
        .consumeWith { result ->
          val body = result.responseBody!!
          assertThat(body.recordSessionHowSessionTookPlace).isEqualTo("In person (probation office)")
          assertThat(body.recordSessionPdu).isEqualTo("PDU-North-West")
          assertThat(body.recordSessionNotInPersonReason).isNull()
          assertThat(body.recordSessionAddressLine1).isNull()

          val saved = appointmentIcsFeedbackRepository.findById(body.id).orElseThrow()
          assertThat(saved.recordSessionPdu).isEqualTo("PDU-North-West")
        }
    }

    @Test
    fun `should create APPOINTMENT_FEEDBACK_SENT referral audit event after submitting feedback`() {
      whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)
      val icsId = createIcsAppointmentId()

      webTestClient.post()
        .uri("/referral/$referralCaseReference/ics/$icsId/feedback")
        .contentType(MediaType.APPLICATION_JSON)
        .headers(setAuthorisation())
        .bodyValue(appointmentHelper.buildIcsFeedbackRequest())
        .exchange()
        .expectStatus().isCreated

      val events = referralEventRepository.findAll()
        .filter { it.eventType == ReferralEventType.APPOINTMENT_FEEDBACK_SENT }
      assertThat(events).hasSize(1)
      with(events.first()) {
        assertThat(referral.id).isEqualTo(referralId)
        assertThat(actorType).isEqualTo(ActorType.EXTERNAL)
        assertThat(actorId).isEqualTo(testUser.id)
        assertThat(createdAt).isNotNull()
      }
    }

    @Test
    fun `should persist and return separate non-attendance details when person did not attend`() {
      whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)
      val icsId = createIcsAppointmentId()
      val contact = "Called twice on 26 April and left a voicemail."
      val reasons = "The person was unwell."

      val request = CreateIcsFeedbackRequest(
        record = RecordSessionRequest(
          didSessionHappen = false,
          didPersonAttend = false,
          howTheyTriedToContactThePerson = contact,
          reasonsTheyDidNotAttend = reasons,
        ),
      )

      webTestClient.post()
        .uri("/referral/$referralCaseReference/ics/$icsId/feedback")
        .contentType(MediaType.APPLICATION_JSON)
        .headers(setAuthorisation())
        .bodyValue(request)
        .exchange()
        .expectStatus().isCreated
        .expectBody<AppointmentIcsFeedbackResponse>()
        .consumeWith { result ->
          val body = result.responseBody!!
          assertThat(body.recordSessionDidSessionHappen).isFalse()
          assertThat(body.recordSessionDidPersonAttend).isFalse()
          assertThat(body.recordSessionHowTheyTriedToContactThePerson).isEqualTo(contact)
          assertThat(body.recordSessionReasonsTheyDidNotAttend).isEqualTo(reasons)
          assertThat(body.recordSessionNotHappenReason).isNull()
          assertThat(body.recordSessionNotHappenReasonDetails).isNull()
          val saved = appointmentIcsFeedbackRepository.findById(body.id).orElseThrow()
          assertThat(saved.recordSessionDidPersonAttend).isFalse()
          assertThat(saved.recordSessionHowTheyTriedToContactThePerson).isEqualTo(contact)
          assertThat(saved.recordSessionReasonsTheyDidNotAttend).isEqualTo(reasons)
        }
    }

    @Test
    fun `should reject missing or blank non-attendance details`() {
      whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)
      val icsId = createIcsAppointmentId()
      val invalidAnswers = listOf(
        Triple(null, "Unwell", "howTheyTriedToContactThePerson"),
        Triple("", "Unwell", "howTheyTriedToContactThePerson"),
        Triple("  ", "Unwell", "howTheyTriedToContactThePerson"),
        Triple("Called twice", null, "reasonsTheyDidNotAttend"),
        Triple("Called twice", "", "reasonsTheyDidNotAttend"),
        Triple("Called twice", "  ", "reasonsTheyDidNotAttend"),
      )

      invalidAnswers.forEach { (contact, reasons, field) ->
        val response = webTestClient.post()
          .uri("/referral/$referralCaseReference/ics/$icsId/feedback")
          .contentType(MediaType.APPLICATION_JSON)
          .headers(setAuthorisation())
          .bodyValue(
            CreateIcsFeedbackRequest(
              record = RecordSessionRequest(
                didSessionHappen = false,
                didPersonAttend = false,
                howTheyTriedToContactThePerson = contact,
                reasonsTheyDidNotAttend = reasons,
              ),
            ),
          )
          .exchange()
          .expectStatus().isBadRequest
          .expectBody<String>()
          .returnResult()

        assertThat(response.responseBody).contains("$field is required")
      }

      val response = webTestClient.post()
        .uri("/referral/$referralCaseReference/ics/$icsId/feedback")
        .contentType(MediaType.APPLICATION_JSON)
        .headers(setAuthorisation())
        .bodyValue(CreateIcsFeedbackRequest(record = RecordSessionRequest(didSessionHappen = false, didPersonAttend = false)))
        .exchange()
        .expectStatus().isBadRequest
        .expectBody<String>()
        .returnResult()

      assertThat(response.responseBody)
        .contains("howTheyTriedToContactThePerson is required", "reasonsTheyDidNotAttend is required")
      assertThat(appointmentIcsFeedbackRepository.findByAppointmentIcsId(icsId)).isNull()
    }

    @Test
    fun `should return 201 and persist session not happen reason SERVICE_PROVIDER_ISSUE when person attended`() {
      whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)
      val icsId = createIcsAppointmentId()

      val request = CreateIcsFeedbackRequest(
        record = RecordSessionRequest(
          didSessionHappen = false,
          didPersonAttend = true,
          sessionNotHappenReason = SessionNotHappenReasonRequest(
            reason = SessionNotHappenReason.SERVICE_PROVIDER_ISSUE,
            details = "Room booking was cancelled due to a fire alarm.",
          ),
        ),
      )

      webTestClient.post()
        .uri("/referral/$referralCaseReference/ics/$icsId/feedback")
        .contentType(MediaType.APPLICATION_JSON)
        .headers(setAuthorisation())
        .bodyValue(request)
        .exchange()
        .expectStatus().isCreated
        .expectBody<AppointmentIcsFeedbackResponse>()
        .consumeWith { result ->
          val body = result.responseBody!!
          assertThat(body.recordSessionDidSessionHappen).isFalse()
          assertThat(body.recordSessionDidPersonAttend).isTrue()
          assertThat(body.recordSessionNotHappenReason).isEqualTo("SERVICE_PROVIDER_ISSUE")
          assertThat(body.recordSessionNotHappenReasonDetails).isEqualTo("Room booking was cancelled due to a fire alarm.")
          assertThat(body.recordSessionHowTheyTriedToContactThePerson).isNull()
          assertThat(body.recordSessionReasonsTheyDidNotAttend).isNull()
          val saved = appointmentIcsFeedbackRepository.findById(body.id).orElseThrow()
          assertThat(saved.recordSessionNotHappenReason).isEqualTo("SERVICE_PROVIDER_ISSUE")
          assertThat(saved.recordSessionNotHappenReasonDetails).isEqualTo("Room booking was cancelled due to a fire alarm.")
        }
    }

    @Test
    fun `should return 201 and persist session not happen reason PERSON_COULD_NOT_TAKE_PART when person attended`() {
      whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)
      val icsId = createIcsAppointmentId()

      val request = CreateIcsFeedbackRequest(
        record = RecordSessionRequest(
          didSessionHappen = false,
          didPersonAttend = true,
          sessionNotHappenReason = SessionNotHappenReasonRequest(
            reason = SessionNotHappenReason.REFERRAL_COULD_NOT_TAKE_PART,
            details = "Alex was in crisis and unable to engage.",
          ),
        ),
      )

      webTestClient.post()
        .uri("/referral/$referralCaseReference/ics/$icsId/feedback")
        .contentType(MediaType.APPLICATION_JSON)
        .headers(setAuthorisation())
        .bodyValue(request)
        .exchange()
        .expectStatus().isCreated
        .expectBody<AppointmentIcsFeedbackResponse>()
        .consumeWith { result ->
          val body = result.responseBody!!
          assertThat(body.recordSessionNotHappenReason).isEqualTo("REFERRAL_COULD_NOT_TAKE_PART")
          assertThat(body.recordSessionNotHappenReasonDetails).isEqualTo("Alex was in crisis and unable to engage.")
        }
    }

    @Test
    fun `should return 201 and persist session not happen reason PERSON_DID_NOT_COMPLY when person attended`() {
      whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)
      val icsId = createIcsAppointmentId()

      val request = CreateIcsFeedbackRequest(
        record = RecordSessionRequest(
          didSessionHappen = false,
          didPersonAttend = true,
          sessionNotHappenReason = SessionNotHappenReasonRequest(
            reason = SessionNotHappenReason.REFERRAL_DID_NOT_COMPLY,
            details = "Alex was disruptive and refused to engage with the session.",
          ),
        ),
      )

      webTestClient.post()
        .uri("/referral/$referralCaseReference/ics/$icsId/feedback")
        .contentType(MediaType.APPLICATION_JSON)
        .headers(setAuthorisation())
        .bodyValue(request)
        .exchange()
        .expectStatus().isCreated
        .expectBody<AppointmentIcsFeedbackResponse>()
        .consumeWith { result ->
          val body = result.responseBody!!
          assertThat(body.recordSessionNotHappenReason).isEqualTo("REFERRAL_DID_NOT_COMPLY")
          assertThat(body.recordSessionNotHappenReasonDetails).isEqualTo("Alex was disruptive and refused to engage with the session.")
          assertThat(body.additionalSupportNeeds).isNull()
        }
    }

    @Test
    fun `should set appointment status to COMPLETED when didSessionHappen is true`() {
      whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)
      val icsId = createIcsAppointmentId()

      webTestClient.post()
        .uri("/referral/$referralCaseReference/ics/$icsId/feedback")
        .contentType(MediaType.APPLICATION_JSON)
        .headers(setAuthorisation())
        .bodyValue(appointmentHelper.buildIcsFeedbackRequest(didSessionHappen = true))
        .exchange()
        .expectStatus().isCreated

      val ics = appointmentIcsRepository.findById(icsId).orElseThrow()
      val latestStatus = appointmentStatusHistoryRepository
        .findTopByAppointmentIdOrderByCreatedAtDesc(ics.appointment.id)
      assertThat(latestStatus?.status).isEqualTo(AppointmentStatusHistoryType.COMPLETED)
    }

    @Test
    fun `should set appointment status to DID_NOT_ATTEND when didSessionHappen is false and person did not come`() {
      whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)
      val icsId = createIcsAppointmentId()

      val request = CreateIcsFeedbackRequest(
        record = RecordSessionRequest(
          didSessionHappen = false,
          didPersonAttend = false,
          howTheyTriedToContactThePerson = "No answer when called twice.",
          reasonsTheyDidNotAttend = "Reason unknown.",
        ),
      )

      webTestClient.post()
        .uri("/referral/$referralCaseReference/ics/$icsId/feedback")
        .contentType(MediaType.APPLICATION_JSON)
        .headers(setAuthorisation())
        .bodyValue(request)
        .exchange()
        .expectStatus().isCreated

      val ics = appointmentIcsRepository.findById(icsId).orElseThrow()
      val latestStatus = appointmentStatusHistoryRepository
        .findTopByAppointmentIdOrderByCreatedAtDesc(ics.appointment.id)
      assertThat(latestStatus?.status).isEqualTo(AppointmentStatusHistoryType.DID_NOT_ATTEND)
    }

    @Test
    fun `should set appointment status to DID_NOT_HAPPEN when didSessionHappen is false and person attended`() {
      whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)
      val icsId = createIcsAppointmentId()

      val request = CreateIcsFeedbackRequest(
        record = RecordSessionRequest(
          didSessionHappen = false,
          didPersonAttend = true,
          sessionNotHappenReason = SessionNotHappenReasonRequest(
            reason = SessionNotHappenReason.SERVICE_PROVIDER_ISSUE,
            details = "Room was unavailable.",
          ),
        ),
      )

      webTestClient.post()
        .uri("/referral/$referralCaseReference/ics/$icsId/feedback")
        .contentType(MediaType.APPLICATION_JSON)
        .headers(setAuthorisation())
        .bodyValue(request)
        .exchange()
        .expectStatus().isCreated

      val ics = appointmentIcsRepository.findById(icsId).orElseThrow()
      val latestStatus = appointmentStatusHistoryRepository
        .findTopByAppointmentIdOrderByCreatedAtDesc(ics.appointment.id)
      assertThat(latestStatus?.status).isEqualTo(AppointmentStatusHistoryType.DID_NOT_HAPPEN)
    }

    @Test
    fun `should return 409 Conflict when same ics appointment is submitted twice`() {
      whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)
      val icsId = createIcsAppointmentId()

      val firstResponse = webTestClient.post()
        .uri("/referral/$referralCaseReference/ics/$icsId/feedback")
        .contentType(MediaType.APPLICATION_JSON)
        .headers(setAuthorisation())
        .bodyValue(appointmentHelper.buildIcsFeedbackRequest())
        .exchange()
        .expectStatus().isCreated
        .expectBody<AppointmentIcsFeedbackResponse>()
        .returnResult()
        .responseBody!!

      // Second attempt should return 409 Conflict
      webTestClient.post()
        .uri("/referral/$referralCaseReference/ics/$icsId/feedback")
        .contentType(MediaType.APPLICATION_JSON)
        .headers(setAuthorisation())
        .bodyValue(appointmentHelper.buildIcsFeedbackRequest())
        .exchange()
        .expectStatus().isEqualTo(409)

      // Only one record in the DB
      val allFeedback = appointmentIcsFeedbackRepository.findAll()
        .filter { it.appointmentIcs.id == icsId }
      assertThat(allFeedback).hasSize(1)
      assertThat(allFeedback.first().id).isEqualTo(firstResponse.id)

      // Only one audit event created
      val events = referralEventRepository.findAll()
        .filter { it.eventType == ReferralEventType.APPOINTMENT_FEEDBACK_SENT }
      assertThat(events).hasSize(1)
    }
  }

  // ── Helper to create feedback and return its id ────────────────────────────

  private fun createIcsFeedback(icsId: UUID, icsFeedbackRequest: CreateIcsFeedbackRequest): AppointmentIcsFeedbackResponse {
    whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)
    return webTestClient.post()
      .uri("/referral/$referralCaseReference/ics/$icsId/feedback")
      .contentType(MediaType.APPLICATION_JSON)
      .headers(setAuthorisation())
      .bodyValue(icsFeedbackRequest)
      .exchange()
      .expectStatus().isCreated
      .expectBody<AppointmentIcsFeedbackResponse>()
      .returnResult()
      .responseBody!!
  }

  // ── Tests for GET /bff/ics-feedback/{icsFeedbackId} ──

  @Nested
  @DisplayName("GET /bff/ics-feedback/{icsFeedbackId}")
  inner class GetIcsFeedbackEndpoint {

    @Test
    fun `should return 401 unauthorized when no token provided`() {
      assertUnauthorized(GET, "/bff/ics-feedback/${UUID.randomUUID()}")
    }

    @Test
    fun `should return 403 forbidden when no roles provided`() {
      assertForbiddenNoRole(GET, "/bff/ics-feedback/${UUID.randomUUID()}")
    }

    @Test
    fun `should return 403 forbidden when wrong role provided`() {
      assertForbiddenWrongRole(GET, "/bff/ics-feedback/${UUID.randomUUID()}")
    }

    @Test
    fun `should return 404 when feedback does not exist`() {
      assertNotFound(GET, "/bff/ics-feedback/${UUID.randomUUID()}")
    }

    @Test
    fun `should return ICS feedback with session details for DID_NOT_HAPPEN appointment`() {
      val icsId = createIcsAppointmentId()
      val icsFeedbackRequest = CreateIcsFeedbackRequest(
        record = RecordSessionRequest(
          didSessionHappen = false,
          didPersonAttend = true,
          sessionNotHappenReason = SessionNotHappenReasonRequest(
            reason = SessionNotHappenReason.REFERRAL_DID_NOT_COMPLY,
            details = "Alex was disruptive and refused to engage with the session.",
          ),
        ),
      )

      referralHelper.assignCaseWorkers(referral, referralHelper.createCaseWorkers("CaseWorker One"))

      val icsFeedback = createIcsFeedback(icsId, icsFeedbackRequest)

      appointmentHelper.updateAppointmentStatusHistory(icsId, AppointmentStatusHistoryType.DID_NOT_HAPPEN)

      webTestClient.get()
        .uri("/bff/ics-feedback/${icsFeedback.id}")
        .headers(setAuthorisation())
        .exchange()
        .expectStatus().isOk
        .expectBody<AppointmentIcsFeedbackResponse>()
        .consumeWith { result ->
          val body = result.responseBody!!
          assertThat(body.id).isEqualTo(icsFeedback.id)
          assertThat(body.appointmentIcsId).isEqualTo(icsId)
          assertThat(body.recordSessionDidSessionHappen).isFalse()
          assertThat(body.recordSessionDidPersonAttend).isTrue()
          assertThat(body.recordSessionNotHappenReason).isEqualTo("REFERRAL_DID_NOT_COMPLY")
          assertThat(body.recordSessionNotHappenReasonDetails).isEqualTo("Alex was disruptive and refused to engage with the session.")

          assertThat(body.sessionFeedbackAppointmentDetails?.currentCaseworkers).isEqualTo(
            listOf(CaseWorkerSummaryDto(fullName = "CaseWorker One", emailAddress = "test-user")),
          )
          assertThat(body.sessionFeedbackAppointmentDetails?.feedbackSubmittedBy).isEqualTo(
            CaseWorkerSummaryDto(fullName = "fullname", emailAddress = "test-user"),
          )
          assertThat(body.sessionFeedbackAppointmentDetails?.startDateTime).isEqualTo("2026-04-09T10:00:00")
          assertThat(body.sessionFeedbackAppointmentDetails?.appointmentDeliveryDetails?.method).isEqualTo(AppointmentDeliveryMethod.PHONE_CALL)
          assertThat(body.sessionFeedbackAppointmentDetails?.appointmentDeliveryDetails?.methodDetails).isEqualTo("Not feeling well enough to attend in person")
          assertThat(body.sessionFeedbackAppointmentDetails?.sessionCommunications).isEqualTo(listOf("Phone call"))
          assertThat(body.sessionFeedbackAppointmentDetails?.personFirstName).isEqualTo("Alex")
        }
    }

    @Test
    fun `should return ICS feedback with session details for DID_NOT_ATTEND appointment`() {
      val icsId = createIcsAppointmentId()
      val icsFeedbackRequest = CreateIcsFeedbackRequest(
        record = RecordSessionRequest(
          didSessionHappen = false,
          didPersonAttend = false,
          howTheyTriedToContactThePerson = "Called on two separate occasions this afternoon and got no answer. Left voicemail to call back.",
          reasonsTheyDidNotAttend = "The person was unwell.",
        ),
      )

      referralHelper.assignCaseWorkers(
        referral,
        referralHelper.createCaseWorkers("CaseWorker One", "CaseWorker Two"),
      )

      val icsFeedback = createIcsFeedback(icsId, icsFeedbackRequest)

      appointmentHelper.updateAppointmentStatusHistory(icsId, AppointmentStatusHistoryType.DID_NOT_ATTEND)

      webTestClient.get()
        .uri("/bff/ics-feedback/${icsFeedback.id}")
        .headers(setAuthorisation())
        .exchange()
        .expectStatus().isOk
        .expectBody<AppointmentIcsFeedbackResponse>()
        .consumeWith { result ->
          val body = result.responseBody!!
          assertThat(body.id).isEqualTo(icsFeedback.id)
          assertThat(body.appointmentIcsId).isEqualTo(icsId)
          assertThat(body.recordSessionDidSessionHappen).isFalse()
          assertThat(body.recordSessionDidPersonAttend).isFalse()
          assertThat(body.recordSessionNotHappenReason).isNull()
          assertThat(body.recordSessionNotHappenReasonDetails).isNull()
          assertThat(body.recordSessionHowTheyTriedToContactThePerson).isEqualTo("Called on two separate occasions this afternoon and got no answer. Left voicemail to call back.")
          assertThat(body.recordSessionReasonsTheyDidNotAttend).isEqualTo("The person was unwell.")
          assertThat(body.sessionFeedbackAppointmentDetails?.currentCaseworkers).isEqualTo(
            listOf(
              CaseWorkerSummaryDto(fullName = "CaseWorker One", emailAddress = "test-user"),
              CaseWorkerSummaryDto(fullName = "CaseWorker Two", emailAddress = "test-user"),
            ),
          )
          assertThat(body.sessionFeedbackAppointmentDetails?.feedbackSubmittedBy).isEqualTo(
            CaseWorkerSummaryDto(fullName = "fullname", emailAddress = "test-user"),
          )
          assertThat(body.sessionFeedbackAppointmentDetails?.startDateTime).isEqualTo("2026-04-09T10:00:00")
          assertThat(body.sessionFeedbackAppointmentDetails?.appointmentDeliveryDetails?.method).isEqualTo(AppointmentDeliveryMethod.PHONE_CALL)
          assertThat(body.sessionFeedbackAppointmentDetails?.appointmentDeliveryDetails?.methodDetails).isEqualTo("Not feeling well enough to attend in person")
          assertThat(body.sessionFeedbackAppointmentDetails?.sessionCommunications).isEqualTo(listOf("Phone call"))
          assertThat(body.sessionFeedbackAppointmentDetails?.personFirstName).isEqualTo("Alex")
        }
    }

    @Test
    fun `should return ICS feedback with session details for COMPLETED appointment`() {
      val icsId = createIcsAppointmentId()
      whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)

      val completedIcsFeedback = appointmentHelper.buildIcsFeedbackRequest(
        didSessionHappen = true,
        howSessionTookPlace = SessionMethodRequest(type = SessionMethodType.PHONE, additionalDetails = "Client preferred phone"),
        wasPersonLate = true,
        lateReason = "Car trouble",
        duration = SessionDurationRequest(hours = 1, minutes = 45),
        whatHappened = "Reviewed progress on employment goals",
        behaviour = "Engaged and motivated",
        strengthsIdentified = "Excellent communication skills",
        issuesConcernsIdentified = "Risk of housing loss",
        notifyProbationPractitioner = true,
        newlyIdentifiedAdditionalSupportNeeds = "Requires large-print materials and interpreter",
        plannedForNextSession = "Review housing options",
        actionsBeforeNextSession = "Contact housing officer",
      )

      referralHelper.assignCaseWorkers(referral, referralHelper.createCaseWorkers("CaseWorker One"))

      val icsFeedback = createIcsFeedback(icsId, completedIcsFeedback)

      appointmentHelper.updateAppointmentStatusHistory(icsId, AppointmentStatusHistoryType.COMPLETED)

      webTestClient.get()
        .uri("/bff/ics-feedback/${icsFeedback.id}")
        .headers(setAuthorisation())
        .exchange()
        .expectStatus().isOk
        .expectBody<AppointmentIcsFeedbackResponse>()
        .consumeWith { result ->
          val body = result.responseBody!!
          assertThat(body.id).isEqualTo(icsFeedback.id)
          assertThat(body.appointmentIcsId).isEqualTo(icsId)
          assertThat(body.recordSessionHowSessionTookPlace).isEqualTo("Phone call")
          assertThat(body.recordSessionNotInPersonReason).isEqualTo("Client preferred phone")
          assertThat(body.sessionDetailsWasPersonLate).isTrue()
          assertThat(body.sessionDetailsLateReason).isEqualTo("Car trouble")
          assertThat(body.sessionDetailsDuration).isEqualTo("1 hour and 45 minutes")
          assertThat(body.sessionFeedbackWhatHappened).isEqualTo("Reviewed progress on employment goals")
          assertThat(body.sessionFeedbackBehaviour).isEqualTo("Engaged and motivated")
          assertThat(body.sessionFeedbackStrengthsIdentified).isEqualTo("Excellent communication skills")
          assertThat(body.issuesOrConcernsIdentified).isEqualTo("Risk of housing loss")
          assertThat(body.issuesOrConcernsNotifyProbationPractitioner).isTrue()
          assertThat(body.additionalSupportNeeds).isEqualTo("Requires large-print materials and interpreter")
          assertThat(body.nextStepsPlannedForNextSession).isEqualTo("Review housing options")
          assertThat(body.nextStepsActionsBeforeNextSession).isEqualTo("Contact housing officer")
        }
    }
  }

  @Nested
  @DisplayName("GET /bff/ics-feedback/{caseReference}/ics/{icsId}/how-session-took-place")
  inner class GetHowSessionTookPlaceEndpoint {
    private fun path(
      caseReference: String = referralCaseReference,
      icsId: String = UUID.randomUUID().toString(),
    ) = "/bff/ics-feedback/$caseReference/ics/$icsId/how-session-took-place"

    @Test
    fun `should return 401 unauthorized when no token provided`() {
      assertUnauthorized(GET, path())
    }

    @Test
    fun `should return 403 forbidden when no roles provided`() {
      assertForbiddenNoRole(GET, path())
    }

    @Test
    fun `should return 403 forbidden when wrong role provided`() {
      assertForbiddenWrongRole(GET, path())
    }

    @Test
    fun `should return 400 when appointment ID is invalid`() {
      assertBadRequest(GET, path(icsId = "invalid"))
    }

    @Test
    fun `should return 404 when referral does not exist`() {
      assertNotFound(GET, path(caseReference = UUID.randomUUID().toString(), icsId = createIcsAppointmentId().toString()))
    }

    @Test
    fun `should return 404 when ICS appointment does not exist`() {
      assertNotFound(GET, path())
    }

    @Test
    fun `should return 404 when ICS appointment belongs to a different referral`() {
      val icsId = createIcsAppointmentId()
      val otherPerson = referralHelper.createPerson(firstName = "Sam", lastName = "Jones", identifier = "X654322")
      val otherReferral = referralHelper.createReferral(otherPerson, referenceNumber = "AB1235CD", submittedBy = testUser)

      assertNotFound(GET, path(caseReference = otherReferral.referenceNumber!!, icsId = icsId.toString()))
    }

    @Test
    fun `should return appointment type and sorted probation offices`() {
      val icsId = createIcsAppointmentId()

      val body = webTestClient.get()
        .uri(path(icsId = icsId.toString()))
        .headers(setAuthorisation())
        .exchange()
        .expectStatus().isOk
        .expectBody<IcsFeedbackHowSessionTookPlaceBffDto>()
        .returnResult().responseBody!!

      assertThat(body.appointmentType).isEqualTo(AppointmentType.ICS)
      assertThat(body.probationOffices).hasSize(130)
      assertThat(body.probationOffices.map { it.name }).isEqualTo(body.probationOffices.map { it.name }.sorted())
      assertThat(body.probationOffices).contains(
        ProbationOffice(
          probationOfficeId = 5,
          name = "Leicestershire: Coalville Probation Office",
          address = "Probation Office, 27 London Road, Coalville, Leicestershire, LE67 3JB",
          probationRegionId = "F",
          govUkUrl = "https://www.gov.uk/guidance/leicestershire-coalville-probation-office",
          deliusCRSLocationId = "CRS0086",
        ),
      )
    }
  }

  @Nested
  @DisplayName("GET /bff/ics-feedback/{caseReference}/identified-additional-support-needs")
  inner class GetIdentifiedAdditionalSupportNeedsEndpoint {

    @Test
    fun `should return 401 unauthorized when no token provided`() {
      assertUnauthorized(GET, "/bff/ics-feedback/${referral.referenceNumber}/identified-additional-support-needs")
    }

    @Test
    fun `should return 403 forbidden when no roles provided`() {
      assertForbiddenNoRole(GET, "/bff/ics-feedback/${referral.referenceNumber}/identified-additional-support-needs")
    }

    @Test
    fun `should return 403 forbidden when wrong role provided`() {
      assertForbiddenWrongRole(GET, "/bff/ics-feedback/${referral.referenceNumber}/identified-additional-support-needs")
    }

    @Test
    fun `should return 404 when referral case reference is not found`() {
      assertNotFound(GET, "/bff/ics-feedback/${UUID.randomUUID()}/identified-additional-support-needs")
    }

    @Test
    fun `should return 200 with correct referral support needs details`() {
      val person = referralHelper.createPerson(identifier = CRN)
      person.additionalDetails = PersonAdditionalDetailsFactory()
        .withPerson(person)
        .withEthnicity("White")
        .withNeurodiverseConditions("None")
        .withReligionOrBelief("Christianity")
        .withAddress("1, Test Street, Testville, TE1 1ST")
        .withPhoneNumber("01234567890")
        .withEmailAddress("john.smith@example.com")
        .create()
      personRepository.save(person)
      val referral = referralHelper.createDraftReferral(person, createdBy = testUser.id)

      val supportNeeds = PersonAdditionalSupportNeedsFactory()
        .withReferral(referral)
        .withPerson(person)
        .withCreatedBy(testUser.id)
        .withAdditionalSupportNeeded(true)
        .withCaringResponsibilitiesDetails("Lorem ipsum dolor sit amet")
        .withMentalEmotionalHealthDetails("Lorem ipsum dolor sit amet")
        .withInterpreterNeeded(true)
        .withInterpreterLanguage("Spanish")
        .create()
      personAdditionalSupportNeedsRepository.save(supportNeeds)

      webTestClient.get()
        .uri("/bff/ics-feedback/${referral.referenceNumber}/identified-additional-support-needs")
        .headers(setAuthorisation())
        .exchange()
        .expectStatus()
        .isOk
        .expectBody<IcsFeedbackIdentifiedAdditionalSupportNeedsBffResponseDto>()
        .consumeWith { result ->
          val body = result.responseBody!!
          assertThat(body.referralFirstName).isEqualTo("John")
          assertThat(body.referralSupportNeeds.size).isEqualTo(2)
          assertThat(body.referralSupportNeeds).doesNotContainKey("physicalHealth")
          assertThat(body.referralSupportNeeds).doesNotContainKey("learningDisability")
          assertThat(body.referralSupportNeeds).doesNotContainKey("neurodiversity")
          assertThat(body.referralSupportNeeds).doesNotContainKey("locationTravel")
          assertThat(body.referralSupportNeeds).doesNotContainKey("employmentResponsibilities")
          assertThat(body.referralSupportNeeds).doesNotContainKey("diversity")
          assertThat(body.referralSupportNeeds).doesNotContainKey("anythingElse")
          assertThat(body.referralSupportNeeds).doesNotContainKey("interpreter")

          assertThat(body.referralSupportNeeds["caringResponsibilities"]).isEqualTo("Lorem ipsum dolor sit amet")
          assertThat(body.referralSupportNeeds["mentalEmotionalHealth"]).isEqualTo("Lorem ipsum dolor sit amet")
        }
    }
  }
}
