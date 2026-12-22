package uk.gov.justice.digital.hmpps.communitysupportapi.service

import SessionFeedbackAppointmentDetailsDto
import jakarta.validation.ValidationException
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.AppointmentIcsFeedbackResponse
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.AppointmentIcsResponse
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.CaseWorkerSummaryDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.CreateAppointmentReferenceDataBffDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.CreateAppointmentRequest
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.CreateAppointmentTypeOptionDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.CreateIcsFeedbackRequest
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.IcsAppointmentDetailsBffDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.IcsAppointmentHistoryItemDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.HowIcsTookPlaceBffDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.IcsAppointmentDetailsBffDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.IcsAppointmentHistoryItemDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.IcsChangeDetailsBffDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.IcsChangeReasonBffDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.IcsFeedbackAttendanceBffDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.IcsFeedbackCheckAnswersBffDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.IcsFeedbackDidSessionTakePlaceBffDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.IcsFeedbackIdentifiedAdditionalSupportNeedsBffResponseDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.IcsFeedbackSessionDetailsBffDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.IcsFeedbackSessionDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.IcsViewOrChangeBffDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.ReferralAppointmentSummaryDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.ReferralAppointmentsBffResponseDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.ReferralAppointmentsPersonDetailsDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.ReferralNameDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.SessionMethodRequest
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.SessionMethodType
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.toDeliveryMethod
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.toDisplayLabel
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.toLocalTime
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.Appointment
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.AppointmentDelivery
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.AppointmentDeliveryMethod
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.AppointmentHistory
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.AppointmentStatusHistory
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.AppointmentType
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.ChangeRequesterType
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.Referral
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.ReferralUser
import uk.gov.justice.digital.hmpps.communitysupportapi.exception.ConflictException
import uk.gov.justice.digital.hmpps.communitysupportapi.exception.NotFoundException
import uk.gov.justice.digital.hmpps.communitysupportapi.factory.ReferralEventFactory
import uk.gov.justice.digital.hmpps.communitysupportapi.model.AppointmentStatusHistoryType
import uk.gov.justice.digital.hmpps.communitysupportapi.model.PersonIdentifier
import uk.gov.justice.digital.hmpps.communitysupportapi.model.ProbationOffice
import uk.gov.justice.digital.hmpps.communitysupportapi.model.ProbationOfficeSummary
import uk.gov.justice.digital.hmpps.communitysupportapi.model.getAppointmentStatusHistoryType
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.AppointmentDeliveryRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.AppointmentIcsFeedbackRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.AppointmentIcsRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.AppointmentRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.AppointmentStatusHistoryRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.PersonAdditionalSupportNeedsRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.PersonRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.ProbationPractitionerDetailsRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.ReferralRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.validation.PersonIdentifierValidator
import uk.gov.justice.digital.hmpps.communitysupportapi.validation.appointments.CreateAppointmentValidator
import java.time.Clock
import java.time.LocalDateTime
import java.util.UUID

@Service
class AppointmentService(
  private val referralAssignmentService: ReferralAssignmentService,
  private val referenceDataService: ReferenceDataService,
  private val referralRepository: ReferralRepository,
  private val appointmentRepository: AppointmentRepository,
  private val appointmentDeliveryRepository: AppointmentDeliveryRepository,
  private val appointmentIcsRepository: AppointmentIcsRepository,
  private val appointmentStatusHistoryRepository: AppointmentStatusHistoryRepository,
  private val appointmentIcsFeedbackRepository: AppointmentIcsFeedbackRepository,
  private val personRepository: PersonRepository,
  private val referralLookupService: ReferralLookupService,
  private val personAdditionalSupportNeedsRepository: PersonAdditionalSupportNeedsRepository,
  private val probationPractitionerDetailsRepository: ProbationPractitionerDetailsRepository,
  private val notifyService: NotifyService,
  private val identifierValidator: PersonIdentifierValidator,
  private val clock: Clock,
  @Value($$"${notify.templates.ics-feedback-probation-practitioner}") private val icsFeedbackProbationPractitionerTemplateId: String,
) {
  companion object {
    private val log = LoggerFactory.getLogger(AppointmentService::class.java)

    private val SUPPORTED_CREATE_APPOINTMENT_TYPES = listOf(
      AppointmentType.CONTACT_SESSION,
      AppointmentType.ICS,
      AppointmentType.HANDOVER_SESSION,
      AppointmentType.POST_RELEASE_SESSION,
      AppointmentType.PRE_RELEASE_SESSION,
    )

    private val CREATE_APPOINTMENT_TYPE_OPTIONS = SUPPORTED_CREATE_APPOINTMENT_TYPES.map {
      CreateAppointmentTypeOptionDto(
        name = it.toDisplayLabel(),
        value = it.toCreateAppointmentValue(),
      )
    }
  }

  private fun createNewAppointment(referral: Referral, type: AppointmentType): Appointment {
    val appointment = Appointment(
      id = UUID.randomUUID(),
      referral = referral,
      type = type,
    )
    return appointmentRepository.save(appointment)
  }

  private fun createAppointmentStatusHistory(
    appointment: Appointment,
    status: AppointmentStatusHistoryType,
    createdAt: LocalDateTime? = null,
  ): AppointmentStatusHistory {
    val history = AppointmentStatusHistory(
      appointment = appointment,
      status = status,
      createdAt = createdAt ?: LocalDateTime.now(),
    )
    return appointmentStatusHistoryRepository.save(history)
  }

  private fun createAppointmentDelivery(sessionMethodRequest: SessionMethodRequest): AppointmentDelivery {
    val deliveryMethod = sessionMethodRequest.type.toDeliveryMethod()
    val prison = if (sessionMethodRequest.type == SessionMethodType.IN_PERSON_PRISON) {
      val code = sessionMethodRequest.prisonCode?.trim()
        ?.takeIf { it.isNotEmpty() }
        ?: throw ValidationException("prisonCode is required for IN_PERSON_PRISON")
      referenceDataService.getPrisons().firstOrNull { it.code == code }
        ?: throw ValidationException("Prison $code is not an active prison")
    } else {
      null
    }

    return AppointmentDelivery(
      id = UUID.randomUUID(),
      method = deliveryMethod,
      methodDetails = prison?.description ?: sessionMethodRequest.additionalDetails,
      prisonCode = prison?.code,
      addressLine1 = sessionMethodRequest.addressLine1.takeIf { deliveryMethod == AppointmentDeliveryMethod.IN_PERSON_OTHER_LOCATION },
      addressLine2 = sessionMethodRequest.addressLine2.takeIf { deliveryMethod == AppointmentDeliveryMethod.IN_PERSON_OTHER_LOCATION },
      townOrCity = sessionMethodRequest.townOrCity.takeIf { deliveryMethod == AppointmentDeliveryMethod.IN_PERSON_OTHER_LOCATION },
      county = sessionMethodRequest.county.takeIf { deliveryMethod == AppointmentDeliveryMethod.IN_PERSON_OTHER_LOCATION },
      postcode = sessionMethodRequest.postcode.takeIf { deliveryMethod == AppointmentDeliveryMethod.IN_PERSON_OTHER_LOCATION },
    ).also {
      appointmentDeliveryRepository.save(it)
    }
  }

  private fun createAppointmentIcsRecord(
    appointment: Appointment,
    appointmentDelivery: AppointmentDelivery,
    request: CreateAppointmentRequest,
    createdBy: ReferralUser,
    createdAt: LocalDateTime = LocalDateTime.now(),
  ): AppointmentHistory {
    val startDateTime = LocalDateTime.of(request.date, request.time.toLocalTime())

    val ics = AppointmentHistory(
      id = UUID.randomUUID(),
      appointment = appointment,
      appointmentDelivery = appointmentDelivery,
      appointmentDateTime = startDateTime,
      meetAtTheGate = request.meetAtTheGate,
      createdBy = createdBy,
      createdAt = createdAt,
      sessionCommunication = request.sessionCommunication,
      changeRequestedBy = request.changeAppointmentDetails?.changeRequestedBy,
      changeReason = request.changeAppointmentDetails?.reasonForChange,
    )

    return appointmentIcsRepository.save(ics)
  }

  private fun updateAppointmentIcsRecord(
    ics: AppointmentHistory,
    changeRequestedBy: ChangeRequesterType?,
    changeReason: String?,
  ): AppointmentHistory {
    ics.changeRequestedBy = changeRequestedBy
    ics.changeReason = changeReason

    return appointmentIcsRepository.saveAndFlush(ics)
  }

  /**
   * Creates an appointment of the given [type] for a referral. Used by both the legacy
   * ICS endpoint (which always passes [AppointmentType.ICS]) and the generic appointment endpoint.
   */
  @Transactional
  fun createAppointment(
    caseIdentifier: String,
    type: AppointmentType,
    request: CreateAppointmentRequest,
    createdBy: ReferralUser,
  ): AppointmentIcsResponse {
    log.info("Creating {} appointment for referral {}", type, caseIdentifier)

    CreateAppointmentValidator.validate(type, request)

    val referral = referralLookupService.findByCaseIdentifier(caseIdentifier)

    // 1. Appointment (parent record)
    val appointment = createNewAppointment(referral, type)

    // 2. Status History
    val appointmentHistory = createAppointmentStatusHistory(appointment, AppointmentStatusHistoryType.SCHEDULED)

    // 3. Delivery method
    val appointmentDelivery = createAppointmentDelivery(request.sessionMethodRequest)

    // 4. Appointment history record
    val savedIcs = createAppointmentIcsRecord(
      appointment = appointment,
      appointmentDelivery = appointmentDelivery,
      request = request,
      createdBy = createdBy,
      createdAt = appointmentHistory.createdAt,
    )

    log.info("{} appointment created with id {}", type, savedIcs.id)
    return AppointmentIcsResponse.from(savedIcs, appointmentHistory.status, getReferralName(savedIcs.appointment))
  }

  /**
   * Returns all ICS appointments for the given referral, mapped to the UI-friendly response DTO.
   */
  @Transactional(readOnly = true)
  fun getIcsAppointmentsByReferral(referralId: UUID): List<AppointmentIcsResponse> {
    // Verify the referral exists
    if (!referralRepository.existsById(referralId)) {
      throw NotFoundException("Referral not found for id $referralId")
    }
    return appointmentIcsRepository.findByAppointmentReferralIdOrderByCreatedAtDesc(referralId)
      .map { ics ->
        AppointmentIcsResponse.from(
          ics,
          getLatestAppointmentStatus(ics.appointment.id),
          getReferralName(ics.appointment),
        )
      }
  }

  @Transactional(readOnly = true)
  fun getIcsViewOrChange(caseReference: String): IcsViewOrChangeBffDto {
    val referral = referralLookupService.findByCaseIdentifier(caseReference)
    val appointment = getIcsAppointmentsByReferral(referral.id).maxByOrNull { it.createdAt }
      ?: throw NotFoundException("ICS appointment not found for referral ${referral.referenceNumber}")
    return IcsViewOrChangeBffDto.from(appointment)
  }

  @Transactional(readOnly = true)
  fun getIcsChangeDetails(caseReference: String): IcsChangeDetailsBffDto {
    val referral = referralLookupService.findByCaseIdentifier(caseReference)
    val appointment = getLatestIcsAppointment(referral.id.toString())
    return IcsChangeDetailsBffDto.from(referral, appointment)
  }

  @Transactional(readOnly = true)
  fun getIcsChangeReason(caseReference: String): IcsChangeReasonBffDto {
    val referral = referralLookupService.findByCaseIdentifier(caseReference)
    val appointment = getLatestIcsAppointment(referral.id.toString())
    return IcsChangeReasonBffDto.from(appointment)
  }

  /**
   * Returns a single ICS appointment by its own ID.
   */
  @Transactional(readOnly = true)
  fun getIcsAppointment(icsId: UUID): AppointmentIcsResponse {
    val ics = appointmentIcsRepository.findById(icsId)
      .orElseThrow { NotFoundException("Appointment ICS not found for id $icsId") }
    return AppointmentIcsResponse.from(ics, getLatestAppointmentStatus(ics.appointment.id), getReferralName(ics.appointment))
  }

  /**
   * Returns the specified ICS appointment's details and the history of the referral's other ICS appointments, newest first.
   */
  @Transactional(readOnly = true)
  fun getIcsAppointmentDetails(caseReference: String, icsId: UUID): IcsAppointmentDetailsBffDto {
    val referral = referralLookupService.findByCaseIdentifier(caseReference)

    val appointmentHistory = getIcsAppointmentHistoryForReferral(referral, icsId)
    if (appointmentHistory.appointment.type != AppointmentType.ICS) {
      throw NotFoundException("ICS appointment not found: $icsId")
    }

    val icsAppointments = appointmentIcsRepository
      .findByReferralIdAndTypesOrderByCreatedAtDesc(referral.id, listOf(AppointmentType.ICS))
      .filter { it.id != icsId }

    val now = LocalDateTime.now(clock)

    val history = icsAppointments.map { icsAppointment ->
      val latestAppointmentStatus = getLatestAppointmentStatus(icsAppointment.appointment.id)
      val appointmentStatus = if (icsAppointment.appointmentDateTime.isBefore(now) && latestAppointmentStatus == AppointmentStatusHistoryType.SCHEDULED) {
        AppointmentStatusHistoryType.NEEDS_FEEDBACK
      } else {
        latestAppointmentStatus
      }
      IcsAppointmentHistoryItemDto.from(icsAppointment, appointmentStatus)
    }
    return IcsAppointmentDetailsBffDto.from(appointmentHistory, getReferralName(appointmentHistory.appointment), history)
  }

  /**
   * Returns the latest ICS appointment by its referral ID.
   */
  @Transactional(readOnly = true)
  fun getLatestIcsAppointment(caseIdentifier: String): AppointmentIcsResponse {
    val referral = referralLookupService.findByCaseIdentifier(caseIdentifier)
    val ics = appointmentIcsRepository.findLatestIcsByReferralId(referral.id, AppointmentType.ICS)
    if (ics === null) {
      throw NotFoundException("ICS appointment not found: $caseIdentifier")
    }
    return AppointmentIcsResponse.from(ics, getLatestAppointmentStatus(ics.appointment.id), getReferralName(ics.appointment))
  }

  fun changeIcsAppointment(
    caseIdentifier: String,
    request: CreateAppointmentRequest,
    changedBy: ReferralUser,
  ): AppointmentIcsResponse {
    log.info("Changing ICS appointment for referral {}", caseIdentifier)

    val referral = referralLookupService.findByCaseIdentifier(caseIdentifier)

    // Fetch the specific history record
    val existingIcs = appointmentIcsRepository.findLatestIcsByReferralId(referral.id, AppointmentType.ICS)

    if (existingIcs === null) {
      throw NotFoundException("ICS appointment not found: $caseIdentifier")
    }

    // 1. update previous ics appointment status History
    createAppointmentStatusHistory(
      appointment = existingIcs.appointment,
      status = AppointmentStatusHistoryType.CHANGED,
      createdAt = existingIcs.createdAt,
    )

    // 2. update appointment ics history row
    updateAppointmentIcsRecord(
      existingIcs,
      request.changeAppointmentDetails?.changeRequestedBy,
      request.changeAppointmentDetails?.reasonForChange,
    )

    // 3. remove changeAppointmentDetails from request
    request.changeAppointmentDetails = null

    // 4. Create the new appointment (parent record)
    val appointment = createNewAppointment(referral, AppointmentType.ICS)

    // 5. update the new ics appointment status History
    val newIcsAppointmentHistory = createAppointmentStatusHistory(appointment, AppointmentStatusHistoryType.SCHEDULED)

    // 6. create new delivery method
    val appointmentDelivery = createAppointmentDelivery(request.sessionMethodRequest)

    // 7. create new ics record
    val savedIcs = createAppointmentIcsRecord(
      appointment = appointment,
      appointmentDelivery = appointmentDelivery,
      request = request,
      createdBy = changedBy,
      createdAt = newIcsAppointmentHistory.createdAt,
    )

    log.info("ICS appointment updated with id {}", savedIcs.id)
    return AppointmentIcsResponse.from(savedIcs, newIcsAppointmentHistory.status, getReferralName(savedIcs.appointment))
  }

  /**
   * Returns ICS appointment session details by a referral.
   */
  @Transactional(readOnly = true)
  fun getIcsFeedbackSessionDetails(caseReference: String): IcsFeedbackSessionDto {
    val referral = referralLookupService.findByCaseIdentifier(caseReference)
    val personName = personRepository.findById(referral.personId)
      .orElseThrow { NotFoundException("Person not found for referral ${referral.referenceNumber}") }
      .let { "${it.firstName} ${it.lastName}" }

    val appointmentHistory = getLatestCreatedIcsAppointmentHistory(referral)

    return IcsFeedbackSessionDto.from(personName, appointmentHistory)
  }

  @Transactional(readOnly = true)
  fun getHowIcsTookPlaceData(caseReference: String, icsId: UUID): HowIcsTookPlaceBffDto {
    val referral = referralLookupService.findByCaseIdentifier(caseReference)
    val appointment = getIcsAppointmentHistoryForReferral(referral, icsId)

    val probationOffices: List<ProbationOffice> = referenceDataService.getProbationOffices()
    return HowIcsTookPlaceBffDto(
      appointmentType = appointment.appointment.type,
      probationOffices = probationOffices,
    )
  }

  /**
   * Returns the most recently created ICS appointment history entry, regardless of its session date.
   */
  private fun getLatestCreatedIcsAppointmentHistory(referral: Referral): AppointmentHistory {
    val appointments = appointmentRepository
      .findAllByReferralId(referral.id)
      .orEmpty()
      .filter { it.type == AppointmentType.ICS }
      .ifEmpty { throw NotFoundException("No ICS appointments found for referral reference number: ${referral.referenceNumber}") }

    return appointments
      .flatMap { it.appointmentHistory }
      .maxByOrNull { it.createdAt }
      ?: throw NotFoundException("ICS appointment not found for referral reference number: ${referral.referenceNumber}")
  }

  /**
   * Returns the referral's first name and the specified ICS appointment's date and time for the attendance page.
   */
  @Transactional(readOnly = true)
  fun getIcsFeedbackAttendance(caseReference: String, icsId: UUID): IcsFeedbackAttendanceBffDto {
    val referral = referralLookupService.findByCaseIdentifier(caseReference)
    val referralFirstName = referralFirstName(referral)
    val appointmentHistory = getIcsAppointmentHistoryForReferral(referral, icsId)

    return IcsFeedbackAttendanceBffDto.from(referralFirstName, appointmentHistory)
  }

  /**
   * Returns the ICS appointment history entry for the given ICS appointment ID, verifying it belongs to the referral.
   */
  private fun getIcsAppointmentHistoryForReferral(referral: Referral, icsId: UUID): AppointmentHistory {
    val appointmentHistory = appointmentIcsRepository.findById(icsId)
      .orElseThrow { NotFoundException("ICS appointment not found: $icsId") }

    if (appointmentHistory.appointment.referral.id != referral.id) {
      throw NotFoundException("ICS appointment not found for referral reference number: ${referral.referenceNumber}")
    }

    return appointmentHistory
  }

  /**
   * Returns the referral's first name and the selected ICS appointment date and time.
   */
  @Transactional(readOnly = true)
  fun getIcsFeedbackSessionDetailsPage(caseReference: String, icsId: UUID): IcsFeedbackSessionDetailsBffDto {
    val referral = referralLookupService.findByCaseIdentifier(caseReference)
    val appointmentHistory = getIcsAppointmentHistoryForReferral(referral, icsId)

    return IcsFeedbackSessionDetailsBffDto.from(referralFirstName(referral), appointmentHistory)
  }

  /**
   * Returns the referral's first name and latest created ICS appointment ID for the check answers page.
   */
  @Transactional(readOnly = true)
  fun getIcsFeedbackCheckAnswers(caseReference: String): IcsFeedbackCheckAnswersBffDto {
    val referral = referralLookupService.findByCaseIdentifier(caseReference)
    val referralFirstName = referralFirstName(referral)
    val appointmentHistory = getLatestCreatedIcsAppointmentHistory(referral)

    return IcsFeedbackCheckAnswersBffDto.from(referralFirstName, appointmentHistory)
  }

  /**
   * Returns the referral's first name for the ICS feedback pages.
   */
  @Transactional(readOnly = true)
  fun getIcsFeedbackReferralFirstName(caseReference: String): String = referralFirstName(referralLookupService.findByCaseIdentifier(caseReference))

  private fun referralFirstName(referral: Referral): String = personRepository.findById(referral.personId)
    .orElseThrow { NotFoundException("Person not found for referral ${referral.referenceNumber}") }
    .firstName

  /**
   * Returns the appointment type and session method of the selected ICS appointment.
   */
  @Transactional(readOnly = true)
  fun getIcsFeedbackAppointmentSummary(caseReference: String, icsId: UUID): IcsFeedbackDidSessionTakePlaceBffDto {
    val referral = referralLookupService.findByCaseIdentifier(caseReference)
    val appointment = getIcsAppointmentHistoryForReferral(referral, icsId)
    return IcsFeedbackDidSessionTakePlaceBffDto(
      appointmentType = appointment.appointment.type,
      sessionMethod = AppointmentIcsResponse.buildSessionMethod(appointment.appointmentDelivery),
    )
  }

  /**
   * Returns ICS feedback referral support needs by a referral.
   */
  @Transactional(readOnly = true)
  fun getIcsFeedbackReferralAdditionalSupportNeeds(caseReference: String): IcsFeedbackIdentifiedAdditionalSupportNeedsBffResponseDto {
    val referral = referralLookupService.findByCaseIdentifier(caseReference)
    val referralFirstName = personRepository.findById(referral.personId)
      .orElseThrow { NotFoundException("Person not found for referral ${referral.referenceNumber}") }.firstName
    val referralId = referral.id

    val personAdditionalSupportNeeds = personAdditionalSupportNeedsRepository.findByReferralId(referralId)
      ?: return IcsFeedbackIdentifiedAdditionalSupportNeedsBffResponseDto.empty(referralFirstName)

    val referralSupportNeeds: Map<String, String> = buildMap {
      personAdditionalSupportNeeds.physicalHealthDetails?.let { put("physicalHealth", it) }
      personAdditionalSupportNeeds.mentalEmotionalHealthDetails?.let { put("mentalEmotionalHealth", it) }
      personAdditionalSupportNeeds.neurodiversityDetails?.let { put("neurodiversity", it) }
      personAdditionalSupportNeeds.locationTravelDetails?.let { put("locationTravel", it) }
      personAdditionalSupportNeeds.caringResponsibilitiesDetails?.let { put("caringResponsibilities", it) }
      personAdditionalSupportNeeds.employmentResponsibilitiesDetails?.let { put("employmentResponsibilities", it) }
      personAdditionalSupportNeeds.diversityDetails?.let { put("diversity", it) }
      personAdditionalSupportNeeds.anythingElseDetails?.let { put("anythingElse", it) }
    }
    return IcsFeedbackIdentifiedAdditionalSupportNeedsBffResponseDto(
      referralFirstName,
      referralSupportNeeds,
    )
  }

  private fun getLatestAppointmentStatus(appointmentId: UUID): AppointmentStatusHistoryType = appointmentStatusHistoryRepository
    .findTopByAppointmentIdOrderByCreatedAtDesc(appointmentId)
    ?.status
    ?: throw IllegalStateException("No status history for appointment $appointmentId")

  private fun getReferralName(appointment: Appointment) = personRepository.findById(appointment.referral.personId).map {
    ReferralNameDto(
      it.firstName,
      it.lastName,
    )
  }.get()

  /**
   * Returns a single ICS feedback record by its own ID.
   */
  @Transactional(readOnly = true)
  fun getIcsFeedback(icsFeedbackId: UUID): AppointmentIcsFeedbackResponse {
    val icsFeedback = appointmentIcsFeedbackRepository.findById(icsFeedbackId)
      .orElseThrow { NotFoundException("ICS feedback not found for id $icsFeedbackId") }

    val feedbackSubmittedBy = icsFeedback.createdBy?.let {
      CaseWorkerSummaryDto(fullName = it.fullName, emailAddress = it.hmppsAuthUsername)
    } ?: CaseWorkerSummaryDto(fullName = "Unknown user", emailAddress = "Unknown email address")

    val ics = icsFeedback.appointmentIcs

    val person = personRepository.findById(ics.appointment.referral.personId)
      .orElseThrow { NotFoundException("Person not found for referral ${ics.appointment.referral.personId}") }

    val caseReference = ics.appointment.referral.referenceNumber
      ?: throw IllegalStateException("Referral ${ics.appointment.referral.id} does not have a reference number")

    val caseWorkers = referralAssignmentService.getAssignedCaseWorkers(caseReference)
      ?.map { CaseWorkerSummaryDto(fullName = it.fullName, emailAddress = it.emailAddress) }
      ?.takeIf { it.isNotEmpty() }
      ?: throw NotFoundException("Case workers not found for referral $caseReference")

    val sessionFeedbackAppointmentDetails = SessionFeedbackAppointmentDetailsDto(
      currentCaseworkers = caseWorkers,
      feedbackSubmittedBy = feedbackSubmittedBy,
      startDateTime = ics.appointmentDateTime,
      appointmentDeliveryDetails = ics.appointmentDelivery,
      sessionCommunications = ics.sessionCommunication,
      personFirstName = person.firstName,
    )

    return AppointmentIcsFeedbackResponse.from(icsFeedback, sessionFeedbackAppointmentDetails)
  }

  /**
   * Creates and persists feedback for the given ICS appointment.
   * Verifies that the ICS appointment exists and belongs to the specified referral.
   * If feedback already exists for this ICS appointment, throws ConflictException.
   */
  @Transactional
  fun createIcsFeedback(
    caseReference: String,
    icsAppointmentId: UUID,
    request: CreateIcsFeedbackRequest,
    submittedBy: ReferralUser,
  ): AppointmentIcsFeedbackResponse {
    // Validate the entities
    val referral = referralLookupService.findByCaseIdentifier(caseReference)

    val ics = appointmentIcsRepository.findById(icsAppointmentId)
      .orElseThrow { NotFoundException("ICS appointment not found for id $icsAppointmentId") }

    if (ics.appointment.referral.id != referral.id) {
      throw NotFoundException("ICS appointment $icsAppointmentId does not belong to referral $caseReference")
    }

    appointmentIcsFeedbackRepository.findByAppointmentIcsId(icsAppointmentId)?.let { existing ->
      log.warn("ICS feedback already exists for ics appointment {}, existing record id: {}", icsAppointmentId, existing.id)
      throw ConflictException("ICS feedback already exists for appointment $icsAppointmentId")
    }

    // Create and persist the feedback record
    log.info("Creating ICS feedback for ics appointment {}", icsAppointmentId)

    val savedAppointmentHistory = appointmentIcsFeedbackRepository.save(request.toAppointmentIcsFeedback(ics, submittedBy))
    log.info("ICS feedback created with id {} for ics appointment {}", savedAppointmentHistory.id, icsAppointmentId)

    val savedAppointmentStatusHistory = appointmentStatusHistoryRepository.save(
      AppointmentStatusHistory(
        appointment = ics.appointment,
        status = savedAppointmentHistory.getAppointmentStatusHistoryType(),
      ),
    )
    log.info("Appointment status set to {} for appointment {}", savedAppointmentStatusHistory.status, ics.appointment.id)

    referral.addEvent(ReferralEventFactory(referral).appointmentFeedbackSent(submittedBy.id))
    referralRepository.save(referral)
    log.info("Referral event APPOINTMENT_FEEDBACK_SENT recorded for referral {}", referral.id)

    if (request.issuesAndConcerns?.notifyProbationPractitioner == true) {
      notifyProbationPractitionerOfIssuesAndConcerns(referral, request)
    }

    return AppointmentIcsFeedbackResponse.from(savedAppointmentHistory)
  }

  /**
   * Sends an email notification to the probation practitioner assigned to the referral,
   * informing them of the issues and concerns identified during the ICS feedback session.
   */
  private fun notifyProbationPractitionerOfIssuesAndConcerns(referral: Referral, request: CreateIcsFeedbackRequest) {
    val probationPractitionerDetails = probationPractitionerDetailsRepository.findByReferralId(referral.id)
    val probationPractitionerEmail = probationPractitionerDetails?.emailAddress

    if (probationPractitionerEmail.isNullOrBlank()) {
      log.warn("Cannot notify probation practitioner for referral {}: no email address on file", referral.id)
      return
    }

    val person = personRepository.findById(referral.personId)
      .orElseThrow { NotFoundException("Person not found for referral ${referral.id}") }

    val crn = when (val identifier = identifierValidator.validate(person.identifier)) {
      is PersonIdentifier.Crn -> identifier.value
      is PersonIdentifier.PrisonerNumber -> null
    }

    val personalisation = mapOf(
      "crn" to crn.orEmpty(),
      "popFullName" to "${person.firstName} ${person.lastName}",
      "referenceNumber" to referral.referenceNumber.orEmpty(),
      "issuesAndConcerns" to request.issuesAndConcerns?.identified.orEmpty(),
    )

    notifyService.sendEmail(icsFeedbackProbationPractitionerTemplateId, probationPractitionerEmail, personalisation)
    log.info("Notified probation practitioner for referral {} of issues and concerns identified", referral.id)
  }

  /**
   * Returns page data for create appointment, including supported appointment types and probation office locations.
   */
  @Transactional(readOnly = true)
  fun getCreateAppointmentReferenceData(caseReference: String): CreateAppointmentReferenceDataBffDto {
    referralLookupService.findByCaseIdentifier(caseReference)

    return CreateAppointmentReferenceDataBffDto(
      appointmentTypes = CREATE_APPOINTMENT_TYPE_OPTIONS,
      probationOfficeLocations = referenceDataService.getProbationOffices()
        .map { ProbationOfficeSummary(id = it.probationOfficeId, name = it.name) },
    )
  }

  /**
   * Returns appointment tab data grouped by whether the start time has passed in UK local time.
   */
  @Transactional(readOnly = true)
  fun getAppointmentsForReferral(caseReference: String): ReferralAppointmentsBffResponseDto {
    val referral = referralLookupService.findByCaseIdentifier(caseReference)

    val person = personRepository.findById(referral.personId)
      .orElseThrow { NotFoundException("Person not found for referral ${referral.referenceNumber}") }

    val now = LocalDateTime.now(clock)
    val appointments = appointmentIcsRepository.findByReferralIdAndTypesOrderByCreatedAtDesc(
      referral.id,
      SUPPORTED_CREATE_APPOINTMENT_TYPES,
    )
    val (pastAppointments, upcomingAppointments) = appointments.partition { it.appointmentDateTime.isBefore(now) }
    val icsFeedbackIdByAppointmentHistoryId = if (appointments.isEmpty()) {
      emptyMap()
    } else {
      appointmentIcsFeedbackRepository.findAllByAppointmentIcsIdIn(appointments.map { it.id })
        .associate { it.appointmentIcs.id to it.id }
    }

    fun summaries(appointments: List<AppointmentHistory>, isPast: Boolean): List<ReferralAppointmentSummaryDto> = appointments.map {
      val latestStatus = getLatestAppointmentStatus(it.appointment.id)
      val responseStatus = if (isPast && latestStatus == AppointmentStatusHistoryType.SCHEDULED) {
        AppointmentStatusHistoryType.NEEDS_FEEDBACK
      } else {
        latestStatus
      }
      ReferralAppointmentSummaryDto.from(it, responseStatus, icsFeedbackIdByAppointmentHistoryId[it.id])
    }

    return ReferralAppointmentsBffResponseDto(
      personDetails = ReferralAppointmentsPersonDetailsDto(
        firstName = person.firstName,
        lastName = person.lastName,
        dateOfBirth = person.dateOfBirth.toString(),
        crn = referral.personIdentifier,
      ),
      upcomingAppointments = summaries(upcomingAppointments, isPast = false),
      pastAppointments = summaries(pastAppointments, isPast = true),
    )
  }
}

private fun AppointmentType.toCreateAppointmentValue(): String = when (this) {
  AppointmentType.ICS -> "ics"
  AppointmentType.CONTACT_SESSION -> "contact"
  AppointmentType.PRE_RELEASE_SESSION -> "pre-release"
  AppointmentType.POST_RELEASE_SESSION -> "post-release"
  AppointmentType.HANDOVER_SESSION -> "handover"
}
