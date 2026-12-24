package uk.gov.justice.digital.hmpps.communitysupportapi.repository

import org.springframework.data.jpa.repository.JpaRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.DttSubmission
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.ReferenceDttVersion
import java.time.LocalDate
import java.util.UUID

interface ReferenceDttVersionRepository : JpaRepository<ReferenceDttVersion, UUID> {
  fun findFirstByActiveFromLessThanEqualOrderByActiveFromDesc(activeFrom: LocalDate): ReferenceDttVersion?
}

interface DttSubmissionRepository : JpaRepository<DttSubmission, UUID> {
  fun findByIdAndReferralId(id: UUID, referralId: UUID): DttSubmission?
  fun findAllByReferralIdOrderByCreatedAtDesc(referralId: UUID): List<DttSubmission>
}
