package uk.gov.justice.digital.hmpps.communitysupportapi.entity

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.FetchType
import jakarta.persistence.Id
import jakarta.persistence.JoinColumn
import jakarta.persistence.ManyToOne
import jakarta.persistence.OneToOne
import jakarta.persistence.Table
import java.util.UUID

@Entity
@Table(name = "reference_dtt_answer_score")
data class ReferenceDttAnswerScore(
  @Id
  @Column(name = "id")
  val id: UUID,

  @Column(name = "possible_answer_id", nullable = false)
  val possibleAnswerId: UUID,

  @OneToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "possible_answer_id", insertable = false, updatable = false)
  val possibleAnswer: ReferenceDttQuestionPossibleAnswer? = null,

  @Column(name = "answer_area_id", nullable = false)
  val answerAreaId: UUID,

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "answer_area_id", insertable = false, updatable = false)
  val answerArea: ReferenceDttAnswerArea? = null,

  @Column(name = "point_value", nullable = false)
  val point_value: Int,
)
