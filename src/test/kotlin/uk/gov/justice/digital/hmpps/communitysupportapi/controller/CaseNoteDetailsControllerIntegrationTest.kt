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
import uk.gov.justice.digital.hmpps.communitysupportapi.authorization.UserMapper
import uk.gov.justice.digital.hmpps.communitysupportapi.integration.IntegrationTestBase
import uk.gov.justice.digital.hmpps.communitysupportapi.integration.ReferralTestSupport
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.ReferralNotesRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.ReferralUserRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.testdata.factory.ReferralNotesFactory
import java.time.OffsetDateTime
import java.util.UUID

class CaseNoteDetailsControllerIntegrationTest : IntegrationTestBase() {
  @Autowired
  private lateinit var referralHelper: ReferralTestSupport

  @Autowired
  private lateinit var notesRepository: ReferralNotesRepository

  @Autowired
  private lateinit var userRepository: ReferralUserRepository

  @MockitoBean
  private lateinit var userMapper: UserMapper

  @Test
  fun `returns exact component contract with cached author and complete escaped details`() {
    val referral = referralHelper.createReferral()
    referralHelper.ensureReferralUser(
      hmppsAuthId = "note-author",
      username = "alex.smith@example.com",
      fullName = "Alex & Smith",
    )
    val longDetails = (1..45).joinToString(" ") { "word$it" }
    val note = notesRepository.save(
      ReferralNotesFactory()
        .withReferralId(referral.id)
        .withCreatedBy("ALEX.SMITH@EXAMPLE.COM")
        .withCreatedAt(OffsetDateTime.parse("2026-12-02T11:28:00Z"))
        .withTitle("Title <script>")
        .withDetails("$longDetails\r\n<script>&\rLast\nline")
        .create(),
    )

    webTestClient.get()
      .uri(path(referral.referenceNumber!!, note.id))
      .headers(setAuthorisation())
      .exchange()
      .expectStatus().isOk
      .expectBody()
      .json(
        """
        {
          "pageTitle": "Case note",
          "heading": "Case note",
          "backLink": {"href": "/referral/${referral.referenceNumber}/notes", "text": "Back"},
          "summaryList": {
            "rows": [
              {"key": {"text": "Type of note"}, "value": {"text": "Case note"}},
              {"key": {"text": "Added on"}, "value": {"text": "Wed 2 Dec 2026 11:28am"}},
              {"key": {"text": "Added by"}, "value": {"text": "Alex & Smith"}},
              {"key": {"text": "Case note title"}, "value": {"text": "Title <script>"}},
              {"key": {"text": "Case note details"}, "value": {"html": "$longDetails<br>&lt;script&gt;&amp;<br>Last<br>line"}}
            ]
          }
        }
        """.trimIndent(),
        org.springframework.test.json.JsonCompareMode.STRICT,
      )
    wireMockServer.verify(0, getRequestedFor(urlEqualTo("/users/ALEX.SMITH@EXAMPLE.COM")))
  }

  @Test
  fun `resolves and caches author from Manage Users without a caseworker assignment`() {
    val referral = referralHelper.createReferral()
    stubAuthor("new.author@example.com", 200)
    val note = notesRepository.save(
      ReferralNotesFactory().withReferralId(referral.id).withCreatedBy("new.author@example.com").create(),
    )

    webTestClient.get()
      .uri(path(referral.id.toString(), note.id))
      .headers(setAuthorisation())
      .exchange()
      .expectStatus().isOk
      .expectBody()
      .jsonPath("$.summaryList.rows[2].value.text").isEqualTo("New Author")
      .jsonPath("$.summaryList.rows[2].value.html").doesNotExist()
      .jsonPath("$.backLink.href").isEqualTo("/referral/${referral.referenceNumber}/notes")

    userRepository.findByHmppsAuthUsernameIgnoreCase("new.author@example.com")?.fullName shouldBe "New Author"
    wireMockServer.verify(1, getRequestedFor(urlEqualTo("/users/new.author@example.com")))
  }

  @Test
  fun `returns name only for a non-email username and uses UUID backlink when reference absent`() {
    val referral = referralHelper.createReferral(referenceNumber = null)
    referralHelper.ensureReferralUser(hmppsAuthId = "delius-author", username = "delius.author", fullName = "Alex & Smith")
    val note = notesRepository.save(
      ReferralNotesFactory().withReferralId(referral.id).withCreatedBy("delius.author").create(),
    )

    webTestClient.get()
      .uri(path(referral.id.toString(), note.id))
      .headers(setAuthorisation())
      .exchange()
      .expectStatus().isOk
      .expectBody()
      .jsonPath("$.summaryList.rows[2].value.text").isEqualTo("Alex & Smith")
      .jsonPath("$.summaryList.rows[2].value.html").doesNotExist()
      .jsonPath("$.backLink.href").isEqualTo("/referral/${referral.id}/notes")
  }

  @Test
  fun `returns not found for an unknown author`() {
    assertUnavailableAuthor(404)
  }

  @Test
  fun `returns documented error when Manage Users fails`() {
    assertUnavailableAuthor(500)
  }

  @Test
  fun `returns not found for missing deleted and differently scoped notes without author lookup`() {
    val referral = referralHelper.createReferral()
    val otherReferral = referralHelper.createReferral(
      person = referralHelper.createPerson(identifier = "X654321"),
      referenceNumber = "ZZ1234ZZ",
      submittedBy = userRepository.findAll().first(),
    )
    val deletedNote = notesRepository.save(
      ReferralNotesFactory().withReferralId(referral.id).withCreatedBy("inaccessible.author")
        .withDeletedAt(OffsetDateTime.now()).create(),
    )
    val otherNote = notesRepository.save(
      ReferralNotesFactory().withReferralId(otherReferral.id).withCreatedBy("inaccessible.author").create(),
    )

    listOf(UUID.randomUUID(), deletedNote.id, otherNote.id).forEach {
      assertNotFound(GET, path(referral.referenceNumber!!, it))
    }
    wireMockServer.verify(0, getRequestedFor(urlEqualTo("/users/inaccessible.author")))
  }

  @Test
  fun `rejects invalid identifiers and missing referrals`() {
    assertBadRequest(GET, path("invalid", UUID.randomUUID()))
    assertBadRequest(GET, "/bff/referral/AB1234CD/case-note/not-a-uuid")
    assertNotFound(GET, path("ZZ1234ZZ", UUID.randomUUID()))
    assertNotFound(GET, path(UUID.randomUUID().toString(), UUID.randomUUID()))
  }

  @Test
  fun `requires authentication and correct role`() {
    val uri = path("AB1234CD", UUID.randomUUID())
    assertUnauthorized(GET, uri)
    assertForbiddenNoRole(GET, uri)
    assertForbiddenWrongRole(GET, uri)
  }

  private fun assertUnavailableAuthor(status: Int) {
    val referral = referralHelper.createReferral()
    stubAuthor("unavailable.author", status)
    val note = notesRepository.save(
      ReferralNotesFactory().withReferralId(referral.id).withCreatedBy("unavailable.author").create(),
    )
    assertNotFound(GET, path(referral.referenceNumber!!, note.id))
    wireMockServer.verify(1, getRequestedFor(urlEqualTo("/users/unavailable.author")))
  }

  private fun stubAuthor(username: String, status: Int) {
    wireMockServer.stubFor(
      get(urlEqualTo("/users/$username")).willReturn(
        aResponse().withStatus(status).withHeader("Content-Type", "application/json")
          .withBody(
            if (status == 200) {
              """{"username":"$username","active":true,"authSource":"auth","name":"New Author","userId":"new-author-id"}"""
            } else {
              ""
            },
          ),
      ),
    )
  }

  private fun path(referralReference: String, noteId: UUID): String = "/bff/referral/$referralReference/case-note/$noteId"
}
