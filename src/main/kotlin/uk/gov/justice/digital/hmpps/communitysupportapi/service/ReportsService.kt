package uk.gov.justice.digital.hmpps.communitysupportapi.service


import org.springframework.stereotype.Service
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.DttQuestionAnswerType
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.ReferenceDttQuestion
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.ReferenceDttQuestionGroup
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.ReferenceDttQuestionPossibleAnswer
import java.util.UUID

@Service
class ReportsService {

  fun getQuestionGroup(): ReferenceDttQuestionGroup {
    val versionId = UUID.fromString("dd700000-0000-4000-8000-000000000001")
    val groupId = UUID.fromString("dd710000-0000-4000-8000-000000000001")
    val questionId = UUID.fromString("dd720000-0000-4000-8000-000000000001")

    return ReferenceDttQuestionGroup(
      id = groupId,
      versionId = versionId,
      title = "Social capital statements",
      description = "Answer yes or no based on {{ fullName }}'s answers",
      orderNumber = 1,
      questions = mutableListOf(
        ReferenceDttQuestion(
          id = questionId,
          groupId = groupId,
          text = "I am happy with my social life",
          hint = null,
          errorMessage = "Select yes if they are happy with their social life",
          orderNumber = 1,
          answerType = DttQuestionAnswerType.CHOICE,
          possibleAnswers = mutableListOf(
            ReferenceDttQuestionPossibleAnswer(
              id = UUID.fromString("dd730000-0000-4000-8000-000000000001"),
              questionId = questionId,
              value = "Yes",
              orderNumber = 1,
            ),
            ReferenceDttQuestionPossibleAnswer(
              id = UUID.fromString("dd740000-0000-4000-8000-000000000001"),
              questionId = questionId,
              value = "No",
              orderNumber = 2,
            ),
          ),
        ),
      ),
    )
  }
}
