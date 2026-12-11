package uk.gov.justice.digital.hmpps.communitysupportapi.controller

import com.github.tomakehurst.wiremock.client.WireMock.aResponse
import com.github.tomakehurst.wiremock.client.WireMock.get
import com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor
import com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpMethod.GET
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.test.json.JsonCompareMode
import uk.gov.justice.digital.hmpps.communitysupportapi.authorization.UserMapper
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.ReferralNonContactSessionReferenceDataReferralPathway
import uk.gov.justice.digital.hmpps.communitysupportapi.integration.IntegrationTestBase
import uk.gov.justice.digital.hmpps.communitysupportapi.integration.ReferralTestSupport
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.ReferralNonContactSessionReferenceDataReferralPathwayRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.ReferralNonContactSessionRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.ReferralNotesRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.ReferralUserRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.testdata.factory.ReferralNonContactSessionFactory
import uk.gov.justice.digital.hmpps.communitysupportapi.testdata.factory.ReferralNotesFactory
import java.time.OffsetDateTime
import java.util.UUID

class NonContactSessionDetailsControllerIntegrationTest : IntegrationTestBase() {
  @Autowired
  private lateinit var referralHelper: ReferralTestSupport

  @Autowired
  private lateinit var sessions: ReferralNonContactSessionRepository

  @Autowired
  private lateinit var pathways: ReferralNonContactSessionReferenceDataReferralPathwayRepository

  @Autowired
  private lateinit var notes: ReferralNotesRepository

  @Autowired
  private lateinit var users: ReferralUserRepository

  @MockitoBean
  private lateinit var userMapper: UserMapper

  @Test
  fun `returns exact component contract with full escaped details and author name only`() {
    val referral = referralHelper.createReferral()
    referralHelper.ensureReferralUser(hmppsAuthId = "author-id", username = "author@example.com", fullName = "Alex & Smith")
    val longDetails = (1..45).joinToString(" ") { "word$it" }
    val session = sessions.save(
      ReferralNonContactSessionFactory()
        .withReferralId(referral.id)
        .withCreatedBy("AUTHOR@EXAMPLE.COM")
        .withCreatedAt(OffsetDateTime.parse("2026-12-02T11:28:00Z"))
        .withTitle("Activity <title>")
        .withDetails("$longDetails\r\n<script>&\rLast\nline")
        .create(),
    )

    webTestClient.get()
      .uri(path(referral.referenceNumber!!, session.id))
      .headers(setAuthorisation())
      .exchange()
      .expectStatus().isOk
      .expectBody()
      .json(
        """
        {
          "pageTitle": "Non-contact activity details",
          "heading": "Non-contact activity details",
          "backLink": {"href": "/referral/${referral.referenceNumber}/notes", "text": "Back"},
          "summaryList": {
            "rows": [
              {"key": {"text": "Type of note"}, "value": {"text": "Non-contact activity note"}},
              {"key": {"text": "Added on"}, "value": {"text": "Wed 2 Dec 2026 11:28am"}},
              {"key": {"text": "Added by"}, "value": {"text": "Alex & Smith"}},
              {"key": {"text": "Activity title"}, "value": {"text": "Activity <title>"}},
              {"key": {"text": "Activity details"}, "value": {"html": "$longDetails<br>&lt;script&gt;&amp;<br>Last<br>line"}}
            ]
          }
        }
        """.trimIndent(),
        JsonCompareMode.STRICT,
      )
    wireMockServer.verify(0, getRequestedFor(urlEqualTo("/users/AUTHOR@EXAMPLE.COM")))
  }

  @Test
  fun `resolves and caches author from Manage Users for referral UUID`() {
    val referral = referralHelper.createReferral()
    wireMockServer.stubFor(
      get(urlEqualTo("/users/activity.author")).willReturn(
        aResponse().withStatus(200).withHeader("Content-Type", "application/json")
          .withBody("""{"username":"activity.author","active":true,"authSource":"delius","name":"Activity Author","userId":"activity-author-id"}"""),
      ),
    )
    val session = sessions.save(
      ReferralNonContactSessionFactory().withReferralId(referral.id).withCreatedBy("activity.author").create(),
    )

    webTestClient.get()
      .uri(path(referral.id.toString(), session.id))
      .headers(setAuthorisation())
      .exchange()
      .expectStatus().isOk
      .expectBody()
      .jsonPath("$.summaryList.rows[2].value.text").isEqualTo("Activity Author")
      .jsonPath("$.summaryList.rows[2].value.html").doesNotExist()
      .jsonPath("$.backLink.href").isEqualTo("/referral/${referral.referenceNumber}/notes")

    users.findByHmppsAuthUsernameIgnoreCase("activity.author")?.fullName shouldBe "Activity Author"
    wireMockServer.verify(1, getRequestedFor(urlEqualTo("/users/activity.author")))
  }

  @Test
  fun `uses UUID for backlink when referral has no reference number`() {
    val referral = referralHelper.createReferral(referenceNumber = null)
    referralHelper.ensureReferralUser(hmppsAuthId = "no-reference-author", username = "no.reference.author", fullName = "Activity Author")
    val session = sessions.save(
      ReferralNonContactSessionFactory().withReferralId(referral.id).withCreatedBy("no.reference.author").create(),
    )

    webTestClient.get()
      .uri(path(referral.id.toString(), session.id))
      .headers(setAuthorisation())
      .exchange()
      .expectStatus().isOk
      .expectBody()
      .jsonPath("$.backLink.href").isEqualTo("/referral/${referral.id}/notes")
  }

  @Test
  fun `shows linked pathways in display order without unrelated or duplicate pathways`() {
    val referral = referralHelper.createReferral()
    referralHelper.ensureReferralUser(hmppsAuthId = "session-pathway-author", username = "session.pathway.author", fullName = "Pathway Author")
    val session = sessions.save(
      ReferralNonContactSessionFactory().withReferralId(referral.id).withCreatedBy("session.pathway.author").create(),
    )
    val other = sessions.save(
      ReferralNonContactSessionFactory().withReferralId(referral.id).withCreatedBy("session.pathway.author").create(),
    )
    val housing = UUID.fromString("ca4d147f-cbc3-4c2d-9e33-627c9974d802")
    val jobs = UUID.fromString("ca4d147f-cbc3-4c2d-9e33-627c9974d803")
    val community = UUID.fromString("ca4d147f-cbc3-4c2d-9e33-627c9974d801")
    pathways.saveAll(
      listOf(
        ReferralNonContactSessionReferenceDataReferralPathway(UUID.randomUUID(), jobs, session.id),
        ReferralNonContactSessionReferenceDataReferralPathway(UUID.randomUUID(), housing, session.id),
        ReferralNonContactSessionReferenceDataReferralPathway(UUID.randomUUID(), housing, session.id),
        ReferralNonContactSessionReferenceDataReferralPathway(UUID.randomUUID(), community, other.id),
      ),
    )

    webTestClient.get()
      .uri(path(referral.referenceNumber!!, session.id))
      .headers(setAuthorisation())
      .exchange()
      .expectStatus().isOk
      .expectBody()
      .jsonPath("$.summaryList.rows.length()").isEqualTo(6)
      .jsonPath("$.summaryList.rows[3].key.text").isEqualTo("Related pathways")
      .jsonPath("$.summaryList.rows[3].value.html").isEqualTo("Housing support<br>Jobs and skills support")
      .jsonPath("$.summaryList.rows[4].key.text").isEqualTo("Activity title")

    webTestClient.get()
      .uri(path(referral.referenceNumber!!, other.id))
      .headers(setAuthorisation())
      .exchange()
      .expectStatus().isOk
      .expectBody()
      .jsonPath("$.summaryList.rows[3].key.text").isEqualTo("Related pathway")
      .jsonPath("$.summaryList.rows[3].value.html").isEqualTo("Community links")
  }

  @Test
  fun `returns not found for missing deleted differently scoped sessions and case notes without author lookup`() {
    val referral = referralHelper.createReferral()
    val otherReferral = referralHelper.createReferral(
      person = referralHelper.createPerson(identifier = "X654321"),
      referenceNumber = "ZZ1234ZZ",
      submittedBy = users.findAll().first(),
    )
    val deleted = sessions.save(
      ReferralNonContactSessionFactory().withReferralId(referral.id).withCreatedBy("inaccessible.author")
        .withDeletedAt(OffsetDateTime.now()).create(),
    )
    val other = sessions.save(
      ReferralNonContactSessionFactory().withReferralId(otherReferral.id).withCreatedBy("inaccessible.author").create(),
    )
    val note = notes.save(ReferralNotesFactory().withReferralId(referral.id).withCreatedBy("inaccessible.author").create())

    listOf(UUID.randomUUID(), deleted.id, other.id, note.id).forEach {
      assertNotFound(GET, path(referral.referenceNumber!!, it))
    }
    wireMockServer.verify(0, getRequestedFor(urlEqualTo("/users/inaccessible.author")))
  }

  @Test
  fun `returns not found when author is missing or user service fails`() {
    val referral = referralHelper.createReferral()
    listOf(404, 500).forEach { status ->
      val username = "unavailable$status"
      wireMockServer.stubFor(get(urlEqualTo("/users/$username")).willReturn(aResponse().withStatus(status)))
      val session = sessions.save(
        ReferralNonContactSessionFactory().withReferralId(referral.id).withCreatedBy(username).create(),
      )
      assertNotFound(GET, path(referral.referenceNumber!!, session.id))
      wireMockServer.verify(1, getRequestedFor(urlEqualTo("/users/$username")))
    }
  }

  @Test
  fun `validates identifiers and requires correct role`() {
    val uri = path("AB1234CD", UUID.randomUUID())
    assertUnauthorized(GET, uri)
    assertForbiddenNoRole(GET, uri)
    assertForbiddenWrongRole(GET, uri)
    assertBadRequest(GET, path("invalid", UUID.randomUUID()))
    assertBadRequest(GET, "/bff/referral/AB1234CD/non-contact-session/not-a-uuid")
    assertNotFound(GET, path("ZZ1234ZZ", UUID.randomUUID()))
  }

  private fun path(referralReference: String, sessionId: UUID): String = "/bff/referral/$referralReference/non-contact-session/$sessionId"
}
