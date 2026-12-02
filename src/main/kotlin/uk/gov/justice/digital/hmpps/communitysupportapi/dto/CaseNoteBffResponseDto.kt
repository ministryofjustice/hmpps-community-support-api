package uk.gov.justice.digital.hmpps.communitysupportapi.dto

import org.springframework.web.util.HtmlUtils.htmlEscape
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.ReferralNote
import uk.gov.justice.digital.hmpps.communitysupportapi.util.SHORT_DATE_TIME_FORMAT

data class CaseNoteBffResponseDto(
  val pageTitle: String,
  val heading: String,
  val backLink: GovukFrontendBackLink,
  val summaryList: GovukFrontendSummaryList,
) {
  companion object {
    fun from(note: ReferralNote, author: UserDto, caseIdentifier: String): CaseNoteBffResponseDto = CaseNoteBffResponseDto(
      pageTitle = "Case note",
      heading = "Case note",
      backLink = GovukFrontendBackLink(href = "/referral/$caseIdentifier/notes"),
      summaryList = GovukFrontendSummaryList(
        rows = listOf(
          row("Type of note", GovukFrontendSummaryListContent(text = "Case note")),
          row("Added on", GovukFrontendSummaryListContent(text = note.createdAt.format(SHORT_DATE_TIME_FORMAT))),
          row("Added by", GovukFrontendSummaryListContent(text = author.fullName)),
          row("Case note title", GovukFrontendSummaryListContent(text = note.title)),
          row(
            "Case note details",
            GovukFrontendSummaryListContent(
              html = htmlEscape(note.details).replace("\r\n", "\n").replace("\r", "\n").replace("\n", "<br>"),
            ),
          ),
        ),
      ),
    )

    private fun row(label: String, value: GovukFrontendSummaryListContent): GovukFrontendSummaryListRow = GovukFrontendSummaryListRow(
      key = GovukFrontendSummaryListContent(text = label),
      value = value,
    )
  }
}
