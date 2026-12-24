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
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.DttSubmissionBffDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.DttSubmissionRequest
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.DttSubmissionResponse
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.JcsStartBffDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.QuestionGroupBffDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.ReportBffResponse
import uk.gov.justice.digital.hmpps.communitysupportapi.service.DttService
import uk.gov.justice.hmpps.kotlin.auth.HmppsAuthenticationHolder
import java.util.UUID

@RestController
@PreAuthorize("hasAnyRole('ROLE_IPB_FRONTEND_RW')")
class DttController(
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
  fun getStartJcsReportPageDetails(@PathVariable caseReference: String): ResponseEntity<JcsStartBffDto> = ResponseEntity.ok(dttService.getStartJcsReportPageDetails(caseReference))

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
  fun getJcsQuestions(@PathVariable caseReference: String, @PathVariable ordinal: Int): ResponseEntity<QuestionGroupBffDto> = ResponseEntity.ok(dttService.getQuestionGroup(caseReference, ordinal))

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

  @Operation(summary = "Get a submitted DTT survey's questions and answers for a referral")
  @ApiResponses(
    value = [
      ApiResponse(
        responseCode = "200",
        description = "DTT survey questions and answers retrieved",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = DttSubmissionBffDto::class))],
      ),
      ApiResponse(responseCode = "404", description = "Referral or submission not found", content = [Content(mediaType = "application/json")]),
    ],
  )
  @GetMapping("/bff/referral/{caseReference}/report/jcs/submissions/{submissionId}")
  fun getSubmission(@PathVariable caseReference: String, @PathVariable submissionId: UUID): DttSubmissionBffDto = dttService.getSubmission(caseReference, submissionId)

  @Operation(summary = "Get the reports submitted for a referral")
  @ApiResponses(
    value = [
      ApiResponse(
        responseCode = "200",
        description = "Referral reports retrieved",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = ReportBffResponse::class))],
      ),
      ApiResponse(responseCode = "404", description = "Referral not found", content = [Content(mediaType = "application/json")]),
    ],
  )
  @GetMapping("/bff/referral/{caseReference}/reports")
  fun getReports(@PathVariable caseReference: String): ReportBffResponse = dttService.getReports(caseReference)

  @Operation(summary = "Submit Distance Travelled Tool answers for a referral")
  @PostMapping("/referral/{referralReference}/dtt/submissions")
  @ResponseStatus(HttpStatus.CREATED)
  fun submit(@PathVariable referralReference: String, @RequestBody request: DttSubmissionRequest): DttSubmissionResponse = dttService.submit(referralReference, request, userMapper.fromToken(authenticationHolder).hmppsAuthUsername)
}
