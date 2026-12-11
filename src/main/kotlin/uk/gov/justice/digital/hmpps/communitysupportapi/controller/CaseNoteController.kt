package uk.gov.justice.digital.hmpps.communitysupportapi.controller

import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.media.Content
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.responses.ApiResponses
import jakarta.validation.Valid
import org.slf4j.LoggerFactory
import org.springframework.data.domain.Pageable
import org.springframework.data.web.PageableDefault
import org.springframework.http.ResponseEntity
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RestController
import uk.gov.justice.digital.hmpps.communitysupportapi.authorization.UserMapper
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.CaseNoteBffResponseDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.NonContactSessionBffResponseDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.ReferenceDataReferralPathwaysDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.ReferralNotesBffResponseDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.SubmitCaseNoteRequest
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.SubmitNonContactSessionRequest
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.SuccessMessageResponse
import uk.gov.justice.digital.hmpps.communitysupportapi.service.CaseNoteService
import uk.gov.justice.hmpps.kotlin.auth.HmppsAuthenticationHolder
import java.util.UUID

@RestController
@PreAuthorize("hasAnyRole('ROLE_IPB_FRONTEND_RW')")
class CaseNoteController(
  private val caseNoteService: CaseNoteService,
  private val userMapper: UserMapper,
  private val authenticationHolder: HmppsAuthenticationHolder,
) {
  companion object {
    private val logger = LoggerFactory.getLogger(this::class.java)
  }

  @Operation(
    summary = "Get a case note detail page",
    description = "The email notification row is omitted for authors with a cached or resolved Delius authentication source.",
  )
  @ApiResponses(
    value = [
      ApiResponse(
        responseCode = "200",
        description = "Case note details retrieved successfully",
        content = [
          Content(
            mediaType = "application/json",
            schema = Schema(implementation = CaseNoteBffResponseDto::class),
          ),
        ],
      ),
      ApiResponse(responseCode = "400", description = "Invalid referral or case note identifier", content = [Content(mediaType = "application/json")]),
      ApiResponse(responseCode = "401", description = "Authentication required", content = [Content(mediaType = "application/json")]),
      ApiResponse(responseCode = "403", description = "Required role missing", content = [Content(mediaType = "application/json")]),
      ApiResponse(responseCode = "404", description = "Referral, case note or author not found", content = [Content(mediaType = "application/json")]),
    ],
  )
  @GetMapping("/bff/referral/{referralReference}/case-note/{caseNoteId}")
  fun getCaseNote(
    @PathVariable referralReference: String,
    @PathVariable caseNoteId: UUID,
  ): ResponseEntity<CaseNoteBffResponseDto> {
    logger.info("Fetching case note {} for referral {}", caseNoteId, referralReference)
    return ResponseEntity.ok(caseNoteService.getCaseNote(referralReference, caseNoteId))
  }

  @Operation(summary = "Get a non-contact activity detail page")
  @ApiResponses(
    value = [
      ApiResponse(
        responseCode = "200",
        description = "Non-contact activity details retrieved successfully",
        content = [
          Content(
            mediaType = "application/json",
            schema = Schema(implementation = NonContactSessionBffResponseDto::class),
          ),
        ],
      ),
      ApiResponse(responseCode = "400", description = "Invalid referral or session identifier", content = [Content(mediaType = "application/json")]),
      ApiResponse(responseCode = "401", description = "Authentication required", content = [Content(mediaType = "application/json")]),
      ApiResponse(responseCode = "403", description = "Required role missing", content = [Content(mediaType = "application/json")]),
      ApiResponse(responseCode = "404", description = "Referral, session or author not found", content = [Content(mediaType = "application/json")]),
    ],
  )
  @GetMapping("/bff/referral/{referralReference}/non-contact-session/{sessionId}")
  fun getNonContactSession(
    @PathVariable referralReference: String,
    @PathVariable sessionId: UUID,
  ): ResponseEntity<NonContactSessionBffResponseDto> {
    logger.info("Fetching non-contact session {} for referral {}", sessionId, referralReference)
    return ResponseEntity.ok(caseNoteService.getNonContactSession(referralReference, sessionId))
  }

  @Operation(summary = "Submit a case note")
  @ApiResponses(
    value = [
      ApiResponse(
        responseCode = "200",
        description = "Case note submitted successfully",
        content = [
          Content(
            mediaType = "application/json",
            schema = Schema(implementation = SuccessMessageResponse::class),
          ),
        ],
      ),
      ApiResponse(
        responseCode = "400",
        description = "Validation failure",
        content = [Content(mediaType = "application/json")],
      ),
      ApiResponse(
        responseCode = "404",
        description = "Referral not found",
        content = [Content(mediaType = "application/json")],
      ),
    ],
  )
  @PostMapping("/referral/{referralReference}/case-note")
  fun submitCaseNote(
    @PathVariable referralReference: String,
    @Valid @RequestBody request: SubmitCaseNoteRequest,
  ): ResponseEntity<SuccessMessageResponse> {
    val user = userMapper.fromToken(authenticationHolder)
    val createdBy = user.hmppsAuthUsername
    logger.info("Submitting case note for referral {}", referralReference)
    return ResponseEntity.ok(caseNoteService.submitCaseNote(referralReference, request, createdBy))
  }

  @Operation(summary = "Submit a non contact session")
  @ApiResponses(
    value = [
      ApiResponse(
        responseCode = "200",
        description = "Non contact session submitted successfully",
        content = [
          Content(
            mediaType = "application/json",
            schema = Schema(implementation = SuccessMessageResponse::class),
          ),
        ],
      ),
      ApiResponse(
        responseCode = "400",
        description = "Validation failure",
        content = [Content(mediaType = "application/json")],
      ),
      ApiResponse(
        responseCode = "404",
        description = "Referral not found",
        content = [Content(mediaType = "application/json")],
      ),
    ],
  )
  @PostMapping("/referral/{referralReference}/non-contact-session")
  fun submitNonContactSession(
    @PathVariable referralReference: String,
    @Valid @RequestBody request: SubmitNonContactSessionRequest,
  ): ResponseEntity<SuccessMessageResponse> {
    val user = userMapper.fromToken(authenticationHolder)
    val createdBy = user.hmppsAuthUsername
    logger.info("Submitting non contact session for referral {}", referralReference)
    return ResponseEntity.ok(caseNoteService.submitNonContactSession(referralReference, request, createdBy))
  }

  @Operation(summary = "Get case notes and non-contact sessions for a referral")
  @ApiResponses(
    value = [
      ApiResponse(
        responseCode = "200",
        description = "Case notes and non-contact sessions retrieved successfully",
        content = [
          Content(
            mediaType = "application/json",
            schema = Schema(implementation = ReferralNotesBffResponseDto::class),
          ),
        ],
      ),
      ApiResponse(
        responseCode = "404",
        description = "Referral not found",
        content = [Content(mediaType = "application/json")],
      ),
    ],
  )
  @GetMapping("/bff/referral/{referralReference}/notes")
  fun getNotesAndNonContactSessions(
    @PathVariable referralReference: String,
    @PageableDefault(page = 0, size = 25) pageable: Pageable,
  ): ResponseEntity<ReferralNotesBffResponseDto> {
    logger.info("Fetching notes and non-contact sessions for referral {}", referralReference)
    val response = caseNoteService.getNotesAndNonContactSessions(referralReference, pageable)
    return ResponseEntity.ok(response)
  }

  @Operation(summary = "Get referral pathways")
  @ApiResponses(
    value = [
      ApiResponse(
        responseCode = "200",
        description = "Referral pathways found",
        content = [
          Content(
            mediaType = "application/json",
            schema = Schema(implementation = ReferenceDataReferralPathwaysDto::class),
          ),
        ],
      ),
      ApiResponse(
        responseCode = "404",
        description = "Referral pathways not found",
        content = [Content(mediaType = "application/json")],
      ),
    ],
  )
  @GetMapping("/bff/referral/{referralReference}/notes/pathways")
  fun getReferralPathway(@PathVariable referralReference: String): ResponseEntity<ReferenceDataReferralPathwaysDto> {
    val result = try {
      caseNoteService.getReferenceDataReferralPathways()
    } catch (e: RuntimeException) {
      logger.warn("Referral pathways not found for referral reference={}", referralReference, e)
      return ResponseEntity.notFound().build()
    }
    return ResponseEntity.ok(ReferenceDataReferralPathwaysDto(result))
  }
}
