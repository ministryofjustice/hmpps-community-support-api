package uk.gov.justice.digital.hmpps.communitysupportapi.controller

import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.media.Content
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.responses.ApiResponses
import org.springframework.http.ResponseEntity
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RestController
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.JcsStartBffDto
import uk.gov.justice.digital.hmpps.communitysupportapi.exception.NotFoundException
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.PersonRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.service.ReferralLookupService

@RestController
@PreAuthorize("hasAnyRole('ROLE_IPB_FRONTEND_RW')")
class ReportsController(
  private val referralLookupService: ReferralLookupService,
  private val personRepository: PersonRepository,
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
}
