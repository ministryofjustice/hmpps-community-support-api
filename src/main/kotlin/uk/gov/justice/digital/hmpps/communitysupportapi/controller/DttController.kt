package uk.gov.justice.digital.hmpps.communitysupportapi.controller

import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.media.Content
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.responses.ApiResponses
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import uk.gov.justice.digital.hmpps.communitysupportapi.authorization.UserMapper
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.DttCheckAnswersBffDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.DttSubmissionRequest
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.DttSubmissionResponse
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.JcsStartBffDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.QuestionGroupBffDto
import uk.gov.justice.digital.hmpps.communitysupportapi.exception.NotFoundException
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.PersonRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.service.DttService
import uk.gov.justice.digital.hmpps.communitysupportapi.service.ReferralLookupService
import uk.gov.justice.hmpps.kotlin.auth.HmppsAuthenticationHolder

@RestController
@PreAuthorize("hasAnyRole('ROLE_IPB_FRONTEND_RW')")
class DttController(
  private val referralLookupService: ReferralLookupService,
  private val personRepository: PersonRepository,
  private val dttService: DttService,
  private val userMapper: UserMapper,
  private val authenticationHolder: HmppsAuthenticationHolder,
) {
  @Operation(summary = "Get the referral person's first name for the JCS report page")
  @ApiResponses(
    value = [
      ApiResponse(
        responseCode = "200",
        description = "Referral person's first name retrieved",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = JcsStartBffDto::class))],
      ),
      ApiResponse(responseCode = "404", description = "Referral or person not found", content = [Content(mediaType = "application/json")]),
    ],
  )
  @GetMapping("/bff/referral/{caseReference}/report/add/jcs")
  fun getStartJcsReportPageDetails(@PathVariable caseReference: String): ResponseEntity<JcsStartBffDto> {
    val referral = referralLookupService.findByCaseIdentifier(caseReference)
    val person = personRepository.findById(referral.personId)
      .orElseThrow { NotFoundException("Person not found for referral ${referral.referenceNumber}") }

    return ResponseEntity.ok(JcsStartBffDto(firstName = person.firstName))
  }

  @Operation(summary = "Get a JCS question group by ordinal from the current DTT version")
  @ApiResponses(
    value = [
      ApiResponse(
        responseCode = "200",
        description = "JCS questionnaire group retrieved",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = QuestionGroupBffDto::class))],
      ),
      ApiResponse(responseCode = "404", description = "Referral or question group not found", content = [Content(mediaType = "application/json")]),
    ],
  )
  @GetMapping("/bff/referral/{caseReference}/report/jcs/questions/{ordinal}")
  fun getJcsQuestions(@PathVariable caseReference: String, @PathVariable ordinal: Int): ResponseEntity<QuestionGroupBffDto> {
    val referral = referralLookupService.findByCaseIdentifier(caseReference)
    val person = personRepository.findById(referral.personId)
      .orElseThrow { NotFoundException("Person not found for referral ${referral.referenceNumber}") }
    val fullName = "${person.firstName} ${person.lastName}"
    return ResponseEntity.ok(dttService.getQuestionGroup(ordinal, fullName))
  }

  @Operation(summary = "Get the current DTT check-your-answers structure for a referral")
  @ApiResponses(
    value = [
      ApiResponse(
        responseCode = "200",
        description = "DTT check-your-answers structure retrieved",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = DttCheckAnswersBffDto::class))],
      ),
      ApiResponse(responseCode = "404", description = "Referral not found", content = [Content(mediaType = "application/json")]),
    ],
  )
  @GetMapping("/bff/referral/{caseReference}/report/jcs/check-answers")
  fun getCheckAnswers(@PathVariable caseReference: String): DttCheckAnswersBffDto = dttService.checkAnswers(caseReference)

  @Operation(summary = "Submit Distance Travelled Tool answers for a referral")
  @PostMapping("/referral/{referralReference}/dtt/submissions")
  @ResponseStatus(HttpStatus.CREATED)
  fun submit(@PathVariable referralReference: String, @RequestBody request: DttSubmissionRequest): DttSubmissionResponse = dttService.submit(referralReference, request, userMapper.fromToken(authenticationHolder).hmppsAuthUsername)
}
