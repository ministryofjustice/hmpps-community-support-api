package uk.gov.justice.digital.hmpps.communitysupportapi.service

import jakarta.transaction.Transactional
import jakarta.validation.ValidationException
import org.slf4j.LoggerFactory
import org.springframework.data.domain.PageImpl
import org.springframework.data.domain.Pageable
import org.springframework.stereotype.Service
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.CaseNoteBffResponseDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.NonContactSessionBffResponseDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.PageResponse
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.ReferenceDataReferralPathwayDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.ReferralNoteOrNonContactSessionDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.ReferralNotesBffResponseDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.SubmitCaseNoteRequest
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.SubmitNonContactSessionRequest
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.SuccessMessageResponse
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.toReferralNonContactSession
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.toReferralNote
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.ReferenceDataReferralPathway
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.ReferralNonContactSessionReferenceDataReferralPathway
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.ReferralNotesReferenceDataReferralPathway
import uk.gov.justice.digital.hmpps.communitysupportapi.exception.NotFoundException
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.PersonRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.ReferenceDataReferralPathwayRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.ReferralNonContactSessionReferenceDataReferralPathwayRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.ReferralNonContactSessionRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.ReferralNotesReferenceDataReferralPathwayRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.ReferralNotesRepository
import java.time.OffsetDateTime
import java.util.UUID

@Service
class CaseNoteService(
  private val referralNoteRepository: ReferralNotesRepository,
  private val referralLookupService: ReferralLookupService,
  private val referralNotesReferenceDataReferralPathwayRepository: ReferralNotesReferenceDataReferralPathwayRepository,
  private val referenceDataReferralPathwayRepository: ReferenceDataReferralPathwayRepository,
  private val referralNonContactSessionRepository: ReferralNonContactSessionRepository,
  private val referralNonContactSessionReferenceDataReferralPathwayRepository: ReferralNonContactSessionReferenceDataReferralPathwayRepository,
  private val personRepository: PersonRepository,
  private val userService: UserService,
) {
  companion object {
    private val logger = LoggerFactory.getLogger(this::class.java)
  }

  private fun validatePathways(pathways: List<UUID>) {
    val pathwayIds = referenceDataReferralPathwayRepository.findAll().map(ReferenceDataReferralPathway::id)
    if (!pathwayIds.containsAll(pathways)) {
      throw ValidationException("One of $pathways is not a valid pathway ID")
    }
  }

  fun getCaseNote(referralReference: String, caseNoteId: UUID): CaseNoteBffResponseDto {
    val referral = referralLookupService.findByCaseIdentifier(referralReference)
    val note = referralNoteRepository.findByIdAndReferralIdAndDeletedAtIsNull(caseNoteId, referral.id)
      ?: throw NotFoundException("Case note $caseNoteId not found for referral $referralReference")
    val author = userService.getUser(note.createdBy) ?: run {
      logger.warn("Author could not be resolved for case note {} on referral {}", caseNoteId, referralReference)
      throw NotFoundException("Author not found for case note $caseNoteId")
    }

    val pathways = referralNotesReferenceDataReferralPathwayRepository.findPathwaysByNoteId(note.id).map { it.title }
    return CaseNoteBffResponseDto.from(note, author, referral.referenceNumber ?: referral.id.toString(), pathways)
  }

  fun getNonContactSession(referralReference: String, sessionId: UUID): NonContactSessionBffResponseDto {
    val referral = referralLookupService.findByCaseIdentifier(referralReference)
    val session = referralNonContactSessionRepository.findByIdAndReferralIdAndDeletedAtIsNull(sessionId, referral.id)
      ?: throw NotFoundException("Non-contact session $sessionId not found for referral $referralReference")
    val author = userService.getUser(session.createdBy) ?: run {
      logger.warn("Author could not be resolved for non-contact session {} on referral {}", sessionId, referralReference)
      throw NotFoundException("Author not found for non-contact session $sessionId")
    }

    val pathways = referralNonContactSessionReferenceDataReferralPathwayRepository.findPathwaysBySessionId(session.id).map { it.title }
    return NonContactSessionBffResponseDto.from(session, author, referral.referenceNumber ?: referral.id.toString(), pathways)
  }

  @Transactional
  fun submitCaseNote(
    referralReference: String,
    request: SubmitCaseNoteRequest,
    createdBy: String,
  ): SuccessMessageResponse {
    val createdAt = OffsetDateTime.now()
    val referral = referralLookupService.findByCaseIdentifier(referralReference)

    validatePathways(request.pathways)

    val note = referralNoteRepository.save(
      request.toReferralNote(referral.id, createdBy, createdAt),
    )

    val referralPathways = request.pathways.map { pathwayId ->
      ReferralNotesReferenceDataReferralPathway(
        id = UUID.randomUUID(),
        referenceDataReferralPathwayId = pathwayId,
        referralNoteId = note.id,
      )
    }

    referralNotesReferenceDataReferralPathwayRepository.saveAll(referralPathways)

    logger.info(
      "Successfully submitted a case note for referral {}",
      referralReference,
    )

    return SuccessMessageResponse(
      success = true,
      message = "Case note submitted successfully",
    )
  }

  @Transactional
  fun submitNonContactSession(
    referralReference: String,
    request: SubmitNonContactSessionRequest,
    createdBy: String,
  ): SuccessMessageResponse {
    val createdAt = OffsetDateTime.now()
    val referral = referralLookupService.findByCaseIdentifier(referralReference)

    validatePathways(request.pathways)

    val session = referralNonContactSessionRepository.save(
      request.toReferralNonContactSession(referral.id, createdBy, createdAt),
    )

    val referralPathways = request.pathways.map { pathwayId ->
      ReferralNonContactSessionReferenceDataReferralPathway(
        id = UUID.randomUUID(),
        referenceDataReferralPathwayId = pathwayId,
        referralNonContactSessionId = session.id,
      )
    }

    referralNonContactSessionReferenceDataReferralPathwayRepository.saveAll(referralPathways)

    return SuccessMessageResponse(
      success = true,
      message = "Non contact session submitted successfully",
    )
  }

  @Transactional
  fun getNotesAndNonContactSessions(
    referralReference: String,
    pageable: Pageable,
  ): ReferralNotesBffResponseDto {
    val referral = referralLookupService.findByCaseIdentifier(referralReference)

    val total = referralNoteRepository.countNoteAndNonContactSessionRows(referral.id)
    val rows = referralNoteRepository.findPagedNoteAndNonContactSessionRows(
      referralId = referral.id,
      limit = pageable.pageSize,
      offset = pageable.offset,
    )

    val person = personRepository.findById(referral.personId)
      .orElseThrow { NotFoundException("Person not found for referral ${referral.referenceNumber}") }
    val page = PageImpl(rows.map { ReferralNoteOrNonContactSessionDto.from(it) }, pageable, total)

    return ReferralNotesBffResponseDto(
      fullName = "${person.firstName} ${person.lastName}",
      notesAndNonContactSessions = PageResponse(
        content = page.content,
        page = page.number,
        size = page.size,
        totalElements = page.totalElements,
        totalPages = page.totalPages,
      ),
    )
  }

  fun getReferenceDataReferralPathways(): List<ReferenceDataReferralPathwayDto> = referenceDataReferralPathwayRepository
    .findAllByOrderByDisplayOrderAsc()
    .map { ReferenceDataReferralPathwayDto(it.id, it.title) }
}
