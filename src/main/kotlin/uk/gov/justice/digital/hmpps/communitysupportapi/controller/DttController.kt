package uk.gov.justice.digital.hmpps.communitysupportapi.controller

import io.swagger.v3.oas.annotations.Operation
import org.springframework.http.HttpStatus
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import uk.gov.justice.digital.hmpps.communitysupportapi.authorization.UserMapper
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.DttSubmissionRequest
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.DttSubmissionResponse
import uk.gov.justice.digital.hmpps.communitysupportapi.service.DttService
import uk.gov.justice.hmpps.kotlin.auth.HmppsAuthenticationHolder

@RestController
@PreAuthorize("hasAnyRole('ROLE_IPB_FRONTEND_RW')")
class DttController(
  private val dttService: DttService,
  private val userMapper: UserMapper,
  private val authenticationHolder: HmppsAuthenticationHolder,
) {
  @Operation(summary = "Submit Distance Travelled Tool answers for a referral")
  @PostMapping("/referral/{referralReference}/dtt/submissions")
  @ResponseStatus(HttpStatus.CREATED)
  fun submit(@PathVariable referralReference: String, @RequestBody request: DttSubmissionRequest): DttSubmissionResponse = dttService.submit(referralReference, request, userMapper.fromToken(authenticationHolder).hmppsAuthUsername)
}
