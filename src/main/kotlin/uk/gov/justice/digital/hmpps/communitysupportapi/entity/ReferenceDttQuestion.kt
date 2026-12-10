package uk.gov.justice.digital.hmpps.communitysupportapi.entity

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.FetchType
import jakarta.persistence.Id
import jakarta.persistence.JoinColumn
import jakarta.persistence.ManyToOne
import jakarta.persistence.OneToMany
import jakarta.persistence.Table
import java.util.UUID

enum class DttQuestionAnswerType {
  CHOICE,
  FREE_TEXT,
}

@Entity
@Table(name = "reference_dtt_question")
data class ReferenceDttQuestion(
  @Id
  @Column(name = "id")
  val id: UUID,

  @Column(name = "group_id", nullable = false)
  val groupId: UUID,

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "group_id", insertable = false, updatable = false)
  val group: ReferenceDttQuestionGroup? = null,

  @Column(name = "text", nullable = false)
  val text: String,

  @Column(name = "hint")
  val hint: String? = null,

  @Column(name = "error_message")
  val errorMessage: String,

  @Column(name = "order_number", nullable = false)
  val orderNumber: Int,

  @Column(name = "answer_type", nullable = false)
  @Enumerated(EnumType.STRING)
  val answerType: DttQuestionAnswerType,

  @OneToMany(fetch = FetchType.LAZY)
  @JoinColumn(name = "question_id", insertable = false, updatable = false)
  val possibleAnswers: MutableList<ReferenceDttQuestionPossibleAnswer> = mutableListOf(),

  @OneToMany(fetch = FetchType.LAZY)
  @JoinColumn(name = "question_id", insertable = false, updatable = false)
  val submittedMultipleChoiceAnswers: MutableList<DttSubmittedMultipleChoiceAnswer> = mutableListOf(),

  @OneToMany(fetch = FetchType.LAZY)
  @JoinColumn(name = "question_id", insertable = false, updatable = false)
  val submittedFreeTextAnswers: MutableList<DttSubmittedFreeTextAnswer> = mutableListOf(),
)
