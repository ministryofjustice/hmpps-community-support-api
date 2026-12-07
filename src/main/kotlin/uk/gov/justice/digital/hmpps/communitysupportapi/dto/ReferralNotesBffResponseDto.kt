package uk.gov.justice.digital.hmpps.communitysupportapi.dto

import uk.gov.justice.digital.hmpps.communitysupportapi.repository.ReferralNoteOrNonContactSessionRow
import uk.gov.justice.digital.hmpps.communitysupportapi.util.SHORT_DATE_TIME_FORMAT
import java.util.UUID

private const val DETAILS_MAX_WORDS = 40

data class ReferralNotesBffResponseDto(
  val fullName: String,
  val notesAndNonContactSessions: PageResponse<ReferralNoteOrNonContactSessionDto>,
)

enum class ReferralNoteType {
  CASE_NOTE,
  NON_CONTACT_SESSION,
}

data class ReferralNoteOrNonContactSessionDto(
  val id: UUID,
  val noteType: ReferralNoteType,
  val createdAt: String,
  val createdBy: String,
  val title: String,
  val details: String,
  val detailsTruncated: Boolean,
) {
  companion object {
    fun from(row: ReferralNoteOrNonContactSessionRow): ReferralNoteOrNonContactSessionDto {
      val truncatedDetails = row.details.truncateDetails()
      return ReferralNoteOrNonContactSessionDto(
        id = row.id,
        noteType = ReferralNoteType.valueOf(row.noteType),
        createdAt = row.createdAt.format(SHORT_DATE_TIME_FORMAT),
        createdBy = row.createdBy,
        title = row.title,
        details = truncatedDetails.text,
        detailsTruncated = truncatedDetails.truncated,
      )
    }
  }
}

private data class TruncatedDetails(val text: String, val truncated: Boolean)

private fun String.truncateDetails(): TruncatedDetails {
  val words = trim().split(Regex("\\s+"))
  return if (words.size <= DETAILS_MAX_WORDS) {
    TruncatedDetails(this, truncated = false)
  } else {
    TruncatedDetails(words.take(DETAILS_MAX_WORDS).joinToString(" "), truncated = true)
  }
}
