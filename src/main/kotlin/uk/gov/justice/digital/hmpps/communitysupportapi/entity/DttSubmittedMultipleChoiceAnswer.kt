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
@Table(name = "dtt_submitted_multiple_choice_answer")
data class DttSubmittedMultipleChoiceAnswer(
  @Id
  @Column(name = "id")
  val id: UUID,

  @Column(name = "submission_id", nullable = false)
  val submissionId: UUID,

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "submission_id", insertable = false, updatable = false)
  val submission: DttSubmission? = null,

  @Column(name = "question_id", nullable = false)
  val questionId: UUID,

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "question_id", insertable = false, updatable = false)
  val question: ReferenceDttQuestion? = null,

  @Column(name = "possible_answer_id", nullable = false)
  val possibleAnswerId: UUID,

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "possible_answer_id", insertable = false, updatable = false)
  val possibleAnswer: ReferenceDttQuestionPossibleAnswer? = null,
)
