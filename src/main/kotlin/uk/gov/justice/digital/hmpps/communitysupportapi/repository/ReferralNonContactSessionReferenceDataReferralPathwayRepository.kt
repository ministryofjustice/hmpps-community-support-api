package uk.gov.justice.digital.hmpps.communitysupportapi.repository

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.ReferenceDataReferralPathway
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.ReferralNonContactSessionReferenceDataReferralPathway
import java.util.UUID

interface ReferralNonContactSessionReferenceDataReferralPathwayRepository : JpaRepository<ReferralNonContactSessionReferenceDataReferralPathway, UUID> {
  fun findAllByReferralNonContactSessionId(referralNonContactSessionId: UUID): List<ReferralNonContactSessionReferenceDataReferralPathway>

  @Query(
    """
    select distinct pathway from ReferralNonContactSessionReferenceDataReferralPathway link
    join link.referenceDataReferralPathway pathway
    where link.referralNonContactSessionId = :sessionId
    order by pathway.displayOrder, pathway.id
    """,
  )
  fun findPathwaysBySessionId(sessionId: UUID): List<ReferenceDataReferralPathway>
}
