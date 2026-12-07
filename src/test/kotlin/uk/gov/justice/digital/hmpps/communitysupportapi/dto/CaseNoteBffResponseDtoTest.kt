package uk.gov.justice.digital.hmpps.communitysupportapi.dto

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import uk.gov.justice.digital.hmpps.communitysupportapi.testdata.factory.ReferralNotesFactory
import uk.gov.justice.digital.hmpps.communitysupportapi.util.isEmailAddress
import java.time.OffsetDateTime
import java.util.UUID

class CaseNoteBffResponseDtoTest {
  @ParameterizedTest
  @ValueSource(strings = ["", " ", "delius.author", "not@an email", "alex.smith@example.com", " alex.smith@example.com "])
  fun `always shows name only regardless of username or email`(username: String) {
    val response = responseFor(username)

    response.summaryList.rows[2].value shouldBe GovukFrontendSummaryListContent(text = "Alex & Smith")
  }

  @Test
  fun `component content requires exactly one of text and html`() {
    shouldThrow<IllegalArgumentException> { GovukFrontendSummaryListContent() }
    shouldThrow<IllegalArgumentException> { GovukFrontendSummaryListContent(text = "text", html = "html") }
    GovukFrontendSummaryListContent(text = "").text shouldBe ""
  }

  @Test
  fun `escapes pathway titles and omits the row when no pathways exist`() {
    fun summary(pathways: List<String>) = noteDetailsSummaryList(
      type = "Case note",
      createdAt = OffsetDateTime.parse("2026-12-02T11:28:00Z"),
      authorName = "Author",
      pathways = pathways,
      titleLabel = "Title",
      title = "Title",
      detailsLabel = "Details",
      details = "Details",
    )

    summary(emptyList()).rows.map { it.key.text }.filter { it?.startsWith("Related pathway") == true } shouldBe emptyList()
    summary(listOf("<Housing & support>")).rows[3].key.text shouldBe "Related pathway"
    summary(listOf("<Housing & support>")).rows[3].value shouldBe
      GovukFrontendSummaryListContent(html = "&lt;Housing &amp; support&gt;")
    summary(listOf("<Housing & support>", "Jobs")).rows[3].key.text shouldBe "Related pathways"
    summary(listOf("<Housing & support>", "Jobs")).rows[3].value shouldBe
      GovukFrontendSummaryListContent(html = "&lt;Housing &amp; support&gt;<br>Jobs")
  }

  @ParameterizedTest
  @ValueSource(strings = ["alex@example.com", "Alex.Smith+notes@example.gov.uk", "a_b-c@example.com"])
  fun `shared email rule accepts assignment email formats`(email: String) {
    email.isEmailAddress() shouldBe true
  }

  private fun responseFor(username: String): CaseNoteBffResponseDto = CaseNoteBffResponseDto.from(
    ReferralNotesFactory().create(),
    UserDto(UUID.randomUUID(), "author-id", username, "auth", "Alex & Smith"),
    "AB1234CD",
    emptyList(),
  )
}
