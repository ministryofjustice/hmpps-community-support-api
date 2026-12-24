package uk.gov.justice.digital.hmpps.communitysupportapi.service

import jakarta.validation.ValidationException
import org.springframework.stereotype.Component
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.DttAnswerRequest
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.DttCheckAnswersBffDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.DttSubmissionBffDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.DttSubmissionRequest
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.DttSubmissionResponse
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.JcsStartBffDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.QuestionGroupBffDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.ReportBffResponse
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.ReportContent
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.DttQuestionAnswerType
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.DttSubmission
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.DttSubmissionScore
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.DttSubmittedFreeTextAnswer
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.DttSubmittedMultipleChoiceAnswer
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.ReferenceDttVersion
import uk.gov.justice.digital.hmpps.communitysupportapi.exception.NotFoundException
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.DttSubmissionRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.PersonRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.ReferenceDttVersionRepository
import java.time.Clock
import java.time.LocalDate
import java.time.OffsetDateTime
import java.util.UUID

@Service
class DttService(
  private val referralLookupService: ReferralLookupService,
  private val versionSelector: DttVersionSelector,
  private val submitter: DttSubmitter,
  private val personRepository: PersonRepository,
  private val submissions: DttSubmissionRepository,
) {
  @Transactional(readOnly = true)
  fun getStartJcsReportPageDetails(caseReference: String): JcsStartBffDto {
    val referral = referralLookupService.findByCaseIdentifier(caseReference)
    val person = personRepository.findById(referral.personId)
      .orElseThrow { NotFoundException("Person not found for referral ${referral.referenceNumber}") }

    return JcsStartBffDto(firstName = person.firstName)
  }

  @Transactional(readOnly = true)
  fun getQuestionGroup(caseReference: String, ordinal: Int): QuestionGroupBffDto {
    val referral = referralLookupService.findByCaseIdentifier(caseReference)
    val person = personRepository.findById(referral.personId)
      .orElseThrow { NotFoundException("Person not found for referral ${referral.referenceNumber}") }
    val fullName = "${person.firstName} ${person.lastName}"
    val groups = versionSelector.currentVersion().groups
    val group = groups.firstOrNull { it.orderNumber == ordinal }
      ?: throw NotFoundException("No JCS question group found for ordinal $ordinal")
    val next = groups.filter { it.orderNumber > ordinal }.minOfOrNull { it.orderNumber }
    val previous = groups.filter { it.orderNumber < ordinal }.maxOfOrNull { it.orderNumber }
    return QuestionGroupBffDto.from(group, next, previous, fullName)
  }

  @Transactional(readOnly = true)
  fun checkAnswers(caseReference: String): DttCheckAnswersBffDto {
    referralLookupService.findByCaseIdentifier(caseReference)
    return DttCheckAnswersBffDto.from(versionSelector.currentVersion())
  }

  @Transactional(readOnly = true)
  fun getSubmission(caseReference: String, submissionId: UUID): DttSubmissionBffDto {
    val referral = referralLookupService.findByCaseIdentifier(caseReference)
    val submission = submissions.findByIdAndReferralId(submissionId, referral.id)
      ?: throw NotFoundException("DTT submission $submissionId not found for referral $caseReference")
    val version = checkNotNull(submission.version) { "Missing version for DTT submission $submissionId" }
    val choices = submission.multipleChoiceAnswers.map {
      checkNotNull(it.selectedPossibleAnswer) { "Missing selected choice for DTT answer ${it.id}" }
    }
    val answers = choices.associate { it.questionId to it.value } +
      submission.freeTextAnswers.associate { it.questionId to it.freeText }

    return DttSubmissionBffDto.from(submission.id, version, answers)
  }

  @Transactional(readOnly = true)
  fun getReports(caseReference: String): ReportBffResponse {
    val referral = referralLookupService.findByCaseIdentifier(caseReference)
    val reports = submissions.findAllByReferralIdOrderByCreatedAtDesc(referral.id)
      .map { ReportContent(id = it.id, type = "Justice Capital Survey", createdAt = it.createdAt) }
    return ReportBffResponse(reports)
  }

  @Transactional
  fun submit(referralReference: String, request: DttSubmissionRequest, submittedBy: String): DttSubmissionResponse {
    val referral = referralLookupService.findByCaseIdentifier(referralReference)
    val version = versionSelector.currentVersion()
    if (request.versionId != version.id) throw ValidationException("DTT version is not the current active version")
    val submission = submitter.submit(referral.id, version, request.answers, submittedBy)
    return DttSubmissionResponse(submission.id, version.id)
  }
}

@Component
class DttVersionSelector(private val versions: ReferenceDttVersionRepository, private val clock: Clock) {
  fun currentVersion(): ReferenceDttVersion = versions.findFirstByActiveFromLessThanEqualOrderByActiveFromDesc(LocalDate.now(clock))
    ?: throw IllegalStateException("No active Distance Travelled Tool version")
}

@Component
class DttSubmitter(
  private val submissions: DttSubmissionRepository,
  private val clock: Clock,
) {
  fun submit(referralId: UUID, version: ReferenceDttVersion, answers: List<DttAnswerRequest>, submittedBy: String): DttSubmission {
    val questions = version.groups.flatMap { it.questions }.associateBy { it.id }
    if (questions.isEmpty()) throw IllegalStateException("Active DTT version has no questions")
    if (answers.map { it.questionId }.distinct().size != answers.size) throw ValidationException("Duplicate DTT question answers")
    val answeredIds = answers.map { it.questionId }.toSet()
    if (!questions.keys.containsAll(answeredIds)) throw ValidationException("Question does not belong to the current DTT version")
    if (questions.values.any { (it.answerType == DttQuestionAnswerType.RADIO || it.answerType == DttQuestionAnswerType.DROPDOWN) && it.id !in answeredIds }) {
      throw ValidationException("All DTT choice questions must be answered")
    }

    val id = UUID.randomUUID()
    val submission = DttSubmission(id = id, referralId = referralId, versionId = version.id, createdAt = OffsetDateTime.now(clock), createdBy = submittedBy)
    val answerAreaIds = mutableSetOf<UUID>()
    answers.forEach { answer ->
      val question = questions.getValue(answer.questionId)
      when (question.answerType) {
        DttQuestionAnswerType.RADIO, DttQuestionAnswerType.DROPDOWN -> {
          val choice = question.possibleAnswers.singleOrNull { it.id == answer.possibleAnswerId }
          if (choice == null || answer.freeText != null) throw ValidationException("Invalid choice for DTT question ${question.id}")
          val score = choice.answerScore ?: throw IllegalStateException("Missing DTT scoring rule for choice ${choice.id}")
          answerAreaIds.add(score.answerAreaId)
          submission.multipleChoiceAnswers.add(DttSubmittedMultipleChoiceAnswer(id = UUID.randomUUID(), submissionId = id, selectedPossibleAnswerId = choice.id))
        }
        DttQuestionAnswerType.FREE_TEXT -> {
          if (answer.freeText.isNullOrBlank() || answer.possibleAnswerId != null) throw ValidationException("Invalid text for DTT question ${question.id}")
          submission.freeTextAnswers.add(DttSubmittedFreeTextAnswer(id = UUID.randomUUID(), submissionId = id, questionId = question.id, freeText = answer.freeText))
        }
      }
    }
    answerAreaIds.forEach { areaId ->
      submission.scores.add(DttSubmissionScore(id = UUID.randomUUID(), submissionId = id, answerAreaId = areaId))
    }
    return submissions.save(submission)
  }
}
