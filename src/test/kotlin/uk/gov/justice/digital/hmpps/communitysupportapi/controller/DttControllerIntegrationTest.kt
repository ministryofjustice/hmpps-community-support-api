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
import org.springframework.jdbc.core.queryForList
import org.springframework.jdbc.core.queryForObject
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.test.web.reactive.server.expectBody
import uk.gov.justice.digital.hmpps.communitysupportapi.authorization.UserMapper
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.DttAnswerRequest
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.DttCheckAnswersBffDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.DttSubmissionBffDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.DttSubmissionRequest
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.DttSubmissionResponse
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.JcsStartBffDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.QuestionGroupBffDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.ReportBffResponse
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

  private fun request(choiceOrder: Int = 1): DttSubmissionRequest {
    val answers = jdbc.query(
      """
      SELECT q.id AS question_id, a.id AS answer_id
      FROM reference_dtt_question q
      JOIN reference_dtt_question_group g ON g.id = q.group_id
      JOIN reference_dtt_question_possible_answer a ON a.question_id = q.id AND a.order_number = ?
      WHERE g.version_id = ?
      ORDER BY g.order_number, q.order_number
      """.trimIndent(),
      { rs, _ -> DttAnswerRequest(rs.getObject("question_id", UUID::class.java), rs.getObject("answer_id", UUID::class.java)) },
      choiceOrder,
      versionId,
    )
    return DttSubmissionRequest(versionId, answers)
  }

  private fun post(request: DttSubmissionRequest) = webTestClient.post().uri(uri)
    .headers(setAuthorisation())
    .bodyValue(request)
    .exchange()

  private fun getCheckAnswers() = webTestClient.get()
    .uri("/bff/referral/$referralReference/report/jcs/check-answers")
    .headers(setAuthorisation())
    .exchange()

  private fun submissionUri(submissionId: UUID, caseReference: String = referralReference) = "/bff/referral/$caseReference/report/jcs/submissions/$submissionId"

  private fun getSubmission(submissionId: UUID, caseReference: String = referralReference) = webTestClient.get()
    .uri(submissionUri(submissionId, caseReference))
    .headers(setAuthorisation())
    .exchange()

  private fun submissionSnapshot() = listOf(
    jdbc.queryForList("SELECT * FROM dtt_submission ORDER BY id"),
    jdbc.queryForList("SELECT * FROM dtt_submitted_multiple_choice_answer ORDER BY id"),
    jdbc.queryForList("SELECT * FROM dtt_submitted_free_text_answer ORDER BY id"),
    jdbc.queryForList("SELECT * FROM dtt_submission_score ORDER BY id"),
  )

  @Test
  fun `returns ordered survey questions and answers without modifying the submission`() {
    val textQuestion = UUID.fromString("dd720000-0000-4000-8000-000000000013")
    val text = "Family <strong>support</strong>\nFriends & neighbours"
    val request = request().let { request ->
      request.copy(
        answers = request.answers.map { answer ->
          when (answer.questionId) {
            UUID.fromString("dd720000-0000-4000-8000-000000000014") -> answer.copy(possibleAnswerId = UUID.fromString("dd780000-0000-4000-8000-000000000107"))
            UUID.fromString("dd720000-0000-4000-8000-000000000001") -> answer.copy(possibleAnswerId = UUID.fromString("dd740000-0000-4000-8000-000000000001"))
            else -> answer
          }
        } + DttAnswerRequest(textQuestion, freeText = text),
      )
    }
    val submission = post(request).expectStatus().isCreated.expectBody<DttSubmissionResponse>().returnResult().responseBody!!
    val before = submissionSnapshot()
    val structure = getCheckAnswers().expectBody<DttCheckAnswersBffDto>().returnResult().responseBody!!

    val response = getSubmission(submission.id).expectStatus().isOk.expectBody<DttSubmissionBffDto>().returnResult().responseBody!!

    response.submissionId shouldBe submission.id
    response.versionId shouldBe versionId
    response.title shouldBe "Survey Answers"
    response.heading shouldBe "Survey Answers"
    response.pageTitle shouldBe "Survey Answers"
    response.summaryLists.map { it.title } shouldBe structure.summaryLists.map { it.title }
    response.summaryLists.map { group -> group.rows.map { it.questionId to it.key.text } } shouldBe
      structure.summaryLists.map { group -> group.rows.map { it.questionId to it.key.text } }
    response.summaryLists.first().rows.first().value.text shouldBe "7"
    response.summaryLists.first().rows.last().value.text shouldBe "Not provided"
    response.summaryLists[4].rows.first().value.text shouldBe "No"
    response.summaryLists[4].rows[1].value.text shouldBe "Yes"
    response.summaryLists[5].rows.single().value.text shouldBe text
    getSubmission(submission.id).expectStatus().isOk.expectBody()
      .jsonPath("$.scores").doesNotExist()
      .jsonPath("$.summaryLists[0].rows[0].key.text").isEqualTo("How good is your emotional wellbeing?")
      .jsonPath("$.summaryLists[0].rows[0].value.text").isEqualTo("7")
      .jsonPath("$.summaryLists[5].rows[0].value.text").isEqualTo(text)
      .jsonPath("$.summaryLists[5].rows[0].value.html").doesNotExist()
      .jsonPath("$.summaryLists[0].rows[0].key.html").doesNotExist()
      .jsonPath("$.summaryLists[0].rows[0].actions").doesNotExist()
    submissionSnapshot() shouldBe before
  }

  @Test
  fun `retrieves answers from the requested submission`() {
    val first = post(request()).expectStatus().isCreated.expectBody<DttSubmissionResponse>().returnResult().responseBody!!
    val second = post(request(choiceOrder = 2)).expectStatus().isCreated.expectBody<DttSubmissionResponse>().returnResult().responseBody!!

    val response = getSubmission(second.id, referralId.toString()).expectStatus().isOk.expectBody<DttSubmissionBffDto>().returnResult().responseBody!!
    response.submissionId shouldBe second.id
    response.summaryLists.first().rows.first().value.text shouldBe "1"
    response.summaryLists[4].rows.first().value.text shouldBe "No"
    getSubmission(first.id).expectStatus().isOk.expectBody()
      .jsonPath("$.submissionId").isEqualTo(first.id.toString())
      .jsonPath("$.summaryLists[0].rows[0].value.text").isEqualTo("0")
      .jsonPath("$.summaryLists[4].rows[0].value.text").isEqualTo("Yes")
  }

  @Test
  fun `retrieves a submission using its original version after a newer version is activated`() {
    val submission = post(request()).expectStatus().isCreated.expectBody<DttSubmissionResponse>().returnResult().responseBody!!
    jdbc.update("INSERT INTO reference_dtt_version (id, active_from) VALUES (?, CURRENT_DATE)", futureVersionId)

    val response = getSubmission(submission.id).expectStatus().isOk.expectBody<DttSubmissionBffDto>().returnResult().responseBody!!

    response.versionId shouldBe versionId
    response.summaryLists.map { it.rows.size } shouldBe listOf(6, 5, 12, 1, 12, 1, 12, 1)
    response.summaryLists.first().rows.first().value.text shouldBe "0"
  }

  @Test
  fun `submission answers require authorization and a submission belonging to the referral`() {
    val submission = post(request()).expectStatus().isCreated.expectBody<DttSubmissionResponse>().returnResult().responseBody!!
    val otherReferral = referralHelper.createReferral(
      person = referralHelper.createPerson(identifier = "X654321"),
      referenceNumber = "XY5678ZZ",
      submittedBy = referralHelper.ensureReferralUser(),
    )

    assertUnauthorized(GET, submissionUri(submission.id))
    assertForbiddenWrongRole(GET, submissionUri(submission.id))
    assertNotFound(GET, submissionUri(UUID.randomUUID()))
    assertNotFound(GET, submissionUri(submission.id, "ZZ9999ZZ"))
    assertNotFound(GET, submissionUri(submission.id, otherReferral.referenceNumber!!))
  }

  @Test
  fun `retrieves submission answers without depending on scoring rules`() {
    val submission = post(request()).expectStatus().isCreated.expectBody<DttSubmissionResponse>().returnResult().responseBody!!
    val choiceId = request().answers.first().possibleAnswerId!!
    val temporaryChoiceId = UUID.randomUUID()
    jdbc.update("UPDATE reference_dtt_answer_score SET possible_answer_id = ? WHERE possible_answer_id = ?", temporaryChoiceId, choiceId) shouldBe 1
    try {
      getSubmission(submission.id).expectStatus().isOk.expectBody()
        .jsonPath("$.summaryLists[0].rows[0].value.text").isEqualTo("0")
        .jsonPath("$.scores").doesNotExist()
    } finally {
      jdbc.update("UPDATE reference_dtt_answer_score SET possible_answer_id = ? WHERE possible_answer_id = ?", choiceId, temporaryChoiceId)
    }
  }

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

    assertThat(group.groupName).isEqualTo("Quality of life")
    assertThat(group.description).isEqualTo("Based on John Smith's responses, enter a score between 0 to 10 for how they are feeling today, where 0 means very poor and 10 means very good.")
    assertThat(group.previous).isNull()
    assertThat(group.next).isEqualTo(2)
    assertThat(group.questions).hasSize(6)
    val firstQuestion = group.questions.first()
    assertThat(firstQuestion.id).isEqualTo(UUID.fromString("dd720000-0000-4000-8000-000000000014"))
    assertThat(firstQuestion.possibleAnswers.map { it.value }).containsExactlyElementsOf((0..10).map { it.toString() })
  }

  @Test
  fun `should return the last JCS question group with no next page`() {
    val group = webTestClient.get()
      .uri("/bff/referral/$referralReference/report/jcs/questions/8")
      .headers(setAuthorisation())
      .exchange()
      .expectStatus().isOk
      .expectBody<QuestionGroupBffDto>()
      .returnResult().responseBody!!

    assertThat(group.groupName).isEqualTo("Community capital strengths")
    assertThat(group.previous).isEqualTo(7)
    assertThat(group.next).isNull()
    assertThat(group.questions).hasSize(1)
  }

  @Test
  fun `should return the previous and next JCS question groups for a middle group`() {
    val group = webTestClient.get()
      .uri("/bff/referral/$referralReference/report/jcs/questions/6")
      .headers(setAuthorisation())
      .exchange()
      .expectStatus().isOk
      .expectBody<QuestionGroupBffDto>()
      .returnResult().responseBody!!

    assertThat(group.groupName).isEqualTo("Social capital strengths")
    assertThat(group.previous).isEqualTo(5)
    assertThat(group.next).isEqualTo(7)
  }

  @Test
  fun `should return not found for an unknown JCS question group ordinal`() {
    assertNotFound(GET, "/bff/referral/$referralReference/report/jcs/questions/99")
  }

  @Test
  fun `question group accepts a missing error message`() {
    val questionId = UUID.fromString("dd720000-0000-4000-8000-000000000001")
    val originalMessage = jdbc.queryForObject<String>("SELECT error_message FROM reference_dtt_question WHERE id = ?", questionId)
    jdbc.update("UPDATE reference_dtt_question SET error_message = NULL WHERE id = ?", questionId) shouldBe 1
    try {
      val group = webTestClient.get()
        .uri("/bff/referral/$referralReference/report/jcs/questions/5")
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
  fun `returns ordered check answers questions for the current version without creating a submission`() {
    jdbc.update("INSERT INTO reference_dtt_version (id, active_from) VALUES (?, CURRENT_DATE + 1)", futureVersionId)
    val response = getCheckAnswers().expectStatus().isOk.expectBody<DttCheckAnswersBffDto>().returnResult().responseBody!!

    response.versionId shouldBe versionId
    response.summaryLists.map { it.title } shouldBe listOf("Quality of life", "Wellbeing", "Personal capital statements", "Personal capital strengths", "Social capital statements", "Social capital strengths", "Community capital statements", "Community capital strengths")
    val rows = response.summaryLists.flatMap { it.rows }
    val questionNumbers = buildList {
      addAll(14..37)
      addAll(1..13)
      addAll(38..50)
    }
    rows.map { it.questionId } shouldBe questionNumbers.map {
      UUID.fromString("dd720000-0000-4000-8000-${it.toString().padStart(12, '0')}")
    }
    rows.map { it.key.text } shouldBe listOf(
      "How good is your emotional wellbeing?",
      "How good is your physical or mental health?",
      "How would you rate your overall quality of life?",
      "How would you rate your overall quality of housing?",
      "How would you rate your support network?",
      "Quality of life comment",
      "Overall, how satisfied are you with your life nowadays?",
      "Overall, to what extent do you feel the things you do in your life are worthwhile?",
      "Overall, how happy did you feel yesterday?",
      "Overall, how anxious did you feel yesterday?",
      "Wellbeing comment",
      "I have enough energy to complete my daily tasks",
      "In general, I am happy with my life",
      "I can engage in physical exercise that is appropriate for me",
      "I need help addressing problems in my physical or mental health",
      "I take full responsibility for my actions",
      "I feel safe at home",
      "I have difficulties managing debt",
      "I need professional help to fulfil basic daily tasks (e.g., cleaning my home, getting to appointments)",
      "There are more important things in life for me than drinking or using drugs",
      "I regard my life as fulfilling",
      "I have used alcohol and/or illicit drugs problematically in the last 3 months",
      "I need help around my drinking or drug use",
      "What do you see as your main strengths in terms of your personal skills, qualities, knowledge and experience?",
      "I am happy with my social life",
      "I have a special person that I can share my joys and sorrows with",
      "I am in a relationship that makes me feel unsafe",
      "I need professional help with relationships",
      "I feel isolated",
      "I am satisfied with my involvement with my family",
      "I get the emotional help and support I need from my family",
      "My family are a barrier to my wellbeing",
      "I need support in improving my family relationships",
      "I get lots of support from my friends",
      "I have lots of close friends",
      "My friends are a barrier to my goals and ambitions",
      "What do you see as your main strengths in terms of your social networks and supports that will help you?",
      "I know a lot of people in my community",
      "I do structured activities in my neighbourhood at least once a week",
      "I have been involved in work, training, education or volunteering in the last three months",
      "I need help with managing my money",
      "I am proud to be a part of the community I live in",
      "I belong to a number of groups in my local community",
      "I have been homeless or at risk of being homeless in the last three months",
      "I need professional support to achieve stable housing",
      "I am happy dealing with a range of professional people",
      "I have access to opportunities for career development",
      "I am registered with a GP or dentist",
      "I need (additional) support from (at least one of) housing services, education services, employment services or legal services",
      "What do you see as your main strengths in terms of your memberships of groups and societies?",
    )
    response.summaryLists.map { it.rows.size } shouldBe listOf(6, 5, 12, 1, 12, 1, 12, 1)
    jdbc.queryForObject<Int>("SELECT COUNT(*) FROM dtt_submission WHERE referral_id = ?", referralId) shouldBe 0

    getCheckAnswers().expectStatus().isOk.expectBody()
      .jsonPath("$.summaryLists[0].rows[0].key.text").isEqualTo("How good is your emotional wellbeing?")
      .jsonPath("$.summaryLists[0].rows[0].questionId").isEqualTo(rows.first().questionId.toString())
      .jsonPath("$.summaryLists[0].rows[0].value").doesNotExist()
      .jsonPath("$.summaryLists[0].rows[0].key.html").doesNotExist()
  }

  @Test
  fun `uses questions from the most recent active version in reference order`() {
    val activeVersionId = UUID.randomUUID()
    val firstGroupId = UUID.randomUUID()
    val secondGroupId = UUID.randomUUID()
    val firstQuestionId = UUID.randomUUID()
    val secondQuestionId = UUID.randomUUID()
    val thirdQuestionId = UUID.randomUUID()
    try {
      jdbc.update("INSERT INTO reference_dtt_version (id, active_from) VALUES (?, CURRENT_DATE)", activeVersionId)
      jdbc.update("INSERT INTO reference_dtt_version (id, active_from) VALUES (?, CURRENT_DATE + 1)", futureVersionId)
      jdbc.update("INSERT INTO reference_dtt_question_group (id, version_id, title, order_number) VALUES (?, ?, 'Second group', 2)", secondGroupId, activeVersionId)
      jdbc.update("INSERT INTO reference_dtt_question_group (id, version_id, title, order_number) VALUES (?, ?, 'First group', 1)", firstGroupId, activeVersionId)
      jdbc.update("INSERT INTO reference_dtt_question (id, group_id, text, order_number, answer_type) VALUES (?, ?, 'Second question', 2, 'FREE_TEXT')", secondQuestionId, firstGroupId)
      jdbc.update("INSERT INTO reference_dtt_question (id, group_id, text, order_number, answer_type) VALUES (?, ?, 'First question', 1, 'FREE_TEXT')", firstQuestionId, firstGroupId)
      jdbc.update("INSERT INTO reference_dtt_question (id, group_id, text, order_number, answer_type) VALUES (?, ?, 'Third question', 1, 'FREE_TEXT')", thirdQuestionId, secondGroupId)

      val response = getCheckAnswers().expectStatus().isOk.expectBody<DttCheckAnswersBffDto>().returnResult().responseBody!!
      response.versionId shouldBe activeVersionId
      response.summaryLists.map { it.title } shouldBe listOf("First group", "Second group")
      response.summaryLists.map { list -> list.rows.map { it.questionId to it.key.text } } shouldBe listOf(
        listOf(firstQuestionId to "First question", secondQuestionId to "Second question"),
        listOf(thirdQuestionId to "Third question"),
      )
    } finally {
      jdbc.update("DELETE FROM reference_dtt_question WHERE group_id IN (?, ?)", firstGroupId, secondGroupId)
      jdbc.update("DELETE FROM reference_dtt_question_group WHERE version_id = ?", activeVersionId)
      jdbc.update("DELETE FROM reference_dtt_version WHERE id = ?", activeVersionId)
    }
  }

  @Test
  fun `check answers requires authorization and an existing referral`() {
    val checkAnswersUri = "/bff/referral/$referralReference/report/jcs/check-answers"
    assertUnauthorized(GET, checkAnswersUri)
    assertForbiddenWrongRole(GET, checkAnswersUri)
    assertNotFound(GET, "/bff/referral/ZZ9999ZZ/report/jcs/check-answers")
  }

  @Test
  fun `returns DTT report submissions ordered by newest first`() {
    val olderSubmissionId = UUID.randomUUID()
    val newerSubmissionId = UUID.randomUUID()
    jdbc.update(
      "INSERT INTO dtt_submission (id, referral_id, version_id, created_at, created_by) VALUES (?, ?, ?, TIMESTAMP '2026-01-01 10:00:00+00', 'test-user')",
      olderSubmissionId,
      referralId,
      versionId,
    )
    jdbc.update(
      "INSERT INTO dtt_submission (id, referral_id, version_id, created_at, created_by) VALUES (?, ?, ?, TIMESTAMP '2026-02-01 10:00:00+00', 'test-user')",
      newerSubmissionId,
      referralId,
      versionId,
    )

    val response = webTestClient.get()
      .uri("/bff/referral/$referralReference/reports")
      .headers(setAuthorisation())
      .exchange()
      .expectStatus().isOk
      .expectBody<ReportBffResponse>()
      .returnResult().responseBody!!

    response.reports.map { it.id } shouldBe listOf(newerSubmissionId, olderSubmissionId)
    response.reports.map { it.type } shouldBe listOf("Justice Capital Survey", "Justice Capital Survey")
  }

  @Test
  fun `returns an empty reports list when the referral has no submissions`() {
    val response = webTestClient.get()
      .uri("/bff/referral/$referralReference/reports")
      .headers(setAuthorisation())
      .exchange()
      .expectStatus().isOk
      .expectBody<ReportBffResponse>()
      .returnResult().responseBody!!

    response.reports shouldBe emptyList()
  }

  @Test
  fun `reports endpoint requires authorization and an existing referral`() {
    val reportsUri = "/bff/referral/$referralReference/reports"
    assertUnauthorized(GET, reportsUri)
    assertForbiddenWrongRole(GET, reportsUri)
    assertNotFound(GET, "/bff/referral/ZZ9999ZZ/reports")
  }

  @Test
  fun `saves complete answers for the latest active version`() {
    jdbc.update("INSERT INTO reference_dtt_version (id, active_from) VALUES (?, CURRENT_DATE + 1)", futureVersionId)
    val textQuestion = UUID.fromString("dd720000-0000-4000-8000-000000000013")
    val request = request().let { it.copy(answers = it.answers + DttAnswerRequest(textQuestion, freeText = "Family support")) }
    val response = post(request).expectStatus().isCreated.expectBody<DttSubmissionResponse>().returnResult().responseBody!!

    response.versionId shouldBe versionId
    jdbc.queryForObject<String>("SELECT created_by FROM dtt_submission WHERE id = ? AND referral_id = ?", response.id, referralId) shouldBe "test-user"
    jdbc.queryForObject<Int>("SELECT COUNT(*) FROM dtt_submitted_multiple_choice_answer WHERE submission_id = ?", response.id) shouldBe 45
    jdbc.queryForObject<String>("SELECT free_text FROM dtt_submitted_free_text_answer WHERE submission_id = ?", response.id) shouldBe "Family support"
    val savedChoiceIds = jdbc.queryForList<UUID>(
      "SELECT possible_answer_id FROM dtt_submitted_multiple_choice_answer WHERE submission_id = ?",
      response.id,
    )
    savedChoiceIds.toSet() shouldBe request.answers.mapNotNull { it.possibleAnswerId }.toSet()
    val areas = jdbc.queryForList<UUID>(
      "SELECT answer_area_id FROM dtt_submission_score WHERE submission_id = ?",
      response.id,
    )
    areas.toSet() shouldBe setOf(
      UUID.fromString("dd750000-0000-4000-8000-000000000001"),
      UUID.fromString("dd750000-0000-4000-8000-000000000002"),
      UUID.fromString("dd750000-0000-4000-8000-000000000003"),
      UUID.fromString("dd750000-0000-4000-8000-000000000004"),
      UUID.fromString("dd750000-0000-4000-8000-000000000005"),
      UUID.fromString("dd750000-0000-4000-8000-000000000006"),
      UUID.fromString("dd750000-0000-4000-8000-000000000007"),
      UUID.fromString("dd750000-0000-4000-8000-000000000008"),
      UUID.fromString("dd750000-0000-4000-8000-000000000009"),
      UUID.fromString("dd750000-0000-4000-8000-00000000000a"),
      UUID.fromString("dd750000-0000-4000-8000-00000000000b"),
    )
  }

  @Test
  fun `saves one score entry for each selected answer area`() {
    val request = request()
    val no = UUID.fromString("dd740000-0000-4000-8000-000000000001")
    val socialAnswers = request.answers.drop(21)
    val mixed = request.copy(
      answers = buildList {
        addAll(request.answers.take(21))
        add(socialAnswers.first().copy(possibleAnswerId = no))
        addAll(socialAnswers.drop(1))
      },
    )
    val response = post(mixed).expectStatus().isCreated.expectBody<DttSubmissionResponse>().returnResult().responseBody!!

    val areas = jdbc.queryForList<UUID>(
      "SELECT answer_area_id FROM dtt_submission_score WHERE submission_id = ?",
      response.id,
    )
    areas.size shouldBe 11
    areas.toSet() shouldBe setOf(
      UUID.fromString("dd750000-0000-4000-8000-000000000001"),
      UUID.fromString("dd750000-0000-4000-8000-000000000002"),
      UUID.fromString("dd750000-0000-4000-8000-000000000003"),
      UUID.fromString("dd750000-0000-4000-8000-000000000004"),
      UUID.fromString("dd750000-0000-4000-8000-000000000005"),
      UUID.fromString("dd750000-0000-4000-8000-000000000006"),
      UUID.fromString("dd750000-0000-4000-8000-000000000007"),
      UUID.fromString("dd750000-0000-4000-8000-000000000008"),
      UUID.fromString("dd750000-0000-4000-8000-000000000009"),
      UUID.fromString("dd750000-0000-4000-8000-00000000000a"),
      UUID.fromString("dd750000-0000-4000-8000-00000000000b"),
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
      jdbc.queryForObject<Int>("SELECT COUNT(*) FROM dtt_submission WHERE referral_id = ?", referralId) shouldBe 0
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
    jdbc.queryForObject<Int>("SELECT COUNT(*) FROM dtt_submission WHERE referral_id = ?", referralId) shouldBe 0
  }

  @Test
  fun `allows optional text to be omitted and multiple submissions`() {
    val request = request()
    post(request).expectStatus().isCreated
    post(request).expectStatus().isCreated
    jdbc.queryForObject<Int>("SELECT COUNT(*) FROM dtt_submission WHERE referral_id = ?", referralId) shouldBe 2
  }

  @Test
  fun `rejects a version superseded by a newer active version`() {
    jdbc.update("INSERT INTO reference_dtt_version (id, active_from) VALUES (?, CURRENT_DATE)", futureVersionId)
    post(request()).expectStatus().isBadRequest
    jdbc.queryForObject<Int>("SELECT COUNT(*) FROM dtt_submission WHERE referral_id = ?", referralId) shouldBe 0
  }

  @Test
  fun `requires authorisation and an existing referral`() {
    assertUnauthorized(POST, uri)
    assertForbiddenWrongRole(POST, uri, request())
    webTestClient.post().uri("/referral/ZZ9999ZZ/dtt/submissions").headers(setAuthorisation())
      .bodyValue(request()).exchange().expectStatus().isNotFound
  }
}
