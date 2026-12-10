package uk.gov.justice.digital.hmpps.communitysupportapi.entity

import jakarta.persistence.CascadeType
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.FetchType
import jakarta.persistence.Id
import jakarta.persistence.JoinColumn
import jakarta.persistence.ManyToOne
import jakarta.persistence.OneToMany
import jakarta.persistence.Table
import java.time.OffsetDateTime
import java.util.UUID

@Entity
@Table(name = "dtt_submission")
data class DttSubmission(
  @Id
  @Column(name = "id")
  val id: UUID,

  @Column(name = "referral_id", nullable = false)
  val referralId: UUID,

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "referral_id", insertable = false, updatable = false)
  val referral: Referral? = null,

  @Column(name = "version_id", nullable = false)
  val versionId: UUID,

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "version_id", insertable = false, updatable = false)
  val version: ReferenceDttVersion? = null,

  @Column(name = "created_at", nullable = false)
  val createdAt: OffsetDateTime = OffsetDateTime.now(),

  @Column(name = "created_by", nullable = false)
  val createdBy: String,

  @OneToMany(fetch = FetchType.LAZY, cascade = [CascadeType.ALL])
  @JoinColumn(name = "submission_id", insertable = false, updatable = false)
  val multipleChoiceAnswers: MutableList<DttSubmittedMultipleChoiceAnswer> = mutableListOf(),

  @OneToMany(fetch = FetchType.LAZY, cascade = [CascadeType.ALL])
  @JoinColumn(name = "submission_id", insertable = false, updatable = false)
  val freeTextAnswers: MutableList<DttSubmittedFreeTextAnswer> = mutableListOf(),

  @OneToMany(fetch = FetchType.LAZY, cascade = [CascadeType.ALL])
  @JoinColumn(name = "submission_id", insertable = false, updatable = false)
  val scores: MutableList<DttSubmissionScore> = mutableListOf(),
)
