package uk.gov.justice.digital.hmpps.communitysupportapi.controller

import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.media.ArraySchema
import io.swagger.v3.oas.annotations.media.Content
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.responses.ApiResponses
import jakarta.validation.Valid
import jakarta.validation.ValidationException
import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.validation.annotation.Validated
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RestController
import uk.gov.justice.digital.hmpps.communitysupportapi.authorization.UserMapper
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.AppointmentIcsFeedbackResponse
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.AppointmentIcsResponse
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.CreateAppointmentReferenceDataBffDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.CreateAppointmentRequest
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.CreateIcsFeedbackRequest
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.IcsAppointmentDetailsBffDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.HowIcsTookPlaceBffDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.IcsAppointmentDetailsBffDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.IcsChangeDetailsBffDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.IcsChangeReasonBffDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.IcsFeedbackAppointmentRequest
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.IcsFeedbackAttendanceBffDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.IcsFeedbackCheckAnswersBffDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.IcsFeedbackDidSessionTakePlaceBffDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.IcsFeedbackHowTheyTriedToContactThePersonBffDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.IcsFeedbackIdentifiedAdditionalNeedsBffDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.IcsFeedbackIdentifiedAdditionalSupportNeedsBffResponseDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.IcsFeedbackIssuesOrConcernsBffDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.IcsFeedbackNextStepsBffDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.IcsFeedbackSessionDetailsBffDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.IcsFeedbackSessionDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.IcsFeedbackSessionFeedbackBffDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.IcsFeedbackWhyDidSessionNotHappenBffDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.IcsViewOrChangeBffDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.ReferralAppointmentsBffResponseDto
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.AppointmentType
import uk.gov.justice.digital.hmpps.communitysupportapi.service.AppointmentService
import uk.gov.justice.digital.hmpps.communitysupportapi.service.ReferralLookupService
import uk.gov.justice.digital.hmpps.communitysupportapi.validation.appointments.ChangeIcsAppointment
import uk.gov.justice.hmpps.kotlin.auth.HmppsAuthenticationHolder
import java.util.UUID

@RestController
@PreAuthorize("hasAnyRole('ROLE_IPB_FRONTEND_RW')")
class AppointmentController(
  private val appointmentService: AppointmentService,
  private val userMapper: UserMapper,
  private val authenticationHolder: HmppsAuthenticationHolder,
  private val referralLookupService: ReferralLookupService,
) {
  companion object {
    private val log = LoggerFactory.getLogger(AppointmentController::class.java)
  }

  @Operation(summary = "Book an ICS appointment for a referral")
  @ApiResponses(
    value = [
      ApiResponse(
        responseCode = "201",
        description = "Appointment created successfully",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = AppointmentIcsResponse::class))],
      ),
      ApiResponse(responseCode = "400", description = "Invalid request body", content = [Content(mediaType = "application/json")]),
      ApiResponse(responseCode = "404", description = "Referral not found", content = [Content(mediaType = "application/json")]),
    ],
  )
  @PostMapping("/referral/{caseIdentifier}/ics")
  fun createIcsAppointment(
    @PathVariable caseIdentifier: String,
    @RequestBody request: CreateAppointmentRequest,
  ): ResponseEntity<AppointmentIcsResponse> {
    log.info("POST /referral/{}/ics", caseIdentifier)
    val createdBy = userMapper.fromToken(authenticationHolder)
    val response = appointmentService.createAppointment(caseIdentifier, AppointmentType.ICS, request, createdBy)
    return ResponseEntity.status(HttpStatus.CREATED).body(response)
  }

  @Operation(summary = "Book an appointment of a given type for a referral")
  @ApiResponses(
    value = [
      ApiResponse(
        responseCode = "201",
        description = "Appointment created successfully",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = AppointmentIcsResponse::class))],
      ),
      ApiResponse(responseCode = "400", description = "Invalid request body", content = [Content(mediaType = "application/json")]),
      ApiResponse(responseCode = "404", description = "Referral not found", content = [Content(mediaType = "application/json")]),
    ],
  )
  @PostMapping("/referral/{caseIdentifier}/appointment")
  fun createAppointment(
    @PathVariable caseIdentifier: String,
    @RequestBody request: CreateAppointmentRequest,
  ): ResponseEntity<AppointmentIcsResponse> {
    log.info("POST /referral/{}/appointment", caseIdentifier)
    val type = request.appointmentType ?: throw ValidationException("appointmentType is required")
    val createdBy = userMapper.fromToken(authenticationHolder)
    val response = appointmentService.createAppointment(caseIdentifier, type, request, createdBy)
    return ResponseEntity.status(HttpStatus.CREATED).body(response)
  }

  @Operation(summary = "Change an ICS appointment for a referral")
  @ApiResponses(
    value = [
      ApiResponse(
        responseCode = "201",
        description = "Appointment changed successfully",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = AppointmentIcsResponse::class))],
      ),
      ApiResponse(responseCode = "400", description = "Invalid request body", content = [Content(mediaType = "application/json")]),
      ApiResponse(responseCode = "404", description = "Referral not found", content = [Content(mediaType = "application/json")]),
      ApiResponse(responseCode = "409", description = "The ICS id does not match the latest ICS record", content = [Content(mediaType = "application/json")]),
    ],
  )
  @PutMapping("/referral/{caseReference}/ics")
  fun changeIcsAppointment(
    @PathVariable caseReference: String,
    @Validated(ChangeIcsAppointment::class) @RequestBody request: CreateAppointmentRequest,
  ): ResponseEntity<AppointmentIcsResponse> {
    log.info("PUT /referral/{}/ics", caseReference)
    val changedBy = userMapper.fromToken(authenticationHolder)
    val response = appointmentService.changeIcsAppointment(caseReference, request, changedBy)
    return ResponseEntity.status(HttpStatus.CREATED).body(response)
  }

  @Operation(summary = "Get the latest ICS appointment for the view or change page")
  @ApiResponses(
    value = [
      ApiResponse(
        responseCode = "200",
        description = "ICS view or change details found",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = IcsViewOrChangeBffDto::class))],
      ),
      ApiResponse(responseCode = "404", description = "Referral or ICS appointment not found", content = [Content(mediaType = "application/json")]),
    ],
  )
  @GetMapping("/bff/referral-details/{caseReference}/ics-view-or-change")
  fun getIcsViewOrChange(
    @PathVariable caseReference: String,
  ): ResponseEntity<IcsViewOrChangeBffDto> {
    log.info("GET /bff/referral-details/{}/ics-view-or-change", caseReference)
    return ResponseEntity.ok(appointmentService.getIcsViewOrChange(caseReference))
  }

  @Operation(summary = "Get referral information and ICS prefill for the change details page")
  @ApiResponses(
    value = [
      ApiResponse(
        responseCode = "200",
        description = "ICS change details found",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = IcsChangeDetailsBffDto::class))],
      ),
      ApiResponse(responseCode = "404", description = "Referral or ICS appointment not found", content = [Content(mediaType = "application/json")]),
    ],
  )
  @GetMapping("/bff/referral/{caseReference}/ics-change-details")
  fun getIcsChangeDetails(
    @PathVariable caseReference: String,
  ): ResponseEntity<IcsChangeDetailsBffDto> {
    log.info("GET /bff/referral/{}/ics-change-details", caseReference)
    return ResponseEntity.ok(appointmentService.getIcsChangeDetails(caseReference))
  }

  @Operation(summary = "Get referral full name for the ICS change reason page")
  @ApiResponses(
    value = [
      ApiResponse(
        responseCode = "200",
        description = "ICS change reason found",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = IcsChangeReasonBffDto::class))],
      ),
      ApiResponse(responseCode = "404", description = "Referral or ICS appointment not found", content = [Content(mediaType = "application/json")]),
    ],
  )
  @GetMapping("/bff/referral/{caseReference}/ics-change-details/reason")
  fun getIcsChangeReason(
    @PathVariable caseReference: String,
  ): ResponseEntity<IcsChangeReasonBffDto> {
    log.info("GET /bff/referral/{}/ics-change-details/reason", caseReference)
    return ResponseEntity.ok(appointmentService.getIcsChangeReason(caseReference))
  }

  @Operation(summary = "Get all ICS appointments for a referral")
  @ApiResponses(
    value = [
      ApiResponse(
        responseCode = "200",
        description = "List of ICS appointments",
        content = [Content(mediaType = "application/json", array = ArraySchema(schema = Schema(implementation = AppointmentIcsResponse::class)))],
      ),
      ApiResponse(responseCode = "404", description = "Referral not found", content = [Content(mediaType = "application/json")]),
    ],
  )
  @GetMapping("/bff/referral/{caseReference}/ics")
  fun getIcsAppointments(
    @PathVariable caseReference: String,
  ): ResponseEntity<List<AppointmentIcsResponse>> {
    log.info("GET /bff/referral/{}/ics", caseReference)
    val referral = referralLookupService.findByCaseIdentifier(caseReference)
    return ResponseEntity.ok(appointmentService.getIcsAppointmentsByReferral(referral.id))
  }

  @Operation(
    summary = "Get upcoming and past referral appointments for the appointments tab",
    description = "Appointments move into the past list once their start time has passed. " +
      "Both lists retain the existing newest-created-first ordering.",
  )
  @ApiResponses(
    value = [
      ApiResponse(
        responseCode = "200",
        description = "Referral appointments found",
        content = [
          Content(
            mediaType = "application/json",
            schema = Schema(implementation = ReferralAppointmentsBffResponseDto::class),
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
  @GetMapping("/bff/referral/{caseReference}/appointments")
  fun getReferralAppointments(
    @PathVariable caseReference: String,
  ): ResponseEntity<ReferralAppointmentsBffResponseDto> = ResponseEntity.ok(
    appointmentService.getAppointmentsForReferral(caseReference),
  )

  @Operation(summary = "Get create appointment page data for a referral")
  @ApiResponses(
    value = [
      ApiResponse(
        responseCode = "200",
        description = "Create appointment data found",
        content = [
          Content(
            mediaType = "application/json",
            schema = Schema(implementation = CreateAppointmentReferenceDataBffDto::class),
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
  @GetMapping("/bff/referral/{caseReference}/create-an-appointment/appointment-type")
  fun getCreateAppointmentReferenceData(
    @PathVariable caseReference: String,
  ): ResponseEntity<CreateAppointmentReferenceDataBffDto> = ResponseEntity.ok(
    appointmentService.getCreateAppointmentReferenceData(caseReference),
  )

  @Operation(summary = "Get a single ICS appointment by ID")
  @ApiResponses(
    value = [
      ApiResponse(
        responseCode = "200",
        description = "ICS appointment found",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = AppointmentIcsResponse::class))],
      ),
      ApiResponse(responseCode = "404", description = "Appointment not found", content = [Content(mediaType = "application/json")]),
    ],
  )
  @GetMapping("/bff/referral/{caseReference}/ics/{icsId}")
  fun getIcsAppointment(
    @PathVariable caseReference: String,
    @PathVariable icsId: UUID,
  ): ResponseEntity<AppointmentIcsResponse> {
    log.info("GET /bff/referral/{}/ics/{}", caseReference, icsId)
    return ResponseEntity.ok(appointmentService.getIcsAppointment(icsId))
  }

  @Operation(
    summary = "Get ICS appointment details and appointment history",
    description = "Returns details of an ICS appointment and the history of other ICS appointments for the referral",
  )
  @ApiResponses(
    value = [
      ApiResponse(
        responseCode = "200",
        description = "ICS appointment details and history",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = IcsAppointmentDetailsBffDto::class))],
      ),
      ApiResponse(responseCode = "404", description = "Referral or ICS appointment not found", content = [Content(mediaType = "application/json")]),
    ],
  )
  @GetMapping("/bff/referral/{caseReference}/ics/{icsId}/details")
  fun getIcsAppointmentDetails(
    @PathVariable caseReference: String,
    @PathVariable icsId: UUID,
  ): ResponseEntity<IcsAppointmentDetailsBffDto> {
    log.info("GET /bff/referral/{}/ics/{}/details", caseReference, icsId)
    return ResponseEntity.ok(appointmentService.getIcsAppointmentDetails(caseReference, icsId))
  }

  @Operation(summary = "Submit feedback for an ICS appointment")
  @ApiResponses(
    value = [
      ApiResponse(
        responseCode = "201",
        description = "ICS Appointment feedback submitted successfully",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = AppointmentIcsFeedbackResponse::class))],
      ),
      ApiResponse(responseCode = "400", description = "Invalid request body", content = [Content(mediaType = "application/json")]),
      ApiResponse(responseCode = "404", description = "Referral or ICS appointment not found", content = [Content(mediaType = "application/json")]),
      ApiResponse(responseCode = "409", description = "ICS feedback already exists for this appointment", content = [Content(mediaType = "application/json")]),
    ],
  )
  @PostMapping("/referral/{caseReference}/ics/{icsId}/feedback")
  fun submitIcsFeedback(
    @PathVariable caseReference: String,
    @PathVariable icsId: UUID,
    @Valid @RequestBody request: CreateIcsFeedbackRequest,
  ): ResponseEntity<AppointmentIcsFeedbackResponse> {
    log.info("POST /referral/{}/ics/{}/feedback", caseReference, icsId)
    val submittedBy = userMapper.fromToken(authenticationHolder)
    val response = appointmentService.createIcsFeedback(caseReference, icsId, request, submittedBy)
    return ResponseEntity.status(HttpStatus.CREATED).body(response)
  }

  @Operation(summary = "Get a single ICS feedback record by its ID")
  @ApiResponses(
    value = [
      ApiResponse(
        responseCode = "200",
        description = "ICS feedback found",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = AppointmentIcsFeedbackResponse::class))],
      ),
      ApiResponse(responseCode = "404", description = "ICS feedback not found", content = [Content(mediaType = "application/json")]),
    ],
  )
  @GetMapping("/bff/ics-feedback/{icsFeedbackId}")
  fun getIcsFeedback(
    @PathVariable icsFeedbackId: UUID,
  ): ResponseEntity<AppointmentIcsFeedbackResponse> {
    log.info("GET /bff/ics-feedback/{}", icsFeedbackId)
    return ResponseEntity.ok(appointmentService.getIcsFeedback(icsFeedbackId))
  }

  @Operation(summary = "Get ICS feedback session details")
  @ApiResponses(
    value = [
      ApiResponse(
        responseCode = "200",
        description = "ICS feedback session details found",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = IcsFeedbackSessionDto::class))],
      ),
      ApiResponse(
        responseCode = "404",
        description = "ICS feedback session details not found",
        content = [Content(mediaType = "application/json")],
      ),
    ],
  )
  @GetMapping("/bff/referral/{caseReference}/ics_appointment_feedback_details")
  fun getIcsFeedbackSession(
    @PathVariable caseReference: String,
  ): ResponseEntity<IcsFeedbackSessionDto> {
    log.info("GET /bff/referral/{}/ics_appointment_feedback_details", caseReference)

    return ResponseEntity.ok(
      appointmentService.getIcsFeedbackSessionDetails(caseReference),
    )
  }

  @Operation(summary = "Get appointment type and session method for the ICS feedback did-session-take-place page")
  @ApiResponses(
    value = [
      ApiResponse(
        responseCode = "200",
        description = "Appointment type and session method found",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = IcsFeedbackDidSessionTakePlaceBffDto::class))],
      ),
      ApiResponse(responseCode = "400", description = "Missing or invalid ICS appointment ID"),
      ApiResponse(responseCode = "404", description = "Referral or ICS appointment not found", content = [Content(mediaType = "application/json")]),
    ],
  )
  @PostMapping("/bff/ics-feedback/{caseReference}/did-session-take-place")
  fun getIcsFeedbackDidSessionTakePlace(
    @PathVariable caseReference: String,
    @RequestBody request: IcsFeedbackAppointmentRequest,
  ): ResponseEntity<IcsFeedbackDidSessionTakePlaceBffDto> = ResponseEntity.ok(
    appointmentService.getIcsFeedbackAppointmentSummary(caseReference, request.icsId),
  )

  @Operation(summary = "Reference data for describing how an ICS took place")
  @ApiResponses(
    value = [
      ApiResponse(
        responseCode = "200",
        description = "Get ICS feedback how session took place details",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = HowIcsTookPlaceBffDto::class))],
      ),
      ApiResponse(
        responseCode = "404",
        description = "ICS feedback how session took place details not found",
        content = [Content(mediaType = "application/json")],
      ),
    ],
  )
  @GetMapping("/bff/ics-feedback/{caseReference}/ics/{icsId}/how-session-took-place")
  fun getIcsFeedbackHowSessionTookPlace(
    @PathVariable caseReference: String,
    @PathVariable icsId: UUID,
  ): ResponseEntity<HowIcsTookPlaceBffDto> {
    log.info("GET /bff/ics-feedback/{}/ics/{}/how-session-took-place", caseReference, icsId)
    return ResponseEntity.ok(
      appointmentService.getHowIcsTookPlaceData(caseReference, icsId),
    )
  }

  @Operation(summary = "Get referral first name, appointment date and time for the ICS feedback attendance page")
  @ApiResponses(
    value = [
      ApiResponse(
        responseCode = "200",
        description = "Attendance page details found",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = IcsFeedbackAttendanceBffDto::class))],
      ),
      ApiResponse(responseCode = "404", description = "Referral or ICS appointment not found", content = [Content(mediaType = "application/json")]),
    ],
  )
  @GetMapping("/bff/ics-feedback/{caseReference}/ics/{icsId}/attendance")
  fun getIcsFeedbackAttendance(
    @PathVariable caseReference: String,
    @PathVariable icsId: UUID,
  ): ResponseEntity<IcsFeedbackAttendanceBffDto> {
    log.info("GET /bff/ics-feedback/{}/ics/{}/attendance", caseReference, icsId)
    return ResponseEntity.ok(appointmentService.getIcsFeedbackAttendance(caseReference, icsId))
  }

  @Operation(summary = "Get referral first name, appointment date and time for the ICS feedback session details page")
  @ApiResponses(
    value = [
      ApiResponse(
        responseCode = "200",
        description = "Session details found",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = IcsFeedbackSessionDetailsBffDto::class))],
      ),
      ApiResponse(responseCode = "400", description = "Missing or invalid ICS appointment ID"),
      ApiResponse(responseCode = "404", description = "Referral or ICS appointment not found", content = [Content(mediaType = "application/json")]),
    ],
  )
  @PostMapping("/bff/ics-feedback/{caseReference}/session-details")
  fun getIcsFeedbackSessionDetailsPage(
    @PathVariable caseReference: String,
    @RequestBody request: IcsFeedbackAppointmentRequest,
  ): ResponseEntity<IcsFeedbackSessionDetailsBffDto> = ResponseEntity.ok(
    appointmentService.getIcsFeedbackSessionDetailsPage(caseReference, request.icsId),
  )

  @Operation(summary = "Get referral first name for the ICS feedback session feedback page")
  @ApiResponses(
    value = [
      ApiResponse(
        responseCode = "200",
        description = "Referral first name found",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = IcsFeedbackSessionFeedbackBffDto::class))],
      ),
      ApiResponse(responseCode = "404", description = "Referral not found", content = [Content(mediaType = "application/json")]),
    ],
  )
  @GetMapping("/bff/ics-feedback/{caseReference}/session-feedback")
  fun getIcsFeedbackSessionFeedback(
    @PathVariable caseReference: String,
  ): ResponseEntity<IcsFeedbackSessionFeedbackBffDto> {
    log.info("GET /bff/ics-feedback/{}/session-feedback", caseReference)
    return ResponseEntity.ok(IcsFeedbackSessionFeedbackBffDto(appointmentService.getIcsFeedbackReferralFirstName(caseReference)))
  }

  @Operation(summary = "Get referral first name for the ICS feedback issues or concerns page")
  @ApiResponses(
    value = [
      ApiResponse(
        responseCode = "200",
        description = "Referral first name found",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = IcsFeedbackIssuesOrConcernsBffDto::class))],
      ),
      ApiResponse(responseCode = "404", description = "Referral not found", content = [Content(mediaType = "application/json")]),
    ],
  )
  @GetMapping("/bff/ics-feedback/{caseReference}/issues-or-concerns")
  fun getIcsFeedbackIssuesOrConcerns(
    @PathVariable caseReference: String,
  ): ResponseEntity<IcsFeedbackIssuesOrConcernsBffDto> {
    log.info("GET /bff/ics-feedback/{}/issues-or-concerns", caseReference)
    return ResponseEntity.ok(IcsFeedbackIssuesOrConcernsBffDto(appointmentService.getIcsFeedbackReferralFirstName(caseReference)))
  }

  @Operation(summary = "Get referral first name for the ICS feedback identified additional needs page")
  @ApiResponses(
    value = [
      ApiResponse(
        responseCode = "200",
        description = "Referral first name found",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = IcsFeedbackIdentifiedAdditionalNeedsBffDto::class))],
      ),
      ApiResponse(responseCode = "404", description = "Referral not found", content = [Content(mediaType = "application/json")]),
    ],
  )
  @GetMapping("/bff/ics-feedback/{caseReference}/identified-additional-needs")
  fun getIcsFeedbackIdentifiedAdditionalNeeds(
    @PathVariable caseReference: String,
  ): ResponseEntity<IcsFeedbackIdentifiedAdditionalNeedsBffDto> {
    log.info("GET /bff/ics-feedback/{}/identified-additional-needs", caseReference)
    return ResponseEntity.ok(IcsFeedbackIdentifiedAdditionalNeedsBffDto(appointmentService.getIcsFeedbackReferralFirstName(caseReference)))
  }

  @Operation(summary = "Get referral first name for the ICS feedback next steps page")
  @ApiResponses(
    value = [
      ApiResponse(
        responseCode = "200",
        description = "Referral first name found",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = IcsFeedbackNextStepsBffDto::class))],
      ),
      ApiResponse(responseCode = "404", description = "Referral not found", content = [Content(mediaType = "application/json")]),
    ],
  )
  @GetMapping("/bff/ics-feedback/{caseReference}/next-steps")
  fun getIcsFeedbackNextSteps(
    @PathVariable caseReference: String,
  ): ResponseEntity<IcsFeedbackNextStepsBffDto> {
    log.info("GET /bff/ics-feedback/{}/next-steps", caseReference)
    return ResponseEntity.ok(IcsFeedbackNextStepsBffDto(appointmentService.getIcsFeedbackReferralFirstName(caseReference)))
  }

  @Operation(summary = "Get referral first name and ICS appointment ID for the ICS feedback check answers page")
  @ApiResponses(
    value = [
      ApiResponse(
        responseCode = "200",
        description = "Check answers page details found",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = IcsFeedbackCheckAnswersBffDto::class))],
      ),
      ApiResponse(responseCode = "404", description = "Referral or ICS appointment not found", content = [Content(mediaType = "application/json")]),
    ],
  )
  @GetMapping("/bff/ics-feedback/{caseReference}/check-answers")
  fun getIcsFeedbackCheckAnswers(
    @PathVariable caseReference: String,
  ): ResponseEntity<IcsFeedbackCheckAnswersBffDto> {
    log.info("GET /bff/ics-feedback/{}/check-answers", caseReference)
    return ResponseEntity.ok(appointmentService.getIcsFeedbackCheckAnswers(caseReference))
  }

  @Operation(summary = "Get referral first name for the ICS feedback why session did not happen page")
  @ApiResponses(
    value = [
      ApiResponse(
        responseCode = "200",
        description = "Referral first name found",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = IcsFeedbackWhyDidSessionNotHappenBffDto::class))],
      ),
      ApiResponse(responseCode = "404", description = "Referral not found", content = [Content(mediaType = "application/json")]),
    ],
  )
  @GetMapping("/bff/ics-feedback/{caseReference}/why-did-the-session-not-happen")
  fun getIcsFeedbackWhyDidSessionNotHappen(
    @PathVariable caseReference: String,
  ): ResponseEntity<IcsFeedbackWhyDidSessionNotHappenBffDto> {
    log.info("GET /bff/ics-feedback/{}/why-did-the-session-not-happen", caseReference)
    return ResponseEntity.ok(IcsFeedbackWhyDidSessionNotHappenBffDto(appointmentService.getIcsFeedbackReferralFirstName(caseReference)))
  }

  @Operation(summary = "Get referral first name for the ICS feedback how they tried to contact the person page")
  @ApiResponses(
    value = [
      ApiResponse(
        responseCode = "200",
        description = "Referral first name found",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = IcsFeedbackHowTheyTriedToContactThePersonBffDto::class))],
      ),
      ApiResponse(responseCode = "404", description = "Referral not found", content = [Content(mediaType = "application/json")]),
    ],
  )
  @GetMapping("/bff/ics-feedback/{caseReference}/how-they-tried-to-contact-the-person")
  fun getIcsFeedbackHowTheyTriedToContactThePerson(
    @PathVariable caseReference: String,
  ): ResponseEntity<IcsFeedbackHowTheyTriedToContactThePersonBffDto> {
    log.info("GET /bff/ics-feedback/{}/how-they-tried-to-contact-the-person", caseReference)
    return ResponseEntity.ok(IcsFeedbackHowTheyTriedToContactThePersonBffDto(appointmentService.getIcsFeedbackReferralFirstName(caseReference)))
  }

  @Operation(summary = "Get Existing support needs")
  @ApiResponses(
    value = [
      ApiResponse(
        responseCode = "200",
        description = "Existing support needs found",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = IcsFeedbackIdentifiedAdditionalSupportNeedsBffResponseDto::class))],
      ),
      ApiResponse(
        responseCode = "404",
        description = "Existing support needs found",
        content = [Content(mediaType = "application/json")],
      ),
    ],
  )
  @GetMapping("/bff/ics-feedback/{caseReference}/identified-additional-support-needs")
  fun getIdentifiedAdditionalSupportNeeds(
    @PathVariable caseReference: String,
  ): ResponseEntity<IcsFeedbackIdentifiedAdditionalSupportNeedsBffResponseDto> {
    log.info("GET /bff/ics-feedback/{}/existing-support-needs", caseReference)
    return ResponseEntity.ok(
      appointmentService.getIcsFeedbackReferralAdditionalSupportNeeds(caseReference),
    )
  }
}
