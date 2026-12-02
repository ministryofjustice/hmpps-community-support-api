package uk.gov.justice.digital.hmpps.communitysupportapi.dto

import com.fasterxml.jackson.annotation.JsonInclude

data class GovukFrontendBackLink(
  val href: String,
  val text: String = "Back",
)

data class GovukFrontendSummaryList(
  val rows: List<GovukFrontendSummaryListRow>,
)

data class GovukFrontendSummaryListRow(
  val key: GovukFrontendSummaryListContent,
  val value: GovukFrontendSummaryListContent,
)

@JsonInclude(JsonInclude.Include.NON_NULL)
data class GovukFrontendSummaryListContent(
  val text: String? = null,
  val html: String? = null,
) {
  init {
    require((text != null) != (html != null)) { "Exactly one of text or html must be provided" }
  }
}
