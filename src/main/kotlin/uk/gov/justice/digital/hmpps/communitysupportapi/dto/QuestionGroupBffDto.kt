package uk.gov.justice.digital.hmpps.communitysupportapi.dto

import uk.gov.justice.digital.hmpps.communitysupportapi.entity.DttQuestionAnswerType
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.ReferenceDttQuestion
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.ReferenceDttQuestionGroup
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.ReferenceDttQuestionPossibleAnswer
import java.util.UUID

data class QuestionGroupBffDto(
  val next: Int?,
  val previous: Int?,
  val groupName: String,
  val description: String?,
  val questions: List<Question>,
) {
  data class Question(
    val id: UUID,
    val text: String,
    val hint: String?,
    val errorMessage: String?,
    val orderNumber: Int,
    val answerType: DttQuestionAnswerType,
    val possibleAnswers: List<PossibleAnswer>,
  )

  data class PossibleAnswer(
    val id: UUID,
    val value: String,
    val orderNumber: Int,
  )

  companion object {
    fun from(group: ReferenceDttQuestionGroup, next: Int?, previous: Int?, fullName: String?): QuestionGroupBffDto = QuestionGroupBffDto(
      next = next,
      previous = previous,
      groupName = group.title,
      description = group.description?.replace("{{ fullName }}", fullName.orEmpty()),
      questions = group.questions.sortedBy { it.orderNumber }.map { it.toDto() },
    )
  }
}

private fun ReferenceDttQuestion.toDto(): QuestionGroupBffDto.Question = QuestionGroupBffDto.Question(
  id = id,
  text = text,
  hint = hint,
  errorMessage = errorMessage,
  orderNumber = orderNumber,
  answerType = answerType,
  possibleAnswers = possibleAnswers.sortedBy { it.orderNumber }.map { it.toDto() },
)

private fun ReferenceDttQuestionPossibleAnswer.toDto(): QuestionGroupBffDto.PossibleAnswer = QuestionGroupBffDto.PossibleAnswer(
  id = id,
  value = value,
  orderNumber = orderNumber,
)
