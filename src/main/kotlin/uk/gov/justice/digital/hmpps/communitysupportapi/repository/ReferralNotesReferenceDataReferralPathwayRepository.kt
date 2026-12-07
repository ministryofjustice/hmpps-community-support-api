package uk.gov.justice.digital.hmpps.communitysupportapi.repository

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.ReferenceDataReferralPathway
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.ReferralNotesReferenceDataReferralPathway
import java.util.UUID

interface ReferralNotesReferenceDataReferralPathwayRepository : JpaRepository<ReferralNotesReferenceDataReferralPathway, UUID> {
  fun findAllByReferralNoteId(referralNoteId: UUID): List<ReferralNotesReferenceDataReferralPathway>

  @Query(
    """
    select distinct pathway from ReferralNotesReferenceDataReferralPathway link
    join link.referenceDataReferralPathway pathway
    where link.referralNoteId = :noteId
    order by pathway.displayOrder, pathway.id
    """,
  )
  fun findPathwaysByNoteId(noteId: UUID): List<ReferenceDataReferralPathway>
}
