package uk.gov.justice.digital.hmpps.communitysupportapi.entity

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.FetchType
import jakarta.persistence.Id
import jakarta.persistence.JoinColumn
import jakarta.persistence.ManyToOne
import jakarta.persistence.OneToMany
import jakarta.persistence.OneToOne
import jakarta.persistence.Table
import java.util.UUID

@Entity
@Table(name = "reference_dtt_question_possible_answer")
data class ReferenceDttQuestionPossibleAnswer(
  @Id
  @Column(name = "id")
  val id: UUID,

  @Column(name = "question_id", nullable = false)
  val questionId: UUID,

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "question_id", insertable = false, updatable = false)
  val question: ReferenceDttQuestion? = null,

  @Column(name = "value", nullable = false)
  val value: String,

  @Column(name = "order_number", nullable = false)
  val orderNumber: Int,

  @OneToOne(mappedBy = "possibleAnswer", fetch = FetchType.LAZY)
  val answerScore: ReferenceDttAnswerScore? = null,

  @OneToMany(fetch = FetchType.LAZY)
  @JoinColumn(name = "possible_answer_id", insertable = false, updatable = false)
  val submittedAnswers: MutableList<DttSubmittedMultipleChoiceAnswer> = mutableListOf(),
)
