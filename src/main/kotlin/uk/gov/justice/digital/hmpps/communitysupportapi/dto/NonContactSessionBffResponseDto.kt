package uk.gov.justice.digital.hmpps.communitysupportapi.dto

import uk.gov.justice.digital.hmpps.communitysupportapi.entity.ReferralNonContactSession

data class NonContactSessionBffResponseDto(
  val pageTitle: String,
  val heading: String,
  val backLink: GovukFrontendBackLink,
  val summaryList: GovukFrontendSummaryList,
) {
  companion object {
    fun from(session: ReferralNonContactSession, author: UserDto, caseIdentifier: String, pathways: List<String>): NonContactSessionBffResponseDto = NonContactSessionBffResponseDto(
      pageTitle = "Non-contact activity details",
      heading = "Non-contact activity details",
      backLink = GovukFrontendBackLink(href = "/referral/$caseIdentifier/notes"),
      summaryList = noteDetailsSummaryList(
        type = "Non-contact activity note",
        createdAt = session.createdAt,
        authorName = author.fullName,
        pathways = pathways,
        titleLabel = "Activity title",
        title = session.title,
        detailsLabel = "Activity details",
        details = session.details,
      ),
    )
  }
}
