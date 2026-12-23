package uk.gov.justice.digital.hmpps.communitysupportapi.controller

import com.github.tomakehurst.wiremock.client.WireMock.aResponse
import com.github.tomakehurst.wiremock.client.WireMock.get
import com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo
import io.kotest.matchers.shouldBe
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.whenever
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpMethod
import org.springframework.http.HttpMethod.POST
import org.springframework.http.HttpMethod.PUT
import org.springframework.http.MediaType
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.test.web.reactive.server.expectBody
import org.springframework.test.web.reactive.server.expectBodyList
import uk.gov.justice.digital.hmpps.communitysupportapi.authorization.UserMapper
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.AppointmentIcsResponse
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.AppointmentTimeRequest
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.AppointmentTimeResponse
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.ChangeAppointmentDetails
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.CreateAppointmentReferenceDataBffDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.CreateAppointmentRequest
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.IcsAppointmentDetailsBffDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.IcsAppointmentHistoryItemDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.IcsFeedbackSessionDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.InPersonAppointment
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.ReferralAppointmentsBffResponseDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.SessionMethodRequest
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.SessionMethodType
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.VirtualAppointment
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.AppointmentDeliveryMethod
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.AppointmentType
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.ChangeRequesterType
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.Referral
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.ReferralUser
import uk.gov.justice.digital.hmpps.communitysupportapi.integration.AppointmentTestSupport
import uk.gov.justice.digital.hmpps.communitysupportapi.integration.IntegrationTestBase
import uk.gov.justice.digital.hmpps.communitysupportapi.integration.ReferralTestSupport
import uk.gov.justice.digital.hmpps.communitysupportapi.model.AppointmentStatusHistoryType
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.AppointmentDeliveryRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.AppointmentIcsRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.AppointmentRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.AppointmentStatusHistoryRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.PersonRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.ReferralRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.ReferralUserRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.testdata.ExternalApiResponse.prisonsJson
import uk.gov.justice.hmpps.kotlin.auth.HmppsAuthenticationHolder
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.UUID

class AppointmentControllerIntegrationTest : IntegrationTestBase() {

  @Autowired
  private lateinit var personRepository: PersonRepository

  @Autowired
  private lateinit var referralRepository: ReferralRepository

  @Autowired
  private lateinit var appointmentRepository: AppointmentRepository

  @Autowired
  private lateinit var appointmentStatusHistoryRepository: AppointmentStatusHistoryRepository

  @Autowired
  private lateinit var appointmentDeliveryRepository: AppointmentDeliveryRepository

  @Autowired
  private lateinit var appointmentIcsRepository: AppointmentIcsRepository

  @Autowired
  private lateinit var referralUserRepository: ReferralUserRepository

  @Autowired
  private lateinit var referralHelper: ReferralTestSupport

  @Autowired
  private lateinit var appointmentHelper: AppointmentTestSupport

  @MockitoBean
  private lateinit var userMapper: UserMapper

  @MockitoBean
  private lateinit var clock: Clock

  private lateinit var referral: Referral

  private lateinit var testUser: ReferralUser

  private lateinit var person: uk.gov.justice.digital.hmpps.communitysupportapi.entity.Person

  @BeforeEach
  fun setUpReferral() {
    testUser = referralHelper.ensureReferralUser()
    person = referralHelper.createPerson(firstName = "Alex", lastName = "Jones", identifier = "X654321")
    referral = referralHelper.createReferral(person, "AA1234DD", submittedBy = testUser)
  }

  @Nested
  @DisplayName("POST /referral/{caseIdentifier}/ics")
  inner class CreateIcsAppointmentEndpoint {

    @Test
    fun `should return 401 unauthorized when no token provided`() {
      assertUnauthorized(POST, "/referral/${referral.id}/ics")
    }

    @Test
    fun `should return 403 forbidden when no roles provided`() {
      assertForbiddenNoRole(POST, "/referral/${referral.id}/ics", buildRequest())
    }

    @Test
    fun `should return 403 forbidden when wrong role provided`() {
      assertForbiddenWrongRole(POST, "/referral/${referral.id}/ics", buildRequest())
    }

    @Test
    fun `should return 404 not found for unknown referral id`() {
      whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)
      assertNotFound(POST, "/referral/${UUID.randomUUID()}/ics", buildRequest())
    }

    @Test
    fun `should reject a prison method for a new ICS appointment`() {
      whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)
      val request = buildRequest().copy(
        sessionMethodRequest = SessionMethodRequest(type = SessionMethodType.IN_PERSON_PRISON, prisonCode = "MDI"),
      )

      webTestClient.post()
        .uri("/referral/${referral.id}/ics")
        .contentType(MediaType.APPLICATION_JSON)
        .headers(setAuthorisation())
        .bodyValue(request)
        .exchange()
        .expectStatus().isBadRequest
        .expectBody()
        .jsonPath("$.developerMessage")
        .isEqualTo("Session method IN_PERSON_PRISON is not allowed for appointment type ICS")
      assertThat(appointmentRepository.findAllByReferralId(referral.id).orEmpty()).isEmpty()
    }

    @Test
    fun `should return 201 created and persist appointment for a phone call`() {
      whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)

      val request = buildRequest(
        hour = 10,
        minute = 30,
        amPm = "am",
        type = SessionMethodType.PHONE,
        additionalDetails = "He is not feeling good, call on mobile",
        sessionCommunication = listOf("Phone call", "Text message"),
      )

      webTestClient.post()
        .uri("/referral/${referral.id}/ics")
        .contentType(MediaType.APPLICATION_JSON)
        .headers(setAuthorisation())
        .bodyValue(request)
        .exchange()
        .expectStatus()
        .isCreated
        .expectBody<AppointmentIcsResponse>()
        .consumeWith { result ->
          val body = result.responseBody!!
          assertThat(body.referralId).isEqualTo(referral.id)
          assertThat(body.appointmentType).isEqualTo(AppointmentType.ICS)
          assertThat(body.appointmentDate).isEqualTo(LocalDate.of(2026, 3, 27))
          assertThat(body.appointmentTime.hour).isEqualTo(10)
          assertThat(body.appointmentTime.minute).isEqualTo(30)
          assertThat(body.appointmentTime.amPm).isEqualTo("am")
          assertThat(body.sessionMethod).isInstanceOf(VirtualAppointment::class.java)
          with(body.sessionMethod as VirtualAppointment) {
            assertThat(type).isEqualTo("PHONE")
            assertThat(whyNotInPersonReason).isEqualTo("He is not feeling good, call on mobile")
          }
          assertThat(body.sessionCommunications).containsExactly("Phone call", "Text message")

          val ics = appointmentIcsRepository.findById(body.appointmentIcsId).orElseThrow()
          assertThat(ics.appointmentDateTime.hour).isEqualTo(10)
          assertThat(ics.appointmentDateTime.minute).isEqualTo(30)
          assertThat(ics.sessionCommunication).containsExactly("Phone call", "Text message")
        }
    }

    @Test
    fun `should return 201 created and correctly store video call delivery`() {
      whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)

      val request = buildRequest(type = SessionMethodType.VIDEO, additionalDetails = "Car broke down")

      webTestClient.post()
        .uri("/referral/${referral.id}/ics")
        .contentType(MediaType.APPLICATION_JSON)
        .headers(setAuthorisation())
        .bodyValue(request)
        .exchange()
        .expectStatus()
        .isCreated
        .expectBody<AppointmentIcsResponse>()
        .consumeWith { result ->
          val body = result.responseBody!!
          assertThat(body.sessionMethod).isInstanceOf(VirtualAppointment::class.java)
          with(body.sessionMethod as VirtualAppointment) {
            assertThat(type).isEqualTo("VIDEO")
            assertThat(whyNotInPersonReason).isEqualTo("Car broke down")
          }

          val ics = appointmentIcsRepository.findById(body.appointmentIcsId).orElseThrow()
          assertThat(ics.appointmentDelivery?.method).isEqualTo(AppointmentDeliveryMethod.VIDEO_CALL)
        }
    }

    @Test
    fun `should return 201 created with 1pm correctly converted to 13h00`() {
      whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)

      val request = buildRequest(hour = 1, minute = 0, amPm = "pm")

      webTestClient.post()
        .uri("/referral/${referral.id}/ics")
        .contentType(MediaType.APPLICATION_JSON)
        .headers(setAuthorisation())
        .bodyValue(request)
        .exchange()
        .expectStatus()
        .isCreated
        .expectBody<AppointmentIcsResponse>()
        .consumeWith { result ->
          val body = result.responseBody!!
          // Response should give back 1pm in 12-hour format
          assertThat(body.appointmentTime.hour).isEqualTo(1)
          assertThat(body.appointmentTime.amPm).isEqualTo("pm")

          // DB should store as 13:00
          val ics = appointmentIcsRepository.findById(body.appointmentIcsId).orElseThrow()
          assertThat(ics.appointmentDateTime.hour).isEqualTo(13)
        }
    }

    @Test
    fun `should return 201 created for in-person other location with address fields`() {
      whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)

      val request = CreateAppointmentRequest(
        date = LocalDate.of(2026, 3, 27),
        time = AppointmentTimeRequest(hour = 2, minute = 0, amPm = "pm"),
        sessionMethodRequest = SessionMethodRequest(
          type = SessionMethodType.IN_PERSON_OTHER_LOCATION,
          additionalDetails = "Side entrance",
          addressLine1 = "10 Downing Street",
          addressLine2 = null,
          townOrCity = "London",
          county = "Greater London",
          postcode = "SW1A 2AA",
        ),
        sessionCommunication = listOf("Email"),
      )

      webTestClient.post()
        .uri("/referral/${referral.id}/ics")
        .contentType(MediaType.APPLICATION_JSON)
        .headers(setAuthorisation())
        .bodyValue(request)
        .exchange()
        .expectStatus()
        .isCreated
        .expectBody<AppointmentIcsResponse>()
        .consumeWith { result ->
          val body = result.responseBody!!
          assertThat(body.sessionMethod).isInstanceOf(InPersonAppointment::class.java)
          with(body.sessionMethod as InPersonAppointment) {
            assertThat(type).isEqualTo("IN_PERSON_OTHER_LOCATION")
            assertThat(addressLine1).isEqualTo("10 Downing Street")
            assertThat(townOrCity).isEqualTo("London")
            assertThat(postcode).isEqualTo("SW1A 2AA")
          }
        }
    }
  }

  @Nested
  @DisplayName("POST /referral/{caseIdentifier}/appointment")
  inner class CreateAppointmentEndpoint {

    private fun buildTypedRequest(
      appointmentType: AppointmentType? = AppointmentType.CONTACT_SESSION,
      sessionMethodRequest: SessionMethodRequest = SessionMethodRequest(type = SessionMethodType.PHONE),
      sessionCommunication: List<String> = listOf("Text message"),
      meetAtTheGate: Boolean? = null,
    ) = CreateAppointmentRequest(
      appointmentType = appointmentType,
      date = LocalDate.of(2026, 3, 27),
      time = AppointmentTimeRequest(hour = 10, minute = 30, amPm = "am"),
      sessionMethodRequest = sessionMethodRequest,
      sessionCommunication = sessionCommunication,
      meetAtTheGate = meetAtTheGate,
    )

    private fun postAppointment(request: Any) = webTestClient.post()
      .uri("/referral/${referral.id}/appointment")
      .contentType(MediaType.APPLICATION_JSON)
      .headers(setAuthorisation())
      .bodyValue(request)
      .exchange()

    private fun stubPrisons() {
      wireMockServer.stubFor(
        get(urlEqualTo("/api/agencies/prisons"))
          .willReturn(
            aResponse()
              .withStatus(200)
              .withHeader("Content-Type", "application/json")
              .withBody(prisonsJson()),
          ),
      )
    }

    @Test
    fun `should return 401 unauthorized when no token provided`() {
      assertUnauthorized(POST, "/referral/${referral.id}/appointment")
    }

    @Test
    fun `should return 403 forbidden when no roles provided`() {
      assertForbiddenNoRole(POST, "/referral/${referral.id}/appointment", buildTypedRequest())
    }

    @Test
    fun `should return 403 forbidden when wrong role provided`() {
      assertForbiddenWrongRole(POST, "/referral/${referral.id}/appointment", buildTypedRequest())
    }

    @Test
    fun `should return 404 not found for unknown referral id`() {
      whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)
      assertNotFound(POST, "/referral/${UUID.randomUUID()}/appointment", buildTypedRequest())
    }

    @Test
    fun `should return 201 created and persist a contact session`() {
      whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)

      postAppointment(buildTypedRequest())
        .expectStatus()
        .isCreated
        .expectBody<AppointmentIcsResponse>()
        .consumeWith { result ->
          val body = result.responseBody!!
          assertThat(body.referralId).isEqualTo(referral.id)
          assertThat(body.appointmentType).isEqualTo(AppointmentType.CONTACT_SESSION)
          assertThat(body.appointmentStatus).isEqualTo(AppointmentStatusHistoryType.SCHEDULED)
          assertThat(body.appointmentTime.hour).isEqualTo(10)
          assertThat(body.sessionCommunications).containsExactly("Text message")
          assertThat(body.meetAtTheGate).isNull()

          val history = appointmentIcsRepository.findById(body.appointmentIcsId).orElseThrow()
          assertThat(history.appointmentDateTime).isEqualTo(LocalDateTime.of(2026, 3, 27, 10, 30))
          assertThat(appointmentRepository.findById(body.appointmentId).orElseThrow().type)
            .isEqualTo(AppointmentType.CONTACT_SESSION)
        }
    }

    @Test
    fun `should save and retrieve the selected prison for a pre-release session`() {
      whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)
      stubPrisons()

      val request = buildTypedRequest(
        appointmentType = AppointmentType.PRE_RELEASE_SESSION,
        sessionMethodRequest = SessionMethodRequest(
          type = SessionMethodType.IN_PERSON_PRISON,
          prisonCode = "MDI",
          additionalDetails = "Not the prison name",
          addressLine1 = "Not a prison address",
        ),
        sessionCommunication = emptyList(),
      )
      val created = postAppointment(request)
        .expectStatus()
        .isCreated
        .expectBody<AppointmentIcsResponse>()
        .returnResult().responseBody!!

      with(created.sessionMethod as InPersonAppointment) {
        assertThat(type).isEqualTo("IN_PERSON_PRISON")
        assertThat(prisonCode).isEqualTo("MDI")
        assertThat(prisonName).isEqualTo("Moorland (HMP & YOI)")
        assertThat(addressLine1).isNull()
      }
      assertThat(created.sessionCommunications).isEmpty()

      val history = appointmentIcsRepository.findById(created.appointmentIcsId).orElseThrow()
      assertThat(history.appointmentDelivery?.method).isEqualTo(AppointmentDeliveryMethod.IN_PERSON_PRISON)
      assertThat(history.appointmentDelivery?.prisonCode).isEqualTo("MDI")
      assertThat(history.appointmentDelivery?.methodDetails).isEqualTo("Moorland (HMP & YOI)")

      webTestClient.get()
        .uri("/bff/referral/${referral.id}/ics/${created.appointmentIcsId}")
        .headers(setAuthorisation())
        .exchange()
        .expectStatus().isOk
        .expectBody<AppointmentIcsResponse>()
        .consumeWith { result ->
          with(result.responseBody!!.sessionMethod as InPersonAppointment) {
            assertThat(prisonCode).isEqualTo("MDI")
            assertThat(prisonName).isEqualTo("Moorland (HMP & YOI)")
          }
        }
    }

    @Test
    fun `should reject a missing prison code without creating an appointment`() {
      whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)

      for (code in listOf(null, "", "   ")) {
        postAppointment(
          buildTypedRequest(
            appointmentType = AppointmentType.PRE_RELEASE_SESSION,
            sessionMethodRequest = SessionMethodRequest(type = SessionMethodType.IN_PERSON_PRISON, prisonCode = code),
          ),
        )
          .expectStatus().isBadRequest
          .expectBody()
          .jsonPath("$.developerMessage").isEqualTo("prisonCode is required for IN_PERSON_PRISON")
      }
      assertThat(appointmentRepository.findAllByReferralId(referral.id).orEmpty()).isEmpty()
    }

    @Test
    fun `should reject unknown and inactive prisons without creating an appointment`() {
      whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)
      stubPrisons()

      for (code in listOf("UNKNOWN", "ZZGHI")) {
        postAppointment(
          buildTypedRequest(
            appointmentType = AppointmentType.PRE_RELEASE_SESSION,
            sessionMethodRequest = SessionMethodRequest(type = SessionMethodType.IN_PERSON_PRISON, prisonCode = code),
          ),
        )
          .expectStatus().isBadRequest
          .expectBody()
          .jsonPath("$.developerMessage").isEqualTo("Prison $code is not an active prison")
      }
      assertThat(appointmentRepository.findAllByReferralId(referral.id).orEmpty()).isEmpty()
    }

    @Test
    fun `should reject a prison method for a contact session`() {
      whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)

      postAppointment(
        buildTypedRequest(
          sessionMethodRequest = SessionMethodRequest(type = SessionMethodType.IN_PERSON_PRISON, prisonCode = "MDI"),
        ),
      )
        .expectStatus().isBadRequest
        .expectBody()
        .jsonPath("$.developerMessage")
        .isEqualTo("Session method IN_PERSON_PRISON is not allowed for appointment type CONTACT_SESSION")
      assertThat(appointmentRepository.findAllByReferralId(referral.id).orEmpty()).isEmpty()
    }

    @Test
    fun `should save pre-release phone and video reasons without session communication`() {
      whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)

      for (method in listOf(SessionMethodType.PHONE, SessionMethodType.VIDEO)) {
        val request = buildTypedRequest(
          appointmentType = AppointmentType.PRE_RELEASE_SESSION,
          sessionMethodRequest = SessionMethodRequest(type = method, additionalDetails = "Unable to meet in person"),
          sessionCommunication = emptyList(),
        )
        postAppointment(request)
          .expectStatus().isCreated
          .expectBody<AppointmentIcsResponse>()
          .consumeWith { result ->
            val body = result.responseBody!!
            with(body.sessionMethod as VirtualAppointment) {
              assertThat(type).isEqualTo(method.name)
              assertThat(whyNotInPersonReason).isEqualTo("Unable to meet in person")
            }
            assertThat(body.sessionCommunications).isEmpty()
          }
      }
    }

    @Test
    fun `should return 201 created for a post-release meet at the gate session`() {
      whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)

      val request = buildTypedRequest(
        appointmentType = AppointmentType.POST_RELEASE_SESSION,
        sessionMethodRequest = SessionMethodRequest(
          type = SessionMethodType.IN_PERSON_OTHER_LOCATION,
          addressLine1 = "HMP Leeds",
          townOrCity = "Leeds",
          postcode = "LS12 2TJ",
        ),
        meetAtTheGate = true,
      )

      postAppointment(request)
        .expectStatus()
        .isCreated
        .expectBody<AppointmentIcsResponse>()
        .consumeWith { result ->
          val body = result.responseBody!!
          assertThat(body.appointmentType).isEqualTo(AppointmentType.POST_RELEASE_SESSION)
          assertThat(body.meetAtTheGate).isTrue()
          with(body.sessionMethod as InPersonAppointment) {
            assertThat(type).isEqualTo("IN_PERSON_OTHER_LOCATION")
            assertThat(addressLine1).isEqualTo("HMP Leeds")
          }
        }
    }

    @Test
    fun `should return 201 created for an in-person handover session without location or session communication`() {
      whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)

      val request = buildTypedRequest(
        appointmentType = AppointmentType.HANDOVER_SESSION,
        sessionMethodRequest = SessionMethodRequest(type = SessionMethodType.IN_PERSON),
        sessionCommunication = emptyList(),
      )

      postAppointment(request)
        .expectStatus()
        .isCreated
        .expectBody<AppointmentIcsResponse>()
        .consumeWith { result ->
          val body = result.responseBody!!
          assertThat(body.appointmentType).isEqualTo(AppointmentType.HANDOVER_SESSION)
          assertThat(body.sessionMethod).isInstanceOf(InPersonAppointment::class.java)
          assertThat(body.sessionMethod.type).isEqualTo("IN_PERSON")
          assertThat(body.sessionCommunications).isEmpty()

          val history = appointmentIcsRepository.findById(body.appointmentIcsId).orElseThrow()
          assertThat(history.appointmentDelivery?.method).isEqualTo(AppointmentDeliveryMethod.IN_PERSON)
        }
    }

    @Test
    fun `should return 400 when appointment type is missing`() {
      whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)

      postAppointment(buildTypedRequest(appointmentType = null))
        .expectStatus()
        .isBadRequest
        .expectBody()
        .jsonPath("$.developerMessage").isEqualTo("appointmentType is required")
    }

    @Test
    fun `should return 400 when appointment type is not recognised`() {
      whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)

      val request = mapOf(
        "appointmentType" to "UNKNOWN_SESSION",
        "date" to "2026-03-27",
        "time" to mapOf("hour" to 10, "minute" to 0, "amPm" to "am"),
        "sessionMethodRequest" to mapOf("type" to "PHONE"),
      )

      postAppointment(request)
        .expectStatus()
        .isBadRequest
    }

    @Test
    fun `should return 400 when session method is not allowed for the appointment type`() {
      whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)

      val request = buildTypedRequest(
        appointmentType = AppointmentType.PRE_RELEASE_SESSION,
        sessionMethodRequest = SessionMethodRequest(type = SessionMethodType.IN_PERSON_PROBATION_OFFICE),
      )

      postAppointment(request)
        .expectStatus()
        .isBadRequest
        .expectBody()
        .jsonPath("$.developerMessage")
        .isEqualTo("Session method IN_PERSON_PROBATION_OFFICE is not allowed for appointment type PRE_RELEASE_SESSION")

      assertThat(appointmentRepository.findAllByReferralId(referral.id).orEmpty()).isEmpty()
    }

    @Test
    fun `should return 400 when post-release session is missing meet at the gate`() {
      whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)

      postAppointment(buildTypedRequest(appointmentType = AppointmentType.POST_RELEASE_SESSION))
        .expectStatus()
        .isBadRequest
        .expectBody()
        .jsonPath("$.developerMessage").isEqualTo("meetAtTheGate is required for appointment type POST_RELEASE_SESSION")
    }
  }

  @Nested
  @DisplayName("PUT /referral/{caseIdentifier}/ics")
  inner class ChangeIcsAppointmentEndpoint {

    @Test
    fun `should return 401 unauthorized when no token provided`() {
      assertUnauthorized(POST, "/referral/${referral.id}/ics")
    }

    @Test
    fun `should return 403 forbidden when no roles provided`() {
      assertForbiddenNoRole(POST, "/referral/${referral.id}/ics", buildRequest())
    }

    @Test
    fun `should return 403 forbidden when wrong role provided`() {
      assertForbiddenWrongRole(POST, "/referral/${referral.id}/ics", buildRequest())
    }

    @Test
    fun `should return 404 not found for unknown referral id`() {
      whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)
      assertNotFound(PUT, "/referral/${UUID.randomUUID()}/ics", buildRequest())
    }

    @Test
    fun `should reject a prison method without changing an ICS appointment`() {
      whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)
      val appointment = appointmentHelper.createAppointment(referral)
      val delivery = appointmentHelper.createAppointmentDelivery()
      val status = appointmentHelper.createAppointmentStatusHistory(appointment)
      val history = appointmentHelper.createAppointmentIcs(
        appointment = appointment,
        delivery = delivery,
        user = testUser,
        communications = listOf("Email"),
      )
      val request = buildRequest().copy(
        sessionMethodRequest = SessionMethodRequest(type = SessionMethodType.IN_PERSON_PRISON, prisonCode = "MDI"),
      )

      webTestClient.put()
        .uri("/referral/${referral.id}/ics")
        .contentType(MediaType.APPLICATION_JSON)
        .headers(setAuthorisation())
        .bodyValue(request)
        .exchange()
        .expectStatus().isBadRequest
        .expectBody()
        .jsonPath("$.userMessage")
        .isEqualTo("Validation failure: validIcsChangeSessionMethod: Session method IN_PERSON_PRISON is not allowed for appointment type ICS")

      assertThat(appointmentRepository.findAllByReferralId(referral.id).orEmpty()).hasSize(1)
      assertThat(appointmentStatusHistoryRepository.findTopByAppointmentIdOrderByCreatedAtDesc(appointment.id)?.status)
        .isEqualTo(status.status)
      assertThat(appointmentIcsRepository.findById(history.id).orElseThrow().changeReason).isNull()
    }

    @Test
    fun `should return 201 changed and persist appointment for an existing appointment`() {
      whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)

      val referral = referralRepository.findById(referral.id).orElseThrow()
      val appointment = appointmentHelper.createAppointment(referral)
      val now = LocalDateTime.now()
      val appointmentDateTime = now.plusDays(1)
      val delivery = appointmentHelper.createAppointmentDelivery(
        AppointmentDeliveryMethod.VIDEO_CALL,
        "Zoom link",
      )
      val appointmentStatusHistory = appointmentHelper.createAppointmentStatusHistory(appointment)

      val savedIcs = appointmentHelper.createAppointmentIcs(
        appointment,
        delivery,
        testUser,
        appointmentDateTime,
        appointmentStatusHistory.createdAt,
        listOf("Email", "Phone call"),
      )

      // Create the reschedule appointment
      val rescheduleDate = appointmentDateTime.plusDays(5).toLocalDate()
      val rescheduleHourIn12 = if (appointmentDateTime.hour > 12) appointmentDateTime.hour - 12 else appointmentDateTime.hour
      val request = buildRequest(
        date = rescheduleDate,
        hour = rescheduleHourIn12,
        minute = appointmentDateTime.minute,
        amPm = if (appointmentDateTime.hour >= 12) "pm" else "am",
        type = SessionMethodType.PHONE,
        additionalDetails = "He is not feeling good, call on mobile",
        sessionCommunication = listOf("Phone call", "Text message"),
        changeAppointmentDetails = ChangeAppointmentDetails(
          changeRequestedBy = ChangeRequesterType.REFERRAL_USER,
          reasonForChange = "Feeling unwell and not abe to attend the appointment",
        ),
      )

      webTestClient.put()
        .uri("/referral/${referral.id}/ics")
        .contentType(MediaType.APPLICATION_JSON)
        .headers(setAuthorisation())
        .bodyValue(request)
        .exchange()
        .expectStatus()
        .isCreated
        .expectBody<AppointmentIcsResponse>()
        .consumeWith { result ->
          val body = result.responseBody!!
          assertThat(body.referralId).isEqualTo(referral.id)
          assertThat(body.appointmentType).isEqualTo(AppointmentType.ICS)
          assertThat(body.appointmentDate).isEqualTo(rescheduleDate)
          assertThat(body.appointmentTime.hour).isEqualTo(rescheduleHourIn12)
          assertThat(body.appointmentTime.minute).isEqualTo(appointmentDateTime.minute)
          assertThat(body.appointmentTime.amPm).isEqualTo(if (appointmentDateTime.hour >= 12) "pm" else "am")
          assertThat(body.sessionMethod).isInstanceOf(VirtualAppointment::class.java)
          with(body.sessionMethod as VirtualAppointment) {
            assertThat(type).isEqualTo("PHONE")
            assertThat(whyNotInPersonReason).isEqualTo("He is not feeling good, call on mobile")
          }
          assertThat(body.sessionCommunications).containsExactly("Phone call", "Text message")
          assertThat(body.appointmentStatus).isEqualTo(AppointmentStatusHistoryType.SCHEDULED)

          val ics = appointmentIcsRepository.findById(body.appointmentIcsId).orElseThrow()
          assertThat(ics.appointmentDateTime.toLocalDate()).isEqualTo(rescheduleDate)
          assertThat(ics.appointmentDateTime.hour).isEqualTo(appointmentDateTime.hour)
          assertThat(ics.appointmentDateTime.minute).isEqualTo(appointmentDateTime.minute)
          assertThat(ics.sessionCommunication).containsExactly("Phone call", "Text message")
          assertThat(ics.changeRequestedBy).isNull()
          assertThat(ics.changeReason).isNull()

          // Status of previous appointment updated
          val previousAppointmentStatusHistory =
            appointmentStatusHistoryRepository.findTopByAppointmentIdOrderByCreatedAtDesc(savedIcs.appointment.id)
          assertThat(previousAppointmentStatusHistory?.appointment?.id).isEqualTo(savedIcs.appointment.id)
          assertThat(previousAppointmentStatusHistory?.status).isEqualTo(AppointmentStatusHistoryType.CHANGED)

          // Previous ICS record contains the reason for change fields
          val previousIcs = appointmentIcsRepository.findById(savedIcs.id).orElseThrow()
          assertThat(previousIcs.appointmentDateTime.toLocalDate()).isEqualTo(savedIcs.appointmentDateTime.toLocalDate())
          assertThat(previousIcs.appointmentDateTime.hour).isEqualTo(savedIcs.appointmentDateTime.hour)
          assertThat(previousIcs.appointmentDateTime.minute).isEqualTo(savedIcs.appointmentDateTime.minute)
          assertThat(previousIcs.sessionCommunication).containsExactly("Email", "Phone call")
          assertThat(previousIcs.changeRequestedBy).isEqualTo(ChangeRequesterType.REFERRAL_USER)
          assertThat(previousIcs.changeReason).isEqualTo("Feeling unwell and not abe to attend the appointment")
        }
    }
  }

  @Nested
  @DisplayName("GET /bff/referral/{caseReference}/create-an-appointment/appointment-type")
  inner class GetCreateAppointmentDataEndpoint {

    @Test
    fun `should return 401 unauthorized when no token provided`() {
      assertUnauthorized(HttpMethod.GET, "/bff/referral/${referral.referenceNumber}/create-an-appointment/appointment-type")
    }

    @Test
    fun `should return 403 forbidden when no roles provided`() {
      assertForbiddenNoRole(HttpMethod.GET, "/bff/referral/${referral.referenceNumber}/create-an-appointment/appointment-type")
    }

    @Test
    fun `should return 403 forbidden when wrong role provided`() {
      assertForbiddenWrongRole(HttpMethod.GET, "/bff/referral/${referral.referenceNumber}/create-an-appointment/appointment-type")
    }

    @Test
    fun `should return 404 when referral is not found`() {
      assertNotFound(HttpMethod.GET, "/bff/referral/ZZ9999ZZ/create-an-appointment/appointment-type")
    }

    @Test
    fun `should return non-ICS appointment types and probation office locations`() {
      webTestClient.get()
        .uri("/bff/referral/${referral.referenceNumber}/create-an-appointment/appointment-type")
        .headers(setAuthorisation())
        .exchange()
        .expectStatus()
        .isOk
        .expectBody<CreateAppointmentReferenceDataBffDto>()
        .consumeWith { result ->
          val body = result.responseBody!!

          assertThat(body.appointmentTypes.map { it.name }).containsExactly(
            "Contact session",
            "Initial contact session",
            "Handover session",
            "Post-release session",
            "Pre-release session",
          )
          assertThat(body.appointmentTypes.map { it.value }).containsExactly(
            "contact",
            "ics",
            "handover",
            "post-release",
            "pre-release",
          )

          assertThat(body.probationOfficeLocations).isNotEmpty
          assertThat(body.probationOfficeLocations.map { it.name })
            .isEqualTo(body.probationOfficeLocations.map { it.name }.sorted())
        }
    }
  }

  @Nested
  @DisplayName("GET /bff/referral/{caseReference}/ics")
  inner class GetIcsAppointmentsEndpoint {

    @Test
    fun `should return 401 unauthorized when no token provided`() {
      assertUnauthorized(HttpMethod.GET, "/bff/referral/${referral.referenceNumber}/ics")
    }

    @Test
    fun `should return 403 forbidden when no roles provided`() {
      assertForbiddenNoRole(HttpMethod.GET, "/bff/referral/${referral.referenceNumber}/ics")
    }

    @Test
    fun `should return 403 forbidden when wrong role provided`() {
      assertForbiddenWrongRole(HttpMethod.GET, "/bff/referral/${referral.referenceNumber}/ics")
    }

    @Test
    fun `should return 404 not found for unknown referral case reference`() {
      assertNotFound(HttpMethod.GET, "/bff/referral/ZZ9999ZZ/ics")
    }

    @Test
    fun `should return 200 with empty list when no appointments exist`() {
      webTestClient.get()
        .uri("/bff/referral/${referral.referenceNumber}/ics")
        .headers(setAuthorisation())
        .exchange()
        .expectStatus()
        .isOk
        .expectBodyList<AppointmentIcsResponse>()
        .hasSize(0)
    }

    @Test
    fun `should return 200 with all ics appointments for the referral`() {
      val referral = referralRepository.findById(referral.id).orElseThrow()

      val firstDelivery = appointmentHelper.createAppointmentDelivery(AppointmentDeliveryMethod.PHONE_CALL)
      val secondDelivery = appointmentHelper.createAppointmentDelivery(AppointmentDeliveryMethod.VIDEO_CALL)

      val firstAppointment = appointmentHelper.createAppointment(referral)
      val secondAppointment = appointmentHelper.createAppointment(referral)

      val firstAppointmentDateTime = LocalDateTime.of(2026, 3, 27, 10, 0)
      val firstCreatedAt = firstAppointmentDateTime.minusDays(1)

      val secondAppointmentDateTime = LocalDateTime.of(2026, 4, 5, 14, 30)
      val secondCreatedAt = secondAppointmentDateTime.minusDays(1)

      appointmentHelper.createAppointmentStatusHistory(firstAppointment, createdAt = firstCreatedAt)
      appointmentHelper.createAppointmentStatusHistory(secondAppointment, createdAt = secondCreatedAt)

      appointmentHelper.createAppointmentIcs(
        firstAppointment,
        firstDelivery,
        testUser,
        firstAppointmentDateTime,
        firstCreatedAt,
        listOf("Phone call"),
      )
      appointmentHelper.createAppointmentIcs(
        secondAppointment,
        secondDelivery,
        testUser,
        secondAppointmentDateTime,
        secondCreatedAt,
        listOf("Email", "Text message"),
      )

      val result = webTestClient.get()
        .uri("/bff/referral/${referral.referenceNumber}/ics")
        .headers(setAuthorisation())
        .exchange()
        .expectStatus()
        .isOk
        .expectBodyList<AppointmentIcsResponse>()
        .hasSize(2)
        .returnResult()

      val items = result.responseBody!!.sortedBy { it.appointmentDate }

      val first = items[0]
      assertThat(first.referralId).isEqualTo(referral.id)
      assertThat(first.appointmentDate).isEqualTo(LocalDate.of(2026, 3, 27))
      assertThat(first.appointmentTime.hour).isEqualTo(10)
      assertThat(first.appointmentTime.amPm).isEqualTo("am")
      assertThat(first.sessionMethod).isInstanceOf(VirtualAppointment::class.java)
      assertThat(first.sessionMethod.type).isEqualTo("PHONE")
      assertThat(first.sessionCommunications).containsExactly("Phone call")
      assertThat(first.referralFirstName).isEqualTo("Alex")
      assertThat(first.referralLastName).isEqualTo("Jones")

      val second = items[1]
      assertThat(second.appointmentDate).isEqualTo(LocalDate.of(2026, 4, 5))
      assertThat(second.appointmentTime.hour).isEqualTo(2)
      assertThat(second.appointmentTime.amPm).isEqualTo("pm")
      assertThat(second.sessionMethod).isInstanceOf(VirtualAppointment::class.java)
      assertThat(second.sessionMethod.type).isEqualTo("VIDEO")
      assertThat(second.sessionCommunications).containsExactly("Email", "Text message")
      assertThat(second.referralFirstName).isEqualTo("Alex")
      assertThat(second.referralLastName).isEqualTo("Jones")
    }

    @Test
    fun `should not return appointments from a different referral`() {
      val firstReferral = referralRepository.findById(referral.id).orElseThrow()
      val person = referralHelper.createPerson(identifier = "Y888888")

      val secondReferral = referralHelper.createReferral(person, submittedBy = testUser)

      val firstAppointment = appointmentHelper.createAppointment(firstReferral)
      val secondAppointment = appointmentHelper.createAppointment(secondReferral)

      val firstAppointmentDateTime = LocalDateTime.of(2026, 3, 27, 10, 0)
      val firstCreatedAt = firstAppointmentDateTime.minusDays(1)

      val secondAppointmentDateTime = LocalDateTime.of(2026, 3, 28, 9, 0)
      val secondCreatedAt = secondAppointmentDateTime.minusDays(1)

      val delivery = appointmentHelper.createAppointmentDelivery()

      appointmentHelper.createAppointmentIcs(
        firstAppointment,
        delivery,
        testUser,
        firstAppointmentDateTime,
        firstCreatedAt,
        listOf("Phone call"),
      )
      appointmentHelper.createAppointmentIcs(
        secondAppointment,
        delivery,
        testUser,
        secondAppointmentDateTime,
        secondCreatedAt,
        listOf("Email", "Text message"),
      )

      appointmentHelper.createAppointmentStatusHistory(firstAppointment)
      appointmentHelper.createAppointmentStatusHistory(secondAppointment)

      val result = webTestClient.get()
        .uri("/bff/referral/${referral.referenceNumber}/ics")
        .headers(setAuthorisation())
        .exchange()
        .expectStatus()
        .isOk
        .expectBodyList<AppointmentIcsResponse>()
        .hasSize(1)
        .returnResult()

      assertThat(result.responseBody!!.first().referralId).isEqualTo(referral.id)
    }
  }

  @Nested
  @DisplayName("GET /bff/referral/{caseReference}/ics/{icsId}")
  inner class GetSingleIcsAppointmentEndpoint {

    @Test
    fun `should return 401 unauthorized when no token provided`() {
      assertUnauthorized(HttpMethod.GET, "/bff/referral/${referral.referenceNumber}/ics/${UUID.randomUUID()}")
    }

    @Test
    fun `should return 403 forbidden when no roles provided`() {
      assertForbiddenNoRole(HttpMethod.GET, "/bff/referral/${referral.referenceNumber}/ics/${UUID.randomUUID()}")
    }

    @Test
    fun `should return 403 forbidden when wrong role provided`() {
      assertForbiddenWrongRole(HttpMethod.GET, "/bff/referral/${referral.referenceNumber}/ics/${UUID.randomUUID()}")
    }

    @Test
    fun `should return 404 not found for unknown ics id`() {
      assertNotFound(HttpMethod.GET, "/bff/referral/${referral.referenceNumber}/appointment/ics/${UUID.randomUUID()}")
    }

    @Test
    fun `should return 200 with correct appointment details`() {
      val referral = referralRepository.findById(referral.id).orElseThrow()
      val appointment = appointmentHelper.createAppointment(referral)
      val appointmentDateTime = LocalDateTime.of(2026, 3, 27, 15, 0)
      val createdAt = appointmentDateTime.minusDays(1)
      val delivery = appointmentHelper.createAppointmentDelivery(
        AppointmentDeliveryMethod.VIDEO_CALL,
        "Zoom link",
      )
      val savedIcs = appointmentHelper.createAppointmentIcs(
        appointment,
        delivery,
        testUser,
        appointmentDateTime,
        createdAt,
        listOf("Email", "Phone call"),
      )
      appointmentHelper.createAppointmentStatusHistory(appointment)

      webTestClient.get()
        .uri("/bff/referral/${referral.referenceNumber}/ics/${savedIcs.id}")
        .headers(setAuthorisation())
        .exchange()
        .expectStatus()
        .isOk
        .expectBody<AppointmentIcsResponse>()
        .consumeWith { result ->
          val body = result.responseBody!!
          body.appointmentIcsId shouldBe savedIcs.id
          body.referralId shouldBe referral.id
          body.appointmentType shouldBe AppointmentType.ICS
          body.appointmentDate shouldBe LocalDate.of(2026, 3, 27)
          body.appointmentTime.hour shouldBe 3
          body.appointmentTime.amPm shouldBe "pm"
          body.appointmentTime.minute shouldBe 0
          assertThat(body.sessionMethod).isInstanceOf(VirtualAppointment::class.java)
          with(body.sessionMethod as VirtualAppointment) {
            type shouldBe "VIDEO"
            whyNotInPersonReason shouldBe "Zoom link"
          }
          body.sessionCommunications shouldBe listOf("Email", "Phone call")
        }
    }

    @Test
    fun `should return 200 and correctly represent 12am midnight in response`() {
      val referral = referralRepository.findById(referral.id).orElseThrow()
      val delivery = appointmentHelper.createAppointmentDelivery()
      val appointment = appointmentHelper.createAppointment(referral)
      val appointmentDateTime = LocalDateTime.of(2026, 3, 27, 0, 0) // midnight
      val createdAt = appointmentDateTime.minusDays(1)
      val savedIcs = appointmentHelper.createAppointmentIcs(
        appointment,
        delivery,
        testUser,
        appointmentDateTime,
        createdAt,
        listOf("Email", "Phone call"),
      )
      appointmentHelper.createAppointmentStatusHistory(appointment)

      webTestClient.get()
        .uri("/bff/referral/${referral.referenceNumber}/ics/${savedIcs.id}")
        .headers(setAuthorisation())
        .exchange()
        .expectStatus()
        .isOk
        .expectBody<AppointmentIcsResponse>()
        .consumeWith { result ->
          val body = result.responseBody!!
          body.appointmentTime.hour shouldBe 12
          body.appointmentTime.amPm shouldBe "am"
        }
    }
  }

  @Nested
  @DisplayName("GET /bff/referral/{caseReference}/ics/{icsId}/details")
  inner class GetIcsAppointmentDetailsEndpoint {
    private fun detailsPath(icsId: UUID) = "/bff/referral/${referral.referenceNumber}/ics/$icsId/details"

    @BeforeEach
    fun setUpClock() {
      whenever(clock.zone).thenReturn(ZoneId.of("Europe/London"))
      whenever(clock.instant()).thenReturn(Instant.parse("2026-10-01T09:00:00Z"))
    }

    @Test
    fun `should return 401 unauthorized when no token provided`() {
      assertUnauthorized(HttpMethod.GET, detailsPath(UUID.randomUUID()))
    }

    @Test
    fun `should return 403 forbidden when no roles provided`() {
      assertForbiddenNoRole(HttpMethod.GET, detailsPath(UUID.randomUUID()))
    }

    @Test
    fun `should return 403 forbidden when wrong role provided`() {
      assertForbiddenWrongRole(HttpMethod.GET, detailsPath(UUID.randomUUID()))
    }

    @Test
    fun `should return 404 not found for unknown ICS id`() {
      assertNotFound(HttpMethod.GET, detailsPath(UUID.randomUUID()))
    }

    @Test
    fun `should return 404 not found for unknown referral case reference`() {
      assertNotFound(HttpMethod.GET, "/bff/referral/ZZ9999ZZ/ics/${UUID.randomUUID()}/details")
    }

    @Test
    fun `should return 404 not found for an ICS appointment on another referral`() {
      val otherReferral = referralHelper.createReferral(person, "BB1234DD", submittedBy = testUser)
      val appointment = appointmentHelper.createAppointment(otherReferral)
      val icsAppointment = appointmentHelper.createAppointmentIcs(appointment, user = testUser, communications = emptyList())

      assertNotFound(HttpMethod.GET, detailsPath(icsAppointment.id))
    }

    @Test
    fun `should return 404 not found for an appointment that is not an ICS`() {
      val appointment = appointmentHelper.createAppointment(referral, AppointmentType.CONTACT_SESSION)
      val icsAppointment = appointmentHelper.createAppointmentIcs(appointment, user = testUser, communications = emptyList())

      assertNotFound(HttpMethod.GET, detailsPath(icsAppointment.id))
    }

    @Test
    fun `should return 200 with empty history when the referral has no other ICS appointments`() {
      val appointment = appointmentHelper.createAppointment(referral)
      val icsAppointment = appointmentHelper.createAppointmentIcs(
        appointment = appointment,
        delivery = appointmentHelper.createAppointmentDelivery(AppointmentDeliveryMethod.PHONE_CALL, "Reason"),
        user = testUser,
        communications = listOf("Phone call"),
      )
      appointmentHelper.createAppointmentStatusHistory(appointment)

      webTestClient.get()
        .uri(detailsPath(icsAppointment.id))
        .headers(setAuthorisation())
        .exchange()
        .expectStatus().isOk
        .expectBody<IcsAppointmentDetailsBffDto>()
        .consumeWith { result ->
          val body = result.responseBody!!
          body.icsFeedbackId shouldBe null
          body.referralFirstName shouldBe "Alex"
          body.icsHistory shouldBe emptyList()
        }
    }

    @Test
    fun `should return the ICS feedback id as icsFeedbackId when feedback exists`() {
      val appointment = appointmentHelper.createAppointment(referral)
      val icsAppointment = appointmentHelper.createAppointmentIcs(
        appointment = appointment,
        delivery = appointmentHelper.createAppointmentDelivery(AppointmentDeliveryMethod.PHONE_CALL, "Reason"),
        user = testUser,
        communications = listOf("Phone call"),
      )
      appointmentHelper.createAppointmentStatusHistory(appointment)
      val feedback = appointmentHelper.createIcsFeedback(icsAppointment, testUser)

      webTestClient.get()
        .uri(detailsPath(icsAppointment.id))
        .headers(setAuthorisation())
        .exchange()
        .expectStatus().isOk
        .expectBody<IcsAppointmentDetailsBffDto>()
        .consumeWith { result ->
          result.responseBody!!.icsFeedbackId shouldBe feedback.id
        }
    }

    @Test
    fun `should return 200 with needs feedback status for a past scheduled appointment`() {
      whenever(clock.instant()).thenReturn(Instant.parse("2026-10-21T09:00:00Z"))
      val pastSessionDateTime = LocalDateTime.of(2026, 10, 20, 13, 0)
      val pastAppointment = appointmentHelper.createAppointment(referral)
      val pastIcsAppointment = appointmentHelper.createAppointmentIcs(
        appointment = pastAppointment,
        user = testUser,
        appointmentDateTime = pastSessionDateTime,
        communications = emptyList(),
      )
      appointmentHelper.createAppointmentStatusHistory(pastAppointment)

      val appointment = appointmentHelper.createAppointment(referral)
      val icsAppointment = appointmentHelper.createAppointmentIcs(
        appointment = appointment,
        delivery = appointmentHelper.createAppointmentDelivery(AppointmentDeliveryMethod.PHONE_CALL, "Reason"),
        user = testUser,
        communications = listOf("Phone call"),
      )
      appointmentHelper.createAppointmentStatusHistory(appointment)

      webTestClient.get()
        .uri(detailsPath(icsAppointment.id))
        .headers(setAuthorisation())
        .exchange()
        .expectStatus().isOk
        .expectBody<IcsAppointmentDetailsBffDto>()
        .consumeWith { result ->
          val body = result.responseBody!!
          body.icsHistory shouldBe listOf(
            IcsAppointmentHistoryItemDto(pastIcsAppointment.id, pastSessionDateTime, AppointmentStatusHistoryType.NEEDS_FEEDBACK),
          )
        }
    }

    @Test
    fun `should return 200 with the latest status for a past appointment that is no longer scheduled`() {
      whenever(clock.instant()).thenReturn(Instant.parse("2026-10-21T09:00:00Z"))
      val pastSessionDateTime = LocalDateTime.of(2026, 10, 20, 13, 0)
      val pastAppointment = appointmentHelper.createAppointment(referral)
      val pastIcsAppointment = appointmentHelper.createAppointmentIcs(
        appointment = pastAppointment,
        user = testUser,
        appointmentDateTime = pastSessionDateTime,
        communications = emptyList(),
      )
      appointmentHelper.createAppointmentStatusHistory(pastAppointment, createdAt = LocalDateTime.of(2026, 10, 18, 9, 0))
      appointmentHelper.createAppointmentStatusHistory(
        pastAppointment,
        AppointmentStatusHistoryType.DID_NOT_ATTEND,
        LocalDateTime.of(2026, 10, 20, 15, 0),
      )

      val appointment = appointmentHelper.createAppointment(referral)
      val icsAppointment = appointmentHelper.createAppointmentIcs(
        appointment = appointment,
        delivery = appointmentHelper.createAppointmentDelivery(AppointmentDeliveryMethod.PHONE_CALL, "Reason"),
        user = testUser,
        communications = listOf("Phone call"),
      )
      appointmentHelper.createAppointmentStatusHistory(appointment)

      webTestClient.get()
        .uri(detailsPath(icsAppointment.id))
        .headers(setAuthorisation())
        .exchange()
        .expectStatus().isOk
        .expectBody<IcsAppointmentDetailsBffDto>()
        .consumeWith { result ->
          val body = result.responseBody!!
          body.icsHistory shouldBe listOf(
            IcsAppointmentHistoryItemDto(pastIcsAppointment.id, pastSessionDateTime, AppointmentStatusHistoryType.DID_NOT_ATTEND),
          )
        }
    }

    @Test
    fun `should return 200 with scheduled status for a future appointment`() {
      val sessionDateTime = LocalDateTime.of(2026, 9, 24, 13, 0)
      val appointment = appointmentHelper.createAppointment(referral)
      val icsAppointment = appointmentHelper.createAppointmentIcs(
        appointment = appointment,
        delivery = appointmentHelper.createAppointmentDelivery(AppointmentDeliveryMethod.PHONE_CALL, "Reason"),
        user = testUser,
        appointmentDateTime = sessionDateTime,
        createdAt = sessionDateTime.minusDays(4),
        communications = listOf("Phone call"),
      )
      appointmentHelper.createAppointmentStatusHistory(appointment, createdAt = sessionDateTime.minusDays(4))
      appointmentHelper.createAppointmentStatusHistory(appointment, AppointmentStatusHistoryType.DID_NOT_ATTEND, sessionDateTime)

      val rebookedSessionDateTime = LocalDateTime.of(2026, 10, 15, 10, 0)
      val rebookedAppointment = appointmentHelper.createAppointment(referral)
      val rebookedIcsAppointment = appointmentHelper.createAppointmentIcs(
        appointment = rebookedAppointment,
        user = testUser,
        appointmentDateTime = rebookedSessionDateTime,
        createdAt = LocalDateTime.of(2026, 9, 28, 9, 0),
        communications = emptyList(),
      )
      appointmentHelper.createAppointmentStatusHistory(rebookedAppointment, createdAt = LocalDateTime.of(2026, 9, 28, 9, 0))

      webTestClient.get()
        .uri(detailsPath(icsAppointment.id))
        .headers(setAuthorisation())
        .exchange()
        .expectStatus().isOk
        .expectBody<IcsAppointmentDetailsBffDto>()
        .consumeWith { result ->
          val body = result.responseBody!!
          body.icsHistory shouldBe listOf(
            IcsAppointmentHistoryItemDto(rebookedIcsAppointment.id, rebookedSessionDateTime, AppointmentStatusHistoryType.SCHEDULED),
          )
        }
    }

    @Test
    fun `should return 200 with appointment details and the original appointment in history after a change`() {
      val booker = referralHelper.ensureReferralUser(
        hmppsAuthId = "ics-booker",
        username = "sally-field@example.com",
        fullName = "Sally Field",
      )
      val reason = "Probation office too far from office location."
      val delivery = appointmentHelper.createAppointmentDelivery(AppointmentDeliveryMethod.PHONE_CALL, reason)
      val sessionDateTime = LocalDateTime.of(2026, 10, 20, 13, 0)
      val bookedAt = sessionDateTime.minusDays(2)
      val originalSessionDateTime = sessionDateTime.minusDays(1)
      val originalBookedAt = bookedAt.minusDays(1)

      val originalAppointment = appointmentHelper.createAppointment(referral)
      val original = appointmentHelper.createAppointmentIcs(
        appointment = originalAppointment,
        user = testUser,
        appointmentDateTime = originalSessionDateTime,
        createdAt = originalBookedAt,
        communications = emptyList(),
      )
      appointmentHelper.createAppointmentStatusHistory(originalAppointment, createdAt = originalBookedAt)
      appointmentHelper.createAppointmentStatusHistory(originalAppointment, AppointmentStatusHistoryType.CHANGED, bookedAt)

      val appointment = appointmentHelper.createAppointment(referral)
      val icsAppointment = appointmentHelper.createAppointmentIcs(
        appointment = appointment,
        delivery = delivery,
        user = booker,
        appointmentDateTime = sessionDateTime,
        createdAt = bookedAt,
        communications = listOf("Phone call"),
      )
      appointmentHelper.createAppointmentStatusHistory(appointment, createdAt = bookedAt)

      webTestClient.get()
        .uri(detailsPath(icsAppointment.id))
        .headers(setAuthorisation())
        .exchange()
        .expectStatus().isOk
        .expectBody<IcsAppointmentDetailsBffDto>()
        .consumeWith { result ->
          val body = result.responseBody!!
          body.bookedByName shouldBe "Sally Field"
          body.bookedByEmailAddress shouldBe "sally-field@example.com"
          body.date shouldBe LocalDate.of(2026, 10, 20)
          body.startTime shouldBe AppointmentTimeResponse(hour = 1, minute = 0, amPm = "pm")
          body.sessionMethod shouldBe VirtualAppointment(type = "PHONE", whyNotInPersonReason = reason)
          body.sessionCommunications shouldBe listOf("Phone call")
          body.icsHistory shouldBe listOf(
            IcsAppointmentHistoryItemDto(
              original.id,
              originalSessionDateTime,
              AppointmentStatusHistoryType.CHANGED,
            ),
          )
        }
    }

    @Test
    fun `should return 200 with history ordered newest first`() {
      val oldestSessionDateTime = LocalDateTime.of(2026, 9, 3, 10, 0)
      val middleSessionDateTime = LocalDateTime.of(2026, 9, 10, 11, 0)
      val newestSessionDateTime = LocalDateTime.of(2026, 9, 17, 14, 0)

      val middleAppointment = appointmentHelper.createAppointment(referral)
      val middleIcsAppointment = appointmentHelper.createAppointmentIcs(
        appointment = middleAppointment,
        user = testUser,
        appointmentDateTime = middleSessionDateTime,
        createdAt = middleSessionDateTime.minusDays(5),
        communications = emptyList(),
      )
      appointmentHelper.createAppointmentStatusHistory(middleAppointment, AppointmentStatusHistoryType.DID_NOT_HAPPEN, middleSessionDateTime)

      val newestAppointment = appointmentHelper.createAppointment(referral)
      val newestIcsAppointment = appointmentHelper.createAppointmentIcs(
        appointment = newestAppointment,
        user = testUser,
        appointmentDateTime = newestSessionDateTime,
        createdAt = newestSessionDateTime.minusDays(5),
        communications = emptyList(),
      )
      appointmentHelper.createAppointmentStatusHistory(newestAppointment, AppointmentStatusHistoryType.DID_NOT_ATTEND, newestSessionDateTime)

      val oldestAppointment = appointmentHelper.createAppointment(referral)
      val oldestIcsAppointment = appointmentHelper.createAppointmentIcs(
        appointment = oldestAppointment,
        user = testUser,
        appointmentDateTime = oldestSessionDateTime,
        createdAt = oldestSessionDateTime.minusDays(5),
        communications = emptyList(),
      )
      appointmentHelper.createAppointmentStatusHistory(oldestAppointment, AppointmentStatusHistoryType.CHANGED, oldestSessionDateTime.minusDays(1))

      val sessionDateTime = LocalDateTime.of(2026, 9, 24, 13, 0)
      val appointment = appointmentHelper.createAppointment(referral)
      val icsAppointment = appointmentHelper.createAppointmentIcs(
        appointment = appointment,
        delivery = appointmentHelper.createAppointmentDelivery(AppointmentDeliveryMethod.PHONE_CALL, "Reason"),
        user = testUser,
        appointmentDateTime = sessionDateTime,
        createdAt = sessionDateTime.minusDays(4),
        communications = listOf("Phone call"),
      )
      appointmentHelper.createAppointmentStatusHistory(appointment, createdAt = sessionDateTime.minusDays(4))
      appointmentHelper.createAppointmentStatusHistory(appointment, AppointmentStatusHistoryType.COMPLETED, sessionDateTime)

      webTestClient.get()
        .uri(detailsPath(icsAppointment.id))
        .headers(setAuthorisation())
        .exchange()
        .expectStatus().isOk
        .expectBody<IcsAppointmentDetailsBffDto>()
        .consumeWith { result ->
          val body = result.responseBody!!
          body.icsHistory shouldBe listOf(
            IcsAppointmentHistoryItemDto(
              newestIcsAppointment.id,
              newestSessionDateTime,
              AppointmentStatusHistoryType.DID_NOT_ATTEND,
            ),
            IcsAppointmentHistoryItemDto(
              middleIcsAppointment.id,
              middleSessionDateTime,
              AppointmentStatusHistoryType.DID_NOT_HAPPEN,
            ),
            IcsAppointmentHistoryItemDto(
              oldestIcsAppointment.id,
              oldestSessionDateTime,
              AppointmentStatusHistoryType.CHANGED,
            ),
          )
        }
    }

    @Test
    fun `should return 200 with probation office details and multiple communication methods for an in-person appointment`() {
      val appointment = appointmentHelper.createAppointment(referral)
      val delivery = appointmentHelper.createAppointmentDelivery(AppointmentDeliveryMethod.IN_PERSON_PROBATION_OFFICE, "Bristol")
      val icsAppointment = appointmentHelper.createAppointmentIcs(
        appointment,
        delivery,
        testUser,
        communications = listOf("Email", "Text message"),
      )
      appointmentHelper.createAppointmentStatusHistory(appointment)

      webTestClient.get()
        .uri(detailsPath(icsAppointment.id))
        .headers(setAuthorisation())
        .exchange()
        .expectStatus().isOk
        .expectBody<IcsAppointmentDetailsBffDto>()
        .consumeWith { result ->
          val body = result.responseBody!!
          body.sessionMethod shouldBe InPersonAppointment(type = "IN_PERSON_PROBATION_OFFICE", probationOfficeName = "Bristol")
          body.sessionCommunications shouldBe listOf("Email", "Text message")
        }
    }

    @Test
    fun `should return 200 with history excluding appointments that are not an ICS`() {
      val appointment = appointmentHelper.createAppointment(referral)
      val icsAppointment = appointmentHelper.createAppointmentIcs(
        appointment = appointment,
        delivery = appointmentHelper.createAppointmentDelivery(AppointmentDeliveryMethod.PHONE_CALL, "Reason"),
        user = testUser,
        communications = listOf("Phone call"),
      )
      appointmentHelper.createAppointmentStatusHistory(appointment)

      val otherAppointment = appointmentHelper.createAppointment(referral)
      val otherIcsAppointment = appointmentHelper.createAppointmentIcs(otherAppointment, user = testUser, communications = emptyList())
      appointmentHelper.createAppointmentStatusHistory(otherAppointment)

      val contactSession = appointmentHelper.createAppointment(referral, AppointmentType.CONTACT_SESSION)
      appointmentHelper.createAppointmentIcs(contactSession, user = testUser, communications = emptyList())
      appointmentHelper.createAppointmentStatusHistory(contactSession)

      webTestClient.get()
        .uri(detailsPath(icsAppointment.id))
        .headers(setAuthorisation())
        .exchange()
        .expectStatus().isOk
        .expectBody<IcsAppointmentDetailsBffDto>()
        .consumeWith { result ->
          val body = result.responseBody!!
          body.icsHistory.map { it.appointmentIcsId } shouldBe listOf(otherIcsAppointment.id)
        }
    }
  }

  @Nested
  @DisplayName("GET /bff/referral/{caseReference}/ics_appointment_feedback_details")
  inner class GetIcsFeedbackSessionDetailsEndpoint {

    @Test
    fun `should return 401 unauthorized when no token provided`() {
      assertUnauthorized(HttpMethod.GET, "/bff/referral/${referral.referenceNumber}/ics_appointment_feedback_details")
    }

    @Test
    fun `should return 403 forbidden when no roles provided`() {
      assertForbiddenNoRole(HttpMethod.GET, "/bff/referral/${referral.referenceNumber}/ics_appointment_feedback_details")
    }

    @Test
    fun `should return 403 forbidden when wrong role provided`() {
      assertForbiddenWrongRole(HttpMethod.GET, "/bff/referral/${referral.referenceNumber}/ics_appointment_feedback_details")
    }

    @Test
    fun `should return 404 when referral case reference is not found`() {
      assertNotFound(HttpMethod.GET, "/bff/referral/${referral.referenceNumber}/ics_appointment_feedback_details")
    }

    @Test
    fun `should return 200 with correct ICS feedback session details`() {
      val referral = referralRepository.findById(referral.id).orElseThrow()
      val appointment = appointmentHelper.createAppointment(referral)
      val appointmentDateTime = LocalDateTime.of(2026, 3, 27, 15, 0)
      val createdAt = appointmentDateTime.minusDays(1)
      val delivery = appointmentHelper.createAppointmentDelivery(AppointmentDeliveryMethod.VIDEO_CALL, "Zoom link")

      appointmentHelper.createAppointmentIcs(
        appointment,
        delivery,
        testUser,
        appointmentDateTime,
        createdAt,
        listOf("Email", "Phone call"),
      )
      appointmentHelper.createAppointmentStatusHistory(appointment)

      webTestClient.get()
        .uri("/bff/referral/${referral.referenceNumber}/ics_appointment_feedback_details")
        .headers(setAuthorisation())
        .exchange()
        .expectStatus()
        .isOk
        .expectBody<IcsFeedbackSessionDto>()
        .consumeWith { result ->
          val body = result.responseBody!!
          body.fullName shouldBe "Alex Jones"
          body.appointmentDetails?.method shouldBe AppointmentDeliveryMethod.VIDEO_CALL
          body.appointmentDetails?.date shouldBe "27/03/2026"
          body.appointmentDetails?.time shouldBe "15:00"
          body.otherAppointmentMethods shouldBe listOf("Email", "Phone call")
        }
    }
  }

  @Nested
  @DisplayName("GET /bff/referral-details/{caseReference}/ics-view-or-change")
  inner class GetIcsViewOrChange {
    @Test
    fun `should enforce authorization and return 404 for an unknown referral`() {
      val path = "/bff/referral-details/${referral.referenceNumber}/ics-view-or-change"
      assertUnauthorized(HttpMethod.GET, path)
      assertForbiddenNoRole(HttpMethod.GET, path)
      assertForbiddenWrongRole(HttpMethod.GET, path)
      assertNotFound(HttpMethod.GET, "/bff/referral-details/${UUID.randomUUID()}/ics-view-or-change")
    }

    @Test
    fun `should return 404 without an ICS appointment`() {
      assertNotFound(HttpMethod.GET, "/bff/referral-details/${referral.referenceNumber}/ics-view-or-change")
    }

    @Test
    fun `should return only page fields from the latest created ICS record`() {
      val referral = referralRepository.findById(referral.id).orElseThrow()
      val appointment = appointmentHelper.createAppointment(referral)
      val delivery = appointmentHelper.createAppointmentDelivery(AppointmentDeliveryMethod.PHONE_CALL, "Person requested a call")
      val createdAt = LocalDateTime.of(2026, 11, 10, 9, 0)
      appointmentHelper.createAppointmentIcs(
        appointment,
        delivery,
        testUser,
        createdAt.plusDays(20),
        createdAt.minusDays(1),
        listOf("Email"),
      )
      val latest = appointmentHelper.createAppointmentIcs(
        appointment,
        delivery,
        testUser,
        LocalDateTime.of(2026, 11, 25, 0, 15),
        createdAt,
        listOf("Phone", "Text"),
      )
      appointmentHelper.createAppointmentStatusHistory(appointment)

      webTestClient.get()
        .uri("/bff/referral-details/${referral.referenceNumber}/ics-view-or-change")
        .headers(setAuthorisation())
        .exchange()
        .expectStatus().isOk
        .expectBody()
        .json(
          """
          {
            "referralFirstName": "Alex",
            "referralLastName": "Jones",
            "appointmentDate": "2026-11-25",
            "appointmentTime": {"hour": 12, "minute": 15, "amPm": "am"},
            "sessionMethod": {"appointmentCategory": "VIRTUAL", "type": "PHONE", "whyNotInPersonReason": "Person requested a call"},
            "sessionCommunications": ["Phone", "Text"],
            "changeAppointmentDetails": null
          }
          """.trimIndent(),
          org.springframework.test.json.JsonCompareMode.STRICT,
        )

      latest.changeRequestedBy = ChangeRequesterType.DELIVERY_PARTNER
      latest.changeReason = "Availability changed"
      appointmentIcsRepository.saveAndFlush(latest)

      webTestClient.get()
        .uri("/bff/referral-details/${referral.referenceNumber}/ics-view-or-change")
        .headers(setAuthorisation())
        .exchange()
        .expectStatus().isOk
        .expectBody()
        .jsonPath("$.changeAppointmentDetails.changeRequestedBy").isEqualTo("DELIVERY_PARTNER")
        .jsonPath("$.changeAppointmentDetails.reasonForChange").isEqualTo("Availability changed")
    }

    @Test
    fun `should return structured in person location details`() {
      val referral = referralRepository.findById(referral.id).orElseThrow()
      val appointment = appointmentHelper.createAppointment(referral)
      val delivery = appointmentHelper.createAppointmentDelivery(
        AppointmentDeliveryMethod.IN_PERSON_OTHER_LOCATION,
        addressLineOne = "1 Example Street",
        addressLineTwo = "Flat 2",
        townOrCity = "Leeds",
        county = "West Yorkshire",
        postCode = "LS1 1AA",
      )
      appointmentHelper.createAppointmentIcs(appointment, delivery, testUser, communications = emptyList())
      appointmentHelper.createAppointmentStatusHistory(appointment)

      webTestClient.get()
        .uri("/bff/referral-details/${referral.referenceNumber}/ics-view-or-change")
        .headers(setAuthorisation())
        .exchange()
        .expectStatus().isOk
        .expectBody()
        .jsonPath("$.sessionMethod.type").isEqualTo("IN_PERSON_OTHER_LOCATION")
        .jsonPath("$.sessionMethod.appointmentCategory").isEqualTo("IN_PERSON")
        .jsonPath("$.sessionMethod.addressLine1").isEqualTo("1 Example Street")
        .jsonPath("$.sessionMethod.addressLine2").isEqualTo("Flat 2")
        .jsonPath("$.sessionMethod.townOrCity").isEqualTo("Leeds")
        .jsonPath("$.sessionMethod.county").isEqualTo("West Yorkshire")
        .jsonPath("$.sessionMethod.postcode").isEqualTo("LS1 1AA")
        .jsonPath("$.sessionMethod.whyNotInPersonReason").doesNotExist()
        .jsonPath("$.sessionCommunications").isEmpty
    }
  }

  @Nested
  @DisplayName("GET /bff/referral/{caseReference}/ics-change-details/reason")
  inner class GetIcsChangeReason {
    @Test
    fun `should enforce authorization and return 404 for an unknown referral`() {
      val path = "/bff/referral/${referral.referenceNumber}/ics-change-details/reason"
      assertUnauthorized(HttpMethod.GET, path)
      assertForbiddenNoRole(HttpMethod.GET, path)
      assertForbiddenWrongRole(HttpMethod.GET, path)
      assertNotFound(HttpMethod.GET, "/bff/referral/${UUID.randomUUID()}/ics-change-details/reason")
    }

    @Test
    fun `should return 404 without an ICS appointment`() {
      assertNotFound(HttpMethod.GET, "/bff/referral/${referral.referenceNumber}/ics-change-details/reason")
    }

    @Test
    fun `should return full name for the change reason page`() {
      val referral = referralRepository.findById(referral.id).orElseThrow()
      val appointment = appointmentHelper.createAppointment(referral)
      val delivery = appointmentHelper.createAppointmentDelivery(AppointmentDeliveryMethod.PHONE_CALL, "Person requested a call")
      val createdAt = LocalDateTime.of(2026, 11, 10, 9, 0)
      appointmentHelper.createAppointmentIcs(
        appointment,
        delivery,
        testUser,
        createdAt.plusDays(20),
        createdAt,
        listOf("Phone"),
      )
      appointmentHelper.createAppointmentStatusHistory(appointment)

      webTestClient.get()
        .uri("/bff/referral/${referral.referenceNumber}/ics-change-details/reason")
        .headers(setAuthorisation())
        .exchange()
        .expectStatus().isOk
        .expectBody()
        .jsonPath("$.fullName").isEqualTo("Alex Jones")
    }
  }

  @Nested
  @DisplayName("GET /bff/referral/{caseReference}/ics-change-details")
  inner class GetIcsChangeDetails {
    @Test
    fun `should enforce authorization and return 404 for an unknown referral`() {
      val path = "/bff/referral/${referral.referenceNumber}/ics-change-details"
      assertUnauthorized(HttpMethod.GET, path)
      assertForbiddenNoRole(HttpMethod.GET, path)
      assertForbiddenWrongRole(HttpMethod.GET, path)
      assertNotFound(HttpMethod.GET, "/bff/referral/${UUID.randomUUID()}/ics-change-details")
    }

    @Test
    fun `should return 404 without an ICS appointment`() {
      assertNotFound(HttpMethod.GET, "/bff/referral/${referral.referenceNumber}/ics-change-details")
    }

    @Test
    fun `should return referral information and latest ICS prefill only`() {
      val referral = referralRepository.findById(referral.id).orElseThrow()
      val appointment = appointmentHelper.createAppointment(referral)
      val delivery = appointmentHelper.createAppointmentDelivery(AppointmentDeliveryMethod.PHONE_CALL, "Person requested a call")
      val createdAt = LocalDateTime.of(2026, 11, 10, 9, 0)
      appointmentHelper.createAppointmentIcs(
        appointment,
        delivery,
        testUser,
        createdAt.plusDays(20),
        createdAt.minusDays(1),
        listOf("Email"),
      )
      appointmentHelper.createAppointmentIcs(
        appointment,
        delivery,
        testUser,
        LocalDateTime.of(2026, 11, 25, 13, 30),
        createdAt,
        listOf("Phone", "Text"),
      )
      appointmentHelper.createAppointmentStatusHistory(appointment)

      webTestClient.get()
        .uri("/bff/referral/${referral.referenceNumber}/ics-change-details")
        .headers(setAuthorisation())
        .exchange()
        .expectStatus().isOk
        .expectBody()
        .json(
          """
          {
            "firstName": "Alex",
            "personIdentifier": "${referral.personIdentifier}",
            "referralDate": "${referral.createdAt.toLocalDate()}",
            "appointmentDate": "2026-11-25",
            "appointmentTime": {"hour": 1, "minute": 30, "amPm": "pm"},
            "sessionMethod": {
              "appointmentCategory": "VIRTUAL",
              "type": "PHONE",
              "whyNotInPersonReason": "Person requested a call"
            },
            "sessionCommunications": ["Phone", "Text"]
          }
          """.trimIndent(),
          org.springframework.test.json.JsonCompareMode.STRICT,
        )
    }

    @Test
    fun `should return in person details and empty communications for change prefill`() {
      val referral = referralRepository.findById(referral.id).orElseThrow()
      val appointment = appointmentHelper.createAppointment(referral)
      val delivery = appointmentHelper.createAppointmentDelivery(
        AppointmentDeliveryMethod.IN_PERSON_OTHER_LOCATION,
        addressLineOne = "1 Example Street",
        addressLineTwo = "Flat 2",
        townOrCity = "Leeds",
        county = "West Yorkshire",
        postCode = "LS1 1AA",
      )
      appointmentHelper.createAppointmentIcs(appointment, delivery, testUser, communications = emptyList())
      appointmentHelper.createAppointmentStatusHistory(appointment)

      webTestClient.get()
        .uri("/bff/referral/${referral.referenceNumber}/ics-change-details")
        .headers(setAuthorisation())
        .exchange()
        .expectStatus().isOk
        .expectBody()
        .jsonPath("$.sessionMethod.type").isEqualTo("IN_PERSON_OTHER_LOCATION")
        .jsonPath("$.sessionMethod.appointmentCategory").isEqualTo("IN_PERSON")
        .jsonPath("$.sessionMethod.addressLine1").isEqualTo("1 Example Street")
        .jsonPath("$.sessionMethod.addressLine2").isEqualTo("Flat 2")
        .jsonPath("$.sessionMethod.townOrCity").isEqualTo("Leeds")
        .jsonPath("$.sessionMethod.county").isEqualTo("West Yorkshire")
        .jsonPath("$.sessionMethod.postcode").isEqualTo("LS1 1AA")
        .jsonPath("$.sessionCommunications").isEmpty
    }
  }

  @Nested
  @DisplayName("GET /bff/ics-feedback/{caseReference}/*")
  inner class GetIcsFeedbackPagesEndpoints {

    private val referralFirstNamePages = listOf(
      "session-feedback",
      "issues-or-concerns",
      "identified-additional-needs",
      "next-steps",
      "why-did-the-session-not-happen",
      "how-they-tried-to-contact-the-person",
    )

    @Test
    fun `should return 401 unauthorized when no token provided`() {
      referralFirstNamePages.forEach {
        assertUnauthorized(HttpMethod.GET, "/bff/ics-feedback/${referral.referenceNumber}/$it")
      }
    }

    @Test
    fun `should return 403 forbidden when no roles provided`() {
      referralFirstNamePages.forEach {
        assertForbiddenNoRole(HttpMethod.GET, "/bff/ics-feedback/${referral.referenceNumber}/$it")
      }
    }

    @Test
    fun `should return 403 forbidden when wrong role provided`() {
      referralFirstNamePages.forEach {
        assertForbiddenWrongRole(HttpMethod.GET, "/bff/ics-feedback/${referral.referenceNumber}/$it")
      }
    }

    @Test
    fun `should return 404 when referral case reference is not found`() {
      referralFirstNamePages.forEach {
        assertNotFound(HttpMethod.GET, "/bff/ics-feedback/${UUID.randomUUID()}/$it")
      }
    }

    @Test
    fun `should enforce authorization for appointment feedback pages`() {
      val body = mapOf("icsId" to UUID.randomUUID())
      listOf("did-session-take-place", "session-details").forEach { page ->
        val path = "/bff/ics-feedback/${referral.referenceNumber}/$page"
        assertUnauthorized(HttpMethod.POST, path)
        assertForbiddenNoRole(HttpMethod.POST, path, body)
        assertForbiddenWrongRole(HttpMethod.POST, path, body)
      }
    }

    @Test
    fun `should enforce authorization for attendance`() {
      val appointment = appointmentHelper.createAppointment(referral)
      val appointmentHistory = appointmentHelper.createAppointmentIcs(
        appointment = appointment,
        user = testUser,
        communications = listOf("Email"),
      )
      val path = "/bff/ics-feedback/${referral.referenceNumber}/ics/${appointmentHistory.id}/attendance"
      assertUnauthorized(HttpMethod.GET, path)
      assertForbiddenNoRole(HttpMethod.GET, path)
      assertForbiddenWrongRole(HttpMethod.GET, path)
      assertNotFound(HttpMethod.GET, "/bff/ics-feedback/${UUID.randomUUID()}/ics/${appointmentHistory.id}/attendance")
      assertNotFound(HttpMethod.GET, "/bff/ics-feedback/${referral.referenceNumber}/ics/${UUID.randomUUID()}/attendance")
    }

    @Test
    fun `should enforce authorization for check-answers`() {
      val path = "/bff/ics-feedback/${referral.referenceNumber}/check-answers"
      assertUnauthorized(HttpMethod.GET, path)
      assertForbiddenNoRole(HttpMethod.GET, path)
      assertForbiddenWrongRole(HttpMethod.GET, path)
      assertNotFound(HttpMethod.GET, "/bff/ics-feedback/${UUID.randomUUID()}/check-answers")
    }

    @Test
    fun `should return 200 with referral first name for each referral first name page`() {
      referralFirstNamePages.forEach { page ->
        webTestClient.get()
          .uri("/bff/ics-feedback/${referral.referenceNumber}/$page")
          .headers(setAuthorisation())
          .exchange()
          .expectStatus()
          .isOk
          .expectBody()
          .jsonPath("$.referralFirstName").isEqualTo("Alex")
      }
    }

    @Test
    fun `should return 404 for check-answers when no ICS appointment exists`() {
      assertNotFound(HttpMethod.GET, "/bff/ics-feedback/${referral.referenceNumber}/check-answers")
    }

    @Test
    fun `should return first name and appointment ICS ID for check-answers`() {
      val referral = referralRepository.findById(referral.id).orElseThrow()
      val appointment = appointmentHelper.createAppointment(referral)
      val appointmentDateTime = LocalDateTime.of(2026, 3, 27, 15, 0)
      val appointmentHistory = appointmentHelper.createAppointmentIcs(
        appointment = appointment,
        user = testUser,
        appointmentDateTime = appointmentDateTime,
        createdAt = appointmentDateTime.minusDays(1),
        communications = listOf("Email"),
      )
      appointmentHelper.createAppointmentStatusHistory(appointment)

      webTestClient.get()
        .uri("/bff/ics-feedback/${referral.referenceNumber}/check-answers")
        .headers(setAuthorisation())
        .exchange()
        .expectStatus()
        .isOk
        .expectBody()
        .jsonPath("$.referralFirstName").isEqualTo("Alex")
        .jsonPath("$.appointmentIcsId").isEqualTo(appointmentHistory.id.toString())
    }

    @Test
    fun `should return 404 for attendance when no ICS appointment exists`() {
      assertNotFound(HttpMethod.GET, "/bff/ics-feedback/${referral.referenceNumber}/ics/${UUID.randomUUID()}/attendance")
    }

    @Test
    fun `should return 200 with first name, date and time for attendance`() {
      val referral = referralRepository.findById(referral.id).orElseThrow()
      val appointment = appointmentHelper.createAppointment(referral)
      val appointmentDateTime = LocalDateTime.of(2026, 3, 27, 15, 0)
      val delivery = appointmentHelper.createAppointmentDelivery(AppointmentDeliveryMethod.VIDEO_CALL, "Zoom link")

      val appointmentHistory = appointmentHelper.createAppointmentIcs(
        appointment,
        delivery,
        testUser,
        appointmentDateTime,
        appointmentDateTime.minusDays(1),
        listOf("Email"),
      )
      appointmentHelper.createAppointmentStatusHistory(appointment)

      webTestClient.get()
        .uri("/bff/ics-feedback/${referral.referenceNumber}/ics/${appointmentHistory.id}/attendance")
        .headers(setAuthorisation())
        .exchange()
        .expectStatus()
        .isOk
        .expectBody()
        .jsonPath("$.referralFirstName").isEqualTo("Alex")
        .jsonPath("$.date").isEqualTo("2026-03-27")
        .jsonPath("$.time.hour").isEqualTo(3)
        .jsonPath("$.time.minute").isEqualTo(0)
        .jsonPath("$.time.amPm").isEqualTo("pm")
    }
  }

  @Nested
  @DisplayName("GET /bff/referral/{caseReference}/appointments")
  inner class ReferralAppointmentsEndPoint {
    val caseReference = "AA1234DD"

    @BeforeEach
    fun setup() {
      testDataCleaner.cleanAllTables()
      testUser = referralHelper.ensureReferralUser()
      whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(testUser)
      whenever(clock.zone).thenReturn(ZoneId.of("Europe/London"))
      whenever(clock.instant()).thenReturn(Instant.parse("2026-09-21T11:00:00Z"))
    }

    @Test
    fun `should return unauthorized if no token`() {
      assertUnauthorized(HttpMethod.GET, "/bff/referral/$caseReference/appointments")
    }

    @Test
    fun `should return forbidden if no role`() {
      assertForbiddenNoRole(HttpMethod.GET, "/bff/referral/$caseReference/appointments")
    }

    @Test
    fun `should return forbidden if wrong role`() {
      assertForbiddenWrongRole(HttpMethod.GET, "/bff/referral/$caseReference/appointments")
    }

    @Test
    fun `should return 404 when referral is not found`() {
      assertNotFound(HttpMethod.GET, "/bff/referral/$caseReference/appointments")
    }

    @Test
    fun `should return person details and appointment list for a referral`() {
      val referralUser = referralHelper.ensureReferralUser()
      val person = referralHelper.createPerson(firstName = "Alex", lastName = "Jones", identifier = "W123456G")
      val referral = referralHelper.createReferral(person, submittedBy = referralUser, referenceNumber = caseReference)
      val appointment = appointmentHelper.createAppointment(referral, type = AppointmentType.PRE_RELEASE_SESSION)
      val appointmentDateTime = LocalDateTime.of(2026, 9, 22, 15, 0)
      val createdAt = appointmentDateTime.minusDays(1)
      val delivery = appointmentHelper.createAppointmentDelivery(
        AppointmentDeliveryMethod.VIDEO_CALL,
        "Teams link",
      )
      appointmentHelper.createAppointmentIcs(
        appointment,
        delivery,
        referralUser,
        appointmentDateTime,
        createdAt,
        listOf("Email"),
      )
      appointmentHelper.createAppointmentStatusHistory(appointment, AppointmentStatusHistoryType.SCHEDULED, createdAt)

      webTestClient.get()
        .uri("/bff/referral/$caseReference/appointments")
        .headers(setAuthorisation())
        .exchange()
        .expectStatus().isOk
        .expectBody<ReferralAppointmentsBffResponseDto>()
        .consumeWith { response ->
          val body = response.responseBody!!

          body.personDetails.firstName shouldBe "Alex"
          body.personDetails.lastName shouldBe "Jones"
          body.personDetails.crn shouldBe referral.personIdentifier
          body.personDetails.dateOfBirth shouldBe person.dateOfBirth.toString()

          body.upcomingAppointments.size shouldBe 1
          body.upcomingAppointments.first().label shouldBe "Pre-release session"
          body.upcomingAppointments.first().appointmentDate shouldBe appointmentDateTime.toLocalDate()
          body.upcomingAppointments.first().appointmentTime shouldBe AppointmentTimeResponse(hour = 3, minute = 0, amPm = "pm")
          body.upcomingAppointments.first().appointmentStatus shouldBe AppointmentStatusHistoryType.SCHEDULED
          body.upcomingAppointments.first().icsFeedbackId shouldBe null
          body.pastAppointments shouldBe emptyList()
        }
    }

    @Test
    fun `should return ICS feedback id with appointment summary`() {
      val person = referralHelper.createPerson()
      val referral = referralHelper.createReferral(person, submittedBy = testUser, referenceNumber = caseReference)
      val appointment = appointmentHelper.createAppointment(referral, type = AppointmentType.ICS)
      val history = appointmentHelper.createAppointmentIcs(
        appointment = appointment,
        user = testUser,
        appointmentDateTime = LocalDateTime.of(2026, 9, 22, 12, 0),
        communications = emptyList(),
      )
      appointmentHelper.createAppointmentStatusHistory(appointment)
      val feedback = appointmentHelper.createIcsFeedback(history, testUser)

      webTestClient.get()
        .uri("/bff/referral/$caseReference/appointments")
        .headers(setAuthorisation())
        .exchange()
        .expectStatus().isOk
        .expectBody<ReferralAppointmentsBffResponseDto>()
        .consumeWith { response ->
          val summary = response.responseBody!!.upcomingAppointments.single()
          summary.id shouldBe history.id
          summary.icsFeedbackId shouldBe feedback.id
        }
    }

    @Test
    fun `should return both empty arrays when there are no appointments`() {
      val person = referralHelper.createPerson()
      referralHelper.createReferral(person, submittedBy = testUser, referenceNumber = caseReference)

      webTestClient.get()
        .uri("/bff/referral/$caseReference/appointments")
        .headers(setAuthorisation())
        .exchange()
        .expectStatus().isOk
        .expectBody()
        .jsonPath("$.upcomingAppointments").isArray
        .jsonPath("$.upcomingAppointments").isEmpty
        .jsonPath("$.pastAppointments").isArray
        .jsonPath("$.pastAppointments").isEmpty
    }

    @Test
    fun `should return needs feedback status for a scheduled appointment after its start time`() {
      val person = referralHelper.createPerson()
      val referral = referralHelper.createReferral(person, submittedBy = testUser, referenceNumber = caseReference)
      val appointment = appointmentHelper.createAppointment(referral)
      val history = appointmentHelper.createAppointmentIcs(
        appointment = appointment,
        user = testUser,
        appointmentDateTime = LocalDateTime.of(2026, 9, 21, 12, 0),
        communications = emptyList(),
      )
      appointmentHelper.createAppointmentStatusHistory(appointment)

      webTestClient.get()
        .uri("/bff/referral/$caseReference/appointments")
        .headers(setAuthorisation())
        .exchange()
        .expectStatus().isOk
        .expectBody()
        .jsonPath("$.upcomingAppointments[0].id").isEqualTo(history.id.toString())
        .jsonPath("$.pastAppointments").isEmpty

      whenever(clock.instant()).thenReturn(Instant.parse("2026-09-21T11:00:00.000000001Z"))

      webTestClient.get()
        .uri("/bff/referral/$caseReference/appointments")
        .headers(setAuthorisation())
        .exchange()
        .expectStatus().isOk
        .expectBody()
        .jsonPath("$.upcomingAppointments").isEmpty
        .jsonPath("$.pastAppointments[0].id").isEqualTo(history.id.toString())
        .jsonPath("$.pastAppointments[0].appointmentStatus").isEqualTo("NEEDS_FEEDBACK")
    }
  }

  private fun buildRequest(
    date: LocalDate = LocalDate.of(2026, 3, 27),
    hour: Int = 10,
    minute: Int? = 0,
    amPm: String = "am",
    type: SessionMethodType = SessionMethodType.PHONE,
    additionalDetails: String? = null,
    sessionCommunication: List<String> = listOf("Phone call"),
    changeAppointmentDetails: ChangeAppointmentDetails? = null,
  ) = CreateAppointmentRequest(
    date = date,
    time = AppointmentTimeRequest(hour = hour, minute = minute, amPm = amPm),
    sessionMethodRequest = SessionMethodRequest(type = type, additionalDetails = additionalDetails),
    sessionCommunication = sessionCommunication,
    changeAppointmentDetails = changeAppointmentDetails,
  )
}
