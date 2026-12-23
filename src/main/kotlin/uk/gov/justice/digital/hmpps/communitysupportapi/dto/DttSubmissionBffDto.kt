package uk.gov.justice.digital.hmpps.communitysupportapi.dto

import uk.gov.justice.digital.hmpps.communitysupportapi.entity.DttQuestionAnswerType
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.ReferenceDttVersion
import java.util.UUID

data class DttSubmissionBffDto(
  val submissionId: UUID,
  val versionId: UUID,
  val summaryLists: List<DttSubmissionSummaryList>,
  val title: String = "Survey Answers",
  val heading: String = "Survey Answers",
  val pageTitle: String = "Survey Answers",
) {
  companion object {
    fun from(
      submissionId: UUID,
      version: ReferenceDttVersion,
      answers: Map<UUID, String>,
    ): DttSubmissionBffDto = DttSubmissionBffDto(
      submissionId = submissionId,
      versionId = version.id,
      summaryLists = version.groups.sortedBy { it.orderNumber }.map { group ->
        DttSubmissionSummaryList(
          title = group.title,
          rows = group.questions.sortedBy { it.orderNumber }.map { question ->
            val answer = answers[question.id]
              ?: if (question.answerType == DttQuestionAnswerType.FREE_TEXT) {
                "Not provided"
              } else {
                error("Missing submitted answer for DTT question ${question.id}")
              }
            DttSubmissionSummaryListRow(
              key = GovukFrontendSummaryListContent(text = question.text),
              value = GovukFrontendSummaryListContent(text = answer),
              questionId = question.id,
            )
          },
        )
      },
    )
  }
}

data class DttSubmissionSummaryList(
  val title: String,
  val rows: List<DttSubmissionSummaryListRow>,
)

data class DttSubmissionSummaryListRow(
  val key: GovukFrontendSummaryListContent,
  val value: GovukFrontendSummaryListContent,
  val questionId: UUID,
)
