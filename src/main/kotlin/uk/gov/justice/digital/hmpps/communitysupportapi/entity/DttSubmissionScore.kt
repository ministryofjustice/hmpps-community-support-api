package uk.gov.justice.digital.hmpps.communitysupportapi.entity

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.FetchType
import jakarta.persistence.Id
import jakarta.persistence.JoinColumn
import jakarta.persistence.ManyToOne
import jakarta.persistence.Table
import java.util.UUID

@Entity
@Table(name = "dtt_submission_score")
data class DttSubmissionScore(
  @Id
  @Column(name = "id")
  val id: UUID,

  @Column(name = "submission_id", nullable = false)
  val submissionId: UUID,

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "submission_id", insertable = false, updatable = false)
  val submission: DttSubmission? = null,

  @Column(name = "answer_area_id", nullable = false)
  val answerAreaId: UUID,

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "answer_area_id", insertable = false, updatable = false)
  val answerArea: ReferenceDttAnswerArea? = null,

  @Column(name = "total", nullable = false)
  val total: Int,
)
