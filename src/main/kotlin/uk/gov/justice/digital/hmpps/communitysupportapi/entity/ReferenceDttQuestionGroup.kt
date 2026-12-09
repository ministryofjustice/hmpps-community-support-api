package uk.gov.justice.digital.hmpps.communitysupportapi.entity

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.FetchType
import jakarta.persistence.Id
import jakarta.persistence.JoinColumn
import jakarta.persistence.ManyToOne
import jakarta.persistence.OneToMany
import jakarta.persistence.Table
import java.util.UUID

@Entity
@Table(name = "reference_dtt_question_group")
data class ReferenceDttQuestionGroup(
  @Id
  @Column(name = "id")
  val id: UUID,

  @Column(name = "version_id", nullable = false)
  val versionId: UUID,

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "version_id", insertable = false, updatable = false)
  val version: ReferenceDttVersion? = null,

  @Column(name = "title", nullable = false)
  val title: String,
  
  @Column(name = "description")
  val description: String?,
  
  @Column(name = "order_number", nullable = false)
  val orderNumber: Int,

  @OneToMany(fetch = FetchType.LAZY)
  @JoinColumn(name = "group_id", insertable = false, updatable = false)
  val questions: MutableList<ReferenceDttQuestion> = mutableListOf(),
)
