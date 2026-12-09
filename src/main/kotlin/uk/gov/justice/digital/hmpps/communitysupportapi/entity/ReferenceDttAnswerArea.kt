package uk.gov.justice.digital.hmpps.communitysupportapi.entity

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.util.UUID

@Entity
@Table(name = "reference_dtt_answer_area")
data class ReferenceDttAnswerArea(
  @Id
  @Column(name = "id")
  val id: UUID,

  @Column(name = "name", nullable = false)
  val name: String,
)
