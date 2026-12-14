package uk.gov.justice.digital.hmpps.communitysupportapi.dto

import uk.gov.justice.digital.hmpps.communitysupportapi.entity.ReferralNote

data class CaseNoteBffResponseDto(
  val pageTitle: String,
  val heading: String,
  val backLink: GovukFrontendBackLink,
  val summaryList: GovukFrontendSummaryList,
) {
  companion object {
    fun from(note: ReferralNote, author: UserDto, caseIdentifier: String, pathways: List<String>): CaseNoteBffResponseDto = CaseNoteBffResponseDto(
      pageTitle = "Case note details",
      heading = "Case note details",
      backLink = GovukFrontendBackLink(href = "/referral/$caseIdentifier/notes"),
      summaryList = noteDetailsSummaryList(
        type = "Case note",
        createdAt = note.createdAt,
        authorName = author.fullName,
        pathways = pathways,
        titleLabel = "Case note title",
        title = note.title,
        detailsLabel = "Case note details",
        details = note.details,
      ).let { summaryList ->
        if (author.authSource.equals("delius", ignoreCase = true)) {
          summaryList
        } else {
          summaryList.copy(
            rows = summaryList.rows + GovukFrontendSummaryListRow(
              key = GovukFrontendSummaryListContent(text = "Email sent to probation practicioner"),
              value = GovukFrontendSummaryListContent(text = if (note.shouldNotify) "Yes" else "No"),
            ),
          )
        }
      },
    )
  }
}
