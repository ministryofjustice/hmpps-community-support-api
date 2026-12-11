package uk.gov.justice.digital.hmpps.communitysupportapi.dto

import io.kotest.assertions.throwables.shouldThrow
import org.junit.jupiter.api.Test
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.ReferralNoteOrNonContactSessionRow
import java.time.LocalDateTime
import java.util.UUID

class ReferralNotesBffResponseDtoTest {
  @Test
  fun `rejects an unknown note type instead of silently assigning one`() {
    val row = object : ReferralNoteOrNonContactSessionRow {
      override val id: UUID = UUID.randomUUID()
      override val noteType: String = "UNKNOWN"
      override val createdAt: LocalDateTime = LocalDateTime.of(2026, 1, 5, 12, 0)
      override val createdBy: String = "Author"
      override val title: String = "Title"
      override val details: String = "Details"
    }

    shouldThrow<IllegalArgumentException> { ReferralNoteOrNonContactSessionDto.from(row) }
  }
}
