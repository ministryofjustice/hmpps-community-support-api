package uk.gov.justice.digital.hmpps.communitysupportapi.dto

import uk.gov.justice.digital.hmpps.communitysupportapi.entity.ReferenceDttVersion
import java.util.UUID

data class DttCheckAnswersBffDto(
  val versionId: UUID,
  val summaryLists: List<DttSummaryList>,
) {
  companion object {
    fun from(version: ReferenceDttVersion): DttCheckAnswersBffDto = DttCheckAnswersBffDto(
      versionId = version.id,
      summaryLists = version.groups.sortedBy { it.orderNumber }.map { group ->
        DttSummaryList(
          title = group.title,
          rows = group.questions.sortedBy { it.orderNumber }.map { question ->
            DttSummaryListRow(
              key = GovukFrontendSummaryListContent(text = question.text),
              questionId = question.id,
            )
          },
        )
      },
    )
  }
}

data class DttSummaryList(
  val title: String,
  val rows: List<DttSummaryListRow>,
)

data class DttSummaryListRow(
  val key: GovukFrontendSummaryListContent,
  val questionId: UUID,
)
