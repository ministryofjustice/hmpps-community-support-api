package uk.gov.justice.digital.hmpps.communitysupportapi.dto

import org.springframework.web.util.HtmlUtils.htmlEscape
import uk.gov.justice.digital.hmpps.communitysupportapi.util.SHORT_DATE_TIME_FORMAT
import java.time.OffsetDateTime

internal fun noteDetailsSummaryList(
  type: String,
  createdAt: OffsetDateTime,
  authorName: String,
  pathways: List<String>,
  titleLabel: String,
  title: String,
  detailsLabel: String,
  details: String,
): GovukFrontendSummaryList = GovukFrontendSummaryList(
  rows = buildList {
    add(noteDetailsRow("Type of note", GovukFrontendSummaryListContent(text = type)))
    add(noteDetailsRow("Added on", GovukFrontendSummaryListContent(text = createdAt.format(SHORT_DATE_TIME_FORMAT))))
    add(noteDetailsRow("Added by", GovukFrontendSummaryListContent(text = authorName)))
    if (pathways.isNotEmpty()) {
      val label = if (pathways.size == 1) "Related pathway" else "Related pathways"
      add(noteDetailsRow(label, GovukFrontendSummaryListContent(html = pathways.joinToString("<br>") { htmlEscape(it) })))
    }
    add(noteDetailsRow(titleLabel, GovukFrontendSummaryListContent(text = title)))
    add(
      noteDetailsRow(
        detailsLabel,
        GovukFrontendSummaryListContent(
          html = htmlEscape(details).replace("\r\n", "\n").replace("\r", "\n").replace("\n", "<br>"),
        ),
      ),
    )
  },
)

private fun noteDetailsRow(label: String, value: GovukFrontendSummaryListContent): GovukFrontendSummaryListRow = GovukFrontendSummaryListRow(
  key = GovukFrontendSummaryListContent(text = label),
  value = value,
)
