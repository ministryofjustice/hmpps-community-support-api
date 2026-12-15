package uk.gov.justice.digital.hmpps.communitysupportapi.controller

import io.kotest.matchers.shouldBe
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.whenever
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpMethod.GET
import org.springframework.http.HttpMethod.POST
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.test.web.reactive.server.expectBody
import uk.gov.justice.digital.hmpps.communitysupportapi.authorization.UserMapper
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.DttAnswerRequest
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.DttSubmissionRequest
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.DttSubmissionResponse
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.JcsStartBffDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.QuestionGroupBffDto
import uk.gov.justice.digital.hmpps.communitysupportapi.integration.IntegrationTestBase
import uk.gov.justice.digital.hmpps.communitysupportapi.integration.ReferralTestSupport
import uk.gov.justice.hmpps.kotlin.auth.HmppsAuthenticationHolder
import java.util.UUID

class DttControllerIntegrationTest : IntegrationTestBase() {
  @Autowired
  private lateinit var referralHelper: ReferralTestSupport

  @Autowired
  private lateinit var jdbc: JdbcTemplate

  @MockitoBean
  private lateinit var userMapper: UserMapper

  private val versionId = UUID.fromString("dd700000-0000-4000-8000-000000000001")
  private val futureVersionId = UUID.fromString("dd700000-0000-4000-8000-000000000099")
  private lateinit var referralId: UUID
  private lateinit var referralReference: String
  private lateinit var uri: String

  @BeforeEach
  fun prepare() {
    val user = referralHelper.ensureReferralUser()
    whenever(userMapper.fromToken(any<HmppsAuthenticationHolder>())).thenReturn(user)
    val referral = referralHelper.createReferral(submittedBy = user)
    referralId = referral.id
    referralReference = referral.referenceNumber!!
    uri = "/referral/${referral.referenceNumber}/dtt/submissions"
  }

  @AfterEach
  fun cleanup() {
    jdbc.update("DELETE FROM dtt_submission_score WHERE submission_id IN (SELECT id FROM dtt_submission WHERE referral_id = ?)", referralId)
    jdbc.update("DELETE FROM dtt_submitted_multiple_choice_answer WHERE submission_id IN (SELECT id FROM dtt_submission WHERE referral_id = ?)", referralId)
    jdbc.update("DELETE FROM dtt_submitted_free_text_answer WHERE submission_id IN (SELECT id FROM dtt_submission WHERE referral_id = ?)", referralId)
    jdbc.update("DELETE FROM dtt_submission WHERE referral_id = ?", referralId)
    jdbc.update("DELETE FROM reference_dtt_version WHERE id = ?", futureVersionId)
  }

  private fun request(): DttSubmissionRequest {
    val answers = jdbc.query(
      """
      SELECT q.id AS question_id, a.id AS answer_id
      FROM reference_dtt_question q
      JOIN reference_dtt_question_group g ON g.id = q.group_id
      JOIN reference_dtt_question_possible_answer a ON a.question_id = q.id AND a.order_number = 1
      WHERE g.version_id = ?
      ORDER BY g.order_number, q.order_number
      """.trimIndent(),
      { rs, _ -> DttAnswerRequest(rs.getObject("question_id", UUID::class.java), rs.getObject("answer_id", UUID::class.java)) },
      versionId,
    )
    return DttSubmissionRequest(versionId, answers)
  }

  private fun post(request: DttSubmissionRequest) = webTestClient.post().uri(uri)
    .headers(setAuthorisation())
    .bodyValue(request)
    .exchange()

  @Test
  fun `should return unauthorized without a token`() {
    assertUnauthorized(GET, "/bff/referral/AB1234CD/report/add/jcs")
  }

  @Test
  fun `should return forbidden without the required role`() {
    assertForbiddenNoRole(GET, "/bff/referral/AB1234CD/report/add/jcs")
  }

  @Test
  fun `should return the referral person's first name`() {
    webTestClient.get()
      .uri("/bff/referral/$referralReference/report/add/jcs")
      .headers(setAuthorisation())
      .exchange()
      .expectStatus().isOk
      .expectBody<JcsStartBffDto>()
      .consumeWith { response ->
        assertThat(response.responseBody!!.firstName).isEqualTo("John")
      }
  }

  @Test
  fun `should return not found for an unknown referral`() {
    assertNotFound(GET, "/bff/referral/ZZ9999ZZ/report/add/jcs")
  }

  @Test
  fun `should return the seeded JCS question group with its questions and answers`() {
    val group = webTestClient.get()
      .uri("/bff/referral/$referralReference/report/jcs/questions/1")
      .headers(setAuthorisation())
      .exchange()
      .expectStatus().isOk
      .expectBody<QuestionGroupBffDto>()
      .returnResult().responseBody!!

    assertThat(group.groupName).isEqualTo("Social capital statements")
    assertThat(group.next).isEqualTo(2)
    assertThat(group.questions).hasSize(12)
    val firstQuestion = group.questions.first()
    assertThat(firstQuestion.id).isEqualTo(UUID.fromString("dd720000-0000-4000-8000-000000000001"))
    assertThat(firstQuestion.possibleAnswers.map { it.value }).containsExactly("Yes", "No")
  }

  @Test
  fun `should return the seeded free text JCS question group for ordinal 2`() {
    val group = webTestClient.get()
      .uri("/bff/referral/$referralReference/report/jcs/questions/2")
      .headers(setAuthorisation())
      .exchange()
      .expectStatus().isOk
      .expectBody<QuestionGroupBffDto>()
      .returnResult().responseBody!!

    assertThat(group.groupName).isEqualTo("Social capital strengths")
    assertThat(group.next).isNull()
    assertThat(group.questions).hasSize(1)
  }

  @Test
  fun `should return not found for an unknown JCS question group ordinal`() {
    assertNotFound(GET, "/bff/referral/$referralReference/report/jcs/questions/99")
  }

  @Test
  fun `question group accepts a missing error message`() {
    val questionId = UUID.fromString("dd720000-0000-4000-8000-000000000001")
    val originalMessage = jdbc.queryForObject("SELECT error_message FROM reference_dtt_question WHERE id = ?", String::class.java, questionId)
    jdbc.update("UPDATE reference_dtt_question SET error_message = NULL WHERE id = ?", questionId) shouldBe 1
    try {
      val group = webTestClient.get()
        .uri("/bff/referral/$referralReference/report/jcs/questions/1")
        .headers(setAuthorisation())
        .exchange()
        .expectStatus().isOk
        .expectBody<QuestionGroupBffDto>()
        .returnResult().responseBody!!

      group.questions.first().errorMessage shouldBe null
    } finally {
      jdbc.update("UPDATE reference_dtt_question SET error_message = ? WHERE id = ?", originalMessage, questionId)
    }
  }


  @Test
  fun `saves complete answers for the latest active version`() {
    jdbc.update("INSERT INTO reference_dtt_version (id, active_from) VALUES (?, CURRENT_DATE + 1)", futureVersionId)
    val textQuestion = UUID.fromString("dd720000-0000-4000-8000-000000000013")
    val request = request().let { it.copy(answers = it.answers + DttAnswerRequest(textQuestion, freeText = "Family support")) }
    val response = post(request).expectStatus().isCreated.expectBody<DttSubmissionResponse>().returnResult().responseBody!!

    response.versionId shouldBe versionId
    jdbc.queryForObject("SELECT created_by FROM dtt_submission WHERE id = ? AND referral_id = ?", String::class.java, response.id, referralId) shouldBe "test-user"
    jdbc.queryForObject("SELECT COUNT(*) FROM dtt_submitted_multiple_choice_answer WHERE submission_id = ?", Int::class.java, response.id) shouldBe 12
    jdbc.queryForObject("SELECT free_text FROM dtt_submitted_free_text_answer WHERE submission_id = ?", String::class.java, response.id) shouldBe "Family support"
    val savedChoiceIds = jdbc.queryForList(
      "SELECT possible_answer_id FROM dtt_submitted_multiple_choice_answer WHERE submission_id = ?",
      UUID::class.java,
      response.id,
    )
    savedChoiceIds.toSet() shouldBe request.answers.mapNotNull { it.possibleAnswerId }.toSet()
    val areas = jdbc.queryForList(
      "SELECT answer_area_id FROM dtt_submission_score WHERE submission_id = ?",
      UUID::class.java,
      response.id,
    )
    areas shouldBe listOf(UUID.fromString("dd750000-0000-4000-8000-000000000001"))
  }

  @Test
  fun `saves one score entry for each selected answer area`() {
    val request = request()
    val no = UUID.fromString("dd740000-0000-4000-8000-000000000001")
    val mixed = request.copy(answers = listOf(request.answers.first().copy(possibleAnswerId = no)) + request.answers.drop(1))
    val response = post(mixed).expectStatus().isCreated.expectBody<DttSubmissionResponse>().returnResult().responseBody!!

    val areas = jdbc.queryForList(
      "SELECT answer_area_id FROM dtt_submission_score WHERE submission_id = ?",
      UUID::class.java,
      response.id,
    )
    areas.size shouldBe 2
    areas.toSet() shouldBe setOf(
      UUID.fromString("dd750000-0000-4000-8000-000000000001"),
      UUID.fromString("dd750000-0000-4000-8000-000000000002"),
    )
  }

  @Test
  fun `does not save a submission when a selected answer has no scoring rule`() {
    val request = request()
    val choiceId = request.answers.first().possibleAnswerId!!
    val temporaryChoiceId = UUID.randomUUID()
    jdbc.update("UPDATE reference_dtt_answer_score SET possible_answer_id = ? WHERE possible_answer_id = ?", temporaryChoiceId, choiceId) shouldBe 1
    try {
      post(request).expectStatus().is5xxServerError
      jdbc.queryForObject("SELECT COUNT(*) FROM dtt_submission WHERE referral_id = ?", Int::class.java, referralId) shouldBe 0
    } finally {
      jdbc.update("UPDATE reference_dtt_answer_score SET possible_answer_id = ? WHERE possible_answer_id = ?", choiceId, temporaryChoiceId)
    }
  }

  @Test
  fun `rejects invalid submissions without persisting anything`() {
    val valid = request()
    val first = valid.answers.first()
    val invalid = listOf(
      valid.copy(versionId = UUID.randomUUID()),
      valid.copy(answers = valid.answers.drop(1)),
      valid.copy(answers = valid.answers + first),
      valid.copy(answers = valid.answers + DttAnswerRequest(UUID.randomUUID(), freeText = "unknown")),
      valid.copy(answers = listOf(first.copy(possibleAnswerId = valid.answers[1].possibleAnswerId)) + valid.answers.drop(1)),
      valid.copy(answers = listOf(first.copy(freeText = "unexpected")) + valid.answers.drop(1)),
      valid.copy(answers = valid.answers + DttAnswerRequest(UUID.fromString("dd720000-0000-4000-8000-000000000013"), freeText = " ")),
    )
    invalid.forEach { post(it).expectStatus().isBadRequest }
    jdbc.queryForObject("SELECT COUNT(*) FROM dtt_submission WHERE referral_id = ?", Int::class.java, referralId) shouldBe 0
  }

  @Test
  fun `allows optional text to be omitted and multiple submissions`() {
    val request = request()
    post(request).expectStatus().isCreated
    post(request).expectStatus().isCreated
    jdbc.queryForObject("SELECT COUNT(*) FROM dtt_submission WHERE referral_id = ?", Int::class.java, referralId) shouldBe 2
  }

  @Test
  fun `rejects a version superseded by a newer active version`() {
    jdbc.update("INSERT INTO reference_dtt_version (id, active_from) VALUES (?, CURRENT_DATE)", futureVersionId)
    post(request()).expectStatus().isBadRequest
    jdbc.queryForObject("SELECT COUNT(*) FROM dtt_submission WHERE referral_id = ?", Int::class.java, referralId) shouldBe 0
  }

  @Test
  fun `requires authorisation and an existing referral`() {
    assertUnauthorized(POST, uri)
    assertForbiddenWrongRole(POST, uri, request())
    webTestClient.post().uri("/referral/ZZ9999ZZ/dtt/submissions").headers(setAuthorisation())
      .bodyValue(request()).exchange().expectStatus().isNotFound
  }
}
