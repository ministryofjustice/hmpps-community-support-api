package uk.gov.justice.digital.hmpps.communitysupportapi.controller

import com.github.tomakehurst.wiremock.client.WireMock.aResponse
import com.github.tomakehurst.wiremock.client.WireMock.get
import com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor
import com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpMethod.GET
import org.springframework.test.context.bean.override.mockito.MockitoBean
import uk.gov.justice.digital.hmpps.communitysupportapi.authorization.UserMapper
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.ReferralNotesReferenceDataReferralPathway
import uk.gov.justice.digital.hmpps.communitysupportapi.integration.IntegrationTestBase
import uk.gov.justice.digital.hmpps.communitysupportapi.integration.ReferralTestSupport
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.ReferralNotesReferenceDataReferralPathwayRepository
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
  private lateinit var pathways: ReferralNotesReferenceDataReferralPathwayRepository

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
          "pageTitle": "Case note details",
          "heading": "Case note details",
          "backLink": {"href": "/referral/${referral.referenceNumber}/notes", "text": "Back"},
          "summaryList": {
            "rows": [
              {"key": {"text": "Type of note"}, "value": {"text": "Case note"}},
              {"key": {"text": "Added on"}, "value": {"text": "Wed 2 Dec 2026 11:28am"}},
              {"key": {"text": "Added by"}, "value": {"text": "Alex & Smith"}},
              {"key": {"text": "Case note title"}, "value": {"text": "Title <script>"}},
              {"key": {"text": "Case note details"}, "value": {"html": "$longDetails<br>&lt;script&gt;&amp;<br>Last<br>line"}},
              {"key": {"text": "Email sent to probation practicioner"}, "value": {"text": "No"}}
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

  @ParameterizedTest
  @ValueSource(booleans = [true, false])
  fun `hides email row for a Delius author regardless of notification and viewer roles`(shouldNotify: Boolean) {
    val referral = referralHelper.createReferral()
    val username = "probation.author.$shouldNotify"
    referralHelper.ensureReferralUser(
      hmppsAuthId = "probation-author-$shouldNotify",
      username = username,
      fullName = "Probation Author",
      authSource = "DeLiUs",
    )
    val note = notesRepository.save(
      ReferralNotesFactory().withReferralId(referral.id).withCreatedBy(username).withShouldNotify(shouldNotify).create(),
    )

    listOf(listOf("ROLE_IPB_FRONTEND_RW"), listOf("ROLE_IPB_FRONTEND_RW", "ROLE_PROBATION")).forEach { roles ->
      webTestClient.get()
        .uri(path(referral.referenceNumber!!, note.id))
        .headers(setAuthorisation(roles = roles))
        .exchange()
        .expectStatus().isOk
        .expectBody()
        .jsonPath("$.summaryList.rows.length()").isEqualTo(5)
        .jsonPath("$.summaryList.rows[2].value.text").isEqualTo("Probation Author")
        .jsonPath("$.summaryList.rows[4].key.text").isEqualTo("Case note details")
    }
  }

  @ParameterizedTest
  @ValueSource(booleans = [true, false])
  fun `shows email row for an auth author regardless of viewer probation role`(shouldNotify: Boolean) {
    val referral = referralHelper.createReferral()
    val username = "auth.author.$shouldNotify"
    referralHelper.ensureReferralUser(hmppsAuthId = "auth-author-$shouldNotify", username = username, fullName = "Auth Author")
    val note = notesRepository.save(
      ReferralNotesFactory().withReferralId(referral.id).withCreatedBy(username).withShouldNotify(shouldNotify).create(),
    )

    listOf(listOf("ROLE_IPB_FRONTEND_RW"), listOf("ROLE_IPB_FRONTEND_RW", "ROLE_PROBATION")).forEach { roles ->
      webTestClient.get()
        .uri(path(referral.referenceNumber!!, note.id))
        .headers(setAuthorisation(roles = roles))
        .exchange()
        .expectStatus().isOk
        .expectBody()
        .jsonPath("$.summaryList.rows.length()").isEqualTo(6)
        .jsonPath("$.summaryList.rows[5].key.text").isEqualTo("Email sent to probation practicioner")
        .jsonPath("$.summaryList.rows[5].value.text").isEqualTo(if (shouldNotify) "Yes" else "No")
    }
  }

  @Test
  fun `hides email row for a Delius author resolved from Manage Users`() {
    val referral = referralHelper.createReferral()
    stubAuthor("new.delius.author", 200, "delius")
    val note = notesRepository.save(
      ReferralNotesFactory().withReferralId(referral.id).withCreatedBy("new.delius.author").create(),
    )

    webTestClient.get()
      .uri(path(referral.referenceNumber!!, note.id))
      .headers(setAuthorisation())
      .exchange()
      .expectStatus().isOk
      .expectBody()
      .jsonPath("$.summaryList.rows.length()").isEqualTo(5)
      .jsonPath("$.summaryList.rows[2].value.text").isEqualTo("New Author")
      .jsonPath("$.summaryList.rows[4].key.text").isEqualTo("Case note details")

    userRepository.findByHmppsAuthUsernameIgnoreCase("new.delius.author")?.authSource shouldBe "delius"
    wireMockServer.verify(1, getRequestedFor(urlEqualTo("/users/new.delius.author")))
  }

  @Test
  fun `shows linked pathways in display order without unrelated or duplicate pathways`() {
    val referral = referralHelper.createReferral()
    referralHelper.ensureReferralUser(hmppsAuthId = "pathway-author", username = "pathway.author", fullName = "Pathway Author")
    val note = notesRepository.save(
      ReferralNotesFactory().withReferralId(referral.id).withCreatedBy("pathway.author").withShouldNotify(true).create(),
    )
    val other = notesRepository.save(
      ReferralNotesFactory().withReferralId(referral.id).withCreatedBy("pathway.author").create(),
    )
    val housing = UUID.fromString("ca4d147f-cbc3-4c2d-9e33-627c9974d802")
    val jobs = UUID.fromString("ca4d147f-cbc3-4c2d-9e33-627c9974d803")
    val community = UUID.fromString("ca4d147f-cbc3-4c2d-9e33-627c9974d801")
    pathways.saveAll(
      listOf(
        ReferralNotesReferenceDataReferralPathway(UUID.randomUUID(), jobs, note.id),
        ReferralNotesReferenceDataReferralPathway(UUID.randomUUID(), housing, note.id),
        ReferralNotesReferenceDataReferralPathway(UUID.randomUUID(), housing, note.id),
        ReferralNotesReferenceDataReferralPathway(UUID.randomUUID(), community, other.id),
      ),
    )

    webTestClient.get()
      .uri(path(referral.referenceNumber!!, note.id))
      .headers(setAuthorisation())
      .exchange()
      .expectStatus().isOk
      .expectBody()
      .jsonPath("$.summaryList.rows.length()").isEqualTo(7)
      .jsonPath("$.summaryList.rows[3].key.text").isEqualTo("Related pathways")
      .jsonPath("$.summaryList.rows[3].value.html").isEqualTo("Housing support<br>Jobs and skills support")
      .jsonPath("$.summaryList.rows[4].key.text").isEqualTo("Case note title")
      .jsonPath("$.summaryList.rows[6].key.text").isEqualTo("Email sent to probation practicioner")
      .jsonPath("$.summaryList.rows[6].value.text").isEqualTo("Yes")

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

  private fun stubAuthor(username: String, status: Int, authSource: String = "auth") {
    wireMockServer.stubFor(
      get(urlEqualTo("/users/$username")).willReturn(
        aResponse().withStatus(status).withHeader("Content-Type", "application/json")
          .withBody(
            if (status == 200) {
              """{"username":"$username","active":true,"authSource":"$authSource","name":"New Author","userId":"new-author-id-$username"}"""
            } else {
              ""
            },
          ),
      ),
    )
  }

  private fun path(referralReference: String, noteId: UUID): String = "/bff/referral/$referralReference/case-note/$noteId"
}
