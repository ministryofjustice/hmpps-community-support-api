package uk.gov.justice.digital.hmpps.communitysupportapi.dto

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import uk.gov.justice.digital.hmpps.communitysupportapi.testdata.factory.ReferralNotesFactory
import uk.gov.justice.digital.hmpps.communitysupportapi.util.isEmailAddress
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

  @ParameterizedTest
  @ValueSource(strings = ["alex@example.com", "Alex.Smith+notes@example.gov.uk", "a_b-c@example.com"])
  fun `shared email rule accepts assignment email formats`(email: String) {
    email.isEmailAddress() shouldBe true
  }

  private fun responseFor(username: String): CaseNoteBffResponseDto = CaseNoteBffResponseDto.from(
    ReferralNotesFactory().create(),
    UserDto(UUID.randomUUID(), "author-id", username, "auth", "Alex & Smith"),
    "AB1234CD",
  )
}
