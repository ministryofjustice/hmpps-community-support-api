package uk.gov.justice.digital.hmpps.communitysupportapi.entity

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.FetchType
import jakarta.persistence.Id
import jakarta.persistence.JoinColumn
import jakarta.persistence.OneToMany
import jakarta.persistence.Table
import java.time.LocalDate
import java.util.UUID

@Entity
@Table(name = "reference_dtt_version")
data class ReferenceDttVersion(
  @Id
  @Column(name = "id")
  val id: UUID,

  @Column(name = "active_from", nullable = false)
  val activeFrom: LocalDate,

  @OneToMany(fetch = FetchType.LAZY)
  @JoinColumn(name = "version_id", insertable = false, updatable = false)
  val groups: MutableList<ReferenceDttQuestionGroup> = mutableListOf(),

  @OneToMany(fetch = FetchType.LAZY)
  @JoinColumn(name = "version_id", insertable = false, updatable = false)
  val submissions: MutableList<DttSubmission> = mutableListOf(),
)
