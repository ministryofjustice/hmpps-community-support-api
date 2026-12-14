package uk.gov.justice.digital.hmpps.communitysupportapi.dto

import uk.gov.justice.digital.hmpps.communitysupportapi.entity.DttQuestionAnswerType
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.ReferenceDttQuestion
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.ReferenceDttQuestionGroup
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.ReferenceDttQuestionPossibleAnswer
import java.util.UUID

data class QuestionGroupBffDto(
  val id: UUID,
  val ordinal: Int,
  val size: Int,
  val groupName: String,
  val description: String?,
  val questions: List<Question>,
) {
  data class Question(
    val text: String,
    val hint: String?,
    val errorMessage: String?,
    val orderNumber: Int,
    val answerType: DttQuestionAnswerType,
    val questionId: UUID,
    val possibleAnswers: List<PossibleAnswer>,
  )

  data class PossibleAnswer(
    val id: UUID,
    val value: String,
    val orderNumber: Int,
  )

  companion object {
    fun from(group: ReferenceDttQuestionGroup, groupCount: Int): QuestionGroupBffDto = QuestionGroupBffDto(
      id = group.id,
      ordinal = group.orderNumber,
      size = groupCount,
      groupName = group.title,
      description = group.description,
      questions = group.questions.sortedBy { it.orderNumber }.map { it.toDto() },
    )
  }
}

private fun ReferenceDttQuestion.toDto(): QuestionGroupBffDto.Question = QuestionGroupBffDto.Question(
  text = text,
  hint = hint,
  errorMessage = errorMessage,
  orderNumber = orderNumber,
  answerType = answerType,
  questionId = id,
  possibleAnswers = possibleAnswers.sortedBy { it.orderNumber }.map { it.toDto() },
)

private fun ReferenceDttQuestionPossibleAnswer.toDto(): QuestionGroupBffDto.PossibleAnswer = QuestionGroupBffDto.PossibleAnswer(
  id = id,
  value = value,
  orderNumber = orderNumber,
)
