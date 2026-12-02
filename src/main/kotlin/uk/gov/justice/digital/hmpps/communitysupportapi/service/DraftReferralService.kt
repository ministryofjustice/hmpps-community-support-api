package uk.gov.justice.digital.hmpps.communitysupportapi.service

import jakarta.validation.ValidationException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.AdditionalInformationForTheDeliveryPartnerBffResponseDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.AdditionalSupportNeedsBffResponseDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.AreaConfirmationBffResponseDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.CheckDraftReferralDetailsBffResponseDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.CommunityServiceProviderBffResponseDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.NeedsInterpreterBffResponseDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.OffenceSentenceInfoBffResponseDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.ProbationPractitionerDetailsBffResponseDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.SelectionDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.SentenceCandidateDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.SentenceCandidatesDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.ServiceDaysPageDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.ServiceEndDatePageDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.TaskListStatusResponseDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.arns.CommunitySupportRiskDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.delius.CommunityManagerDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.delius.NDeliusOffenceAndSentenceDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.toTriState
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.value
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.Person
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.PersonAdditionalSupportNeeds
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.ProbationPractitionerDetails
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.Referral
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.ReferralOffenceSentence
import uk.gov.justice.digital.hmpps.communitysupportapi.entity.ReferralProviderAssignment
import uk.gov.justice.digital.hmpps.communitysupportapi.exception.NotFoundException
import uk.gov.justice.digital.hmpps.communitysupportapi.model.AdditionalSupportNeedsRequest
import uk.gov.justice.digital.hmpps.communitysupportapi.model.CommunityServiceProviderRequest
import uk.gov.justice.digital.hmpps.communitysupportapi.model.NeedsInterpreterRequest
import uk.gov.justice.digital.hmpps.communitysupportapi.model.Pdu
import uk.gov.justice.digital.hmpps.communitysupportapi.model.PersonIdentifier
import uk.gov.justice.digital.hmpps.communitysupportapi.model.ProbationOfficeSummary
import uk.gov.justice.digital.hmpps.communitysupportapi.model.UpdateOffenceSentenceRequest
import uk.gov.justice.digital.hmpps.communitysupportapi.model.UpdateProbationPractitionerDetailsRequest
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.CommunityServiceProviderRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.PduRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.PersonAdditionalSupportNeedsRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.PersonRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.ProbationPractitionerDetailsRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.ReferralCriminogenicNeedsRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.ReferralOffenceSentenceRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.ReferralProviderAssignmentRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.ReferralRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.repository.RiskInformationRepository
import uk.gov.justice.digital.hmpps.communitysupportapi.util.toFormattedDateOfBirthLong
import uk.gov.justice.digital.hmpps.communitysupportapi.validation.PersonIdentifierValidator
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.util.UUID

@Service
class DraftReferralService(
  private val referralRepository: ReferralRepository,
  private val referralCriminogenicNeedsRepository: ReferralCriminogenicNeedsRepository,
  private val personRepository: PersonRepository,
  private val personAdditionalSupportNeedsRepository: PersonAdditionalSupportNeedsRepository,
  private val riskInformationRepository: RiskInformationRepository,
  private val pduRepository: PduRepository,
  private val communityServiceProviderRepository: CommunityServiceProviderRepository,
  private val referralProviderAssignmentRepository: ReferralProviderAssignmentRepository,
  private val referralOffenceSentenceRepository: ReferralOffenceSentenceRepository,
  private val probationPractitionerDetailsRepository: ProbationPractitionerDetailsRepository,
  private val identifierValidator: PersonIdentifierValidator,
  private val nDeliusService: NDeliusService,
  private val cprProbationService: CprProbationService,
  private val riskInformationService: RiskInformationService,
  private val referenceDataService: ReferenceDataService,
) {
  private data class ReferralSupportNeedsContext(
    val referral: Referral,
    val person: Person,
    val additionalSupportNeeds: PersonAdditionalSupportNeeds?,
  )

  fun getAdditionalSupportNeedsForReferral(
    referralId: String,
  ): AdditionalSupportNeedsBffResponseDto {
    val context = getReferralSupportNeedsContext(UUID.fromString(referralId))

    context.additionalSupportNeeds?.let {
      return AdditionalSupportNeedsBffResponseDto.fromNeeds(context.person, it)
    }
    return AdditionalSupportNeedsBffResponseDto.fromPerson(context.person)
  }

  fun getInterpreterNeedsForReferral(
    referralId: String,
  ): NeedsInterpreterBffResponseDto {
    val context = getReferralSupportNeedsContext(UUID.fromString(referralId))

    return context.additionalSupportNeeds?.let {
      NeedsInterpreterBffResponseDto.from(context.person, it)
    } ?: throw NotFoundException("Interpreter needs not found for referral $referralId")
  }

  fun getAreaConfirmationDetails(referralId: UUID, providerId: UUID): AreaConfirmationBffResponseDto {
    val referral = referralRepository.findById(referralId)
      .orElseThrow { NotFoundException("Referral not found for id $referralId") }

    val person = personRepository.findById(referral.personId)
      .orElseThrow { NotFoundException("Person not found for referral $referralId") }

    val communityServiceProvider = communityServiceProviderRepository.findById(providerId)
      .orElseThrow { NotFoundException("Community Service Provider not found for id $providerId") }

    val associatedPdus =
      pduRepository.findByReferenceDataContractAreaId(communityServiceProvider.referenceDataContractArea.id)
        .map { it.name }
        .sorted()

    val identifier = identifierValidator.validate(person.identifier)
    val crn = if (identifier is PersonIdentifier.Crn) identifier.value else ""
    val dateOfBirth = person.dateOfBirth.toFormattedDateOfBirthLong()

    return AreaConfirmationBffResponseDto.from(communityServiceProvider, associatedPdus, crn, dateOfBirth)
  }

  @Transactional
  fun upsertAdditionalSupportNeeds(
    referralId: UUID,
    userId: UUID,
    request: AdditionalSupportNeedsRequest,
  ): AdditionalSupportNeedsBffResponseDto {
    val context = getReferralSupportNeedsContext(referralId)

    val personAdditionalSupportNeeds = if (context.additionalSupportNeeds == null) {
      createSupportNeeds(referralId, context.person.id, request, userId)
    } else {
      updateSupportNeeds(context.additionalSupportNeeds, request, userId)
    }

    return AdditionalSupportNeedsBffResponseDto.fromNeeds(context.person, personAdditionalSupportNeeds)
  }

  @Transactional
  fun upsertNeedsInterpreter(
    referralId: UUID,
    userId: UUID,
    request: NeedsInterpreterRequest,
  ): NeedsInterpreterBffResponseDto {
    val context = getReferralSupportNeedsContext(referralId)
    val personAdditionalSupportNeeds = if (context.additionalSupportNeeds == null) {
      createNeedsInterpreter(referralId, context.person.id, request, userId)
    } else {
      updateNeedsInterpreter(context.additionalSupportNeeds, request, userId)
    }

    return NeedsInterpreterBffResponseDto.from(context.person, personAdditionalSupportNeeds)
  }

  @Transactional
  fun upsertCommunityServiceProvider(
    referralId: UUID,
    request: CommunityServiceProviderRequest,
  ): CommunityServiceProviderBffResponseDto {
    val referral = referralRepository.findById(referralId)
      .orElseThrow { NotFoundException("Referral not found for id $referralId") }

    val communityServiceProvider = communityServiceProviderRepository.findById(request.communityServiceProviderId)
      .orElseThrow { NotFoundException("Community Service Provider not found for id ${request.communityServiceProviderId}") }

    // This is a temporary solution to ensure that only one provider assignment exists for a referral.
    // IPB-2532 is done to remove providing community service provider from the referral entity.
    val existingAssignments = referralProviderAssignmentRepository.findByReferralId(referralId)
    if (existingAssignments.isNotEmpty()) {
      referralProviderAssignmentRepository.deleteAll(existingAssignments)
    }

    val providerAssignment = ReferralProviderAssignment(
      id = UUID.randomUUID(),
      referral = referral,
      referenceDataCommunityServiceProvider = communityServiceProvider,
      createdAt = LocalDateTime.now(),
    )
    referralProviderAssignmentRepository.save(providerAssignment)

    return CommunityServiceProviderBffResponseDto.from(referralId, communityServiceProvider)
  }

  private fun createSupportNeeds(
    referralId: UUID,
    personId: UUID,
    request: AdditionalSupportNeedsRequest,
    createdBy: UUID,
  ): PersonAdditionalSupportNeeds {
    val normalisedRequest = request.normaliseAgainstNeedsAdditionalSupport()
    val supportNeeds = PersonAdditionalSupportNeeds(
      id = UUID.randomUUID(),
      referralId = referralId,
      personId = personId,
      additionalSupportNeeded = normalisedRequest.needsAdditionalSupport,
      physicalHealthDetails = normalisedRequest.physicalHealth,
      mentalEmotionalHealthDetails = normalisedRequest.mentalEmotionalHealth,
      neurodiversityDetails = normalisedRequest.neurodiversity,
      locationTravelDetails = normalisedRequest.locationTravel,
      caringResponsibilitiesDetails = normalisedRequest.caringResponsibilities,
      employmentResponsibilitiesDetails = normalisedRequest.employmentResponsibilities,
      diversityDetails = normalisedRequest.diversity,
      anythingElseDetails = normalisedRequest.anythingElse,
      createdBy = createdBy,
      createdAt = OffsetDateTime.now(),
    )
    return personAdditionalSupportNeedsRepository.save(supportNeeds)
  }

  private fun updateSupportNeeds(
    existingRecord: PersonAdditionalSupportNeeds,
    newRecord: AdditionalSupportNeedsRequest,
    updatedBy: UUID,
  ): PersonAdditionalSupportNeeds {
    val normalisedRequest = newRecord.normaliseAgainstNeedsAdditionalSupport()
    val supportNeeds = PersonAdditionalSupportNeeds(
      id = existingRecord.id,
      referralId = existingRecord.referralId,
      personId = existingRecord.personId,
      additionalSupportNeeded = normalisedRequest.needsAdditionalSupport,
      physicalHealthDetails = normalisedRequest.physicalHealth,
      mentalEmotionalHealthDetails = normalisedRequest.mentalEmotionalHealth,
      neurodiversityDetails = normalisedRequest.neurodiversity,
      locationTravelDetails = normalisedRequest.locationTravel,
      caringResponsibilitiesDetails = normalisedRequest.caringResponsibilities,
      employmentResponsibilitiesDetails = normalisedRequest.employmentResponsibilities,
      diversityDetails = normalisedRequest.diversity,
      anythingElseDetails = normalisedRequest.anythingElse,
      interpreterNeeded = existingRecord.interpreterNeeded,
      interpreterLanguage = existingRecord.interpreterLanguage,
      createdBy = existingRecord.createdBy,
      createdAt = existingRecord.createdAt,
      updatedBy = updatedBy,
      updatedAt = OffsetDateTime.now(),
    )
    return personAdditionalSupportNeedsRepository.save(supportNeeds)
  }

  private fun createNeedsInterpreter(
    referralId: UUID,
    personId: UUID,
    request: NeedsInterpreterRequest,
    createdBy: UUID,
  ): PersonAdditionalSupportNeeds {
    val normalisedRequest = request.normaliseAgainstNeedsInterpreter()
    val supportNeeds = PersonAdditionalSupportNeeds(
      id = UUID.randomUUID(),
      referralId = referralId,
      personId = personId,
      interpreterLanguage = normalisedRequest.language,
      interpreterNeeded = normalisedRequest.needsInterpreter,
      createdBy = createdBy,
      createdAt = OffsetDateTime.now(),
    )
    return personAdditionalSupportNeedsRepository.save(supportNeeds)
  }

  private fun updateNeedsInterpreter(
    existingRecord: PersonAdditionalSupportNeeds,
    newRecord: NeedsInterpreterRequest,
    updatedBy: UUID,
  ): PersonAdditionalSupportNeeds {
    val normalisedRecord = newRecord.normaliseAgainstNeedsInterpreter()
    val copyRecord = existingRecord.copy(
      interpreterLanguage = normalisedRecord.language,
      interpreterNeeded = normalisedRecord.needsInterpreter,
      updatedBy = updatedBy,
      updatedAt = OffsetDateTime.now(),
    )
    return personAdditionalSupportNeedsRepository.save(copyRecord)
  }

  private fun getReferralSupportNeedsContext(referralId: UUID): ReferralSupportNeedsContext {
    val referral = referralRepository.findById(referralId)
      .orElseThrow { NotFoundException("Referral not found for id $referralId") }

    val person = personRepository.findById(referral.personId)
      .orElseThrow { NotFoundException("Person not found for referral $referralId") }

    val additionalSupportNeeds = personAdditionalSupportNeedsRepository.findByReferralId(referralId)

    return ReferralSupportNeedsContext(
      referral = referral,
      person = person,
      additionalSupportNeeds = additionalSupportNeeds,
    )
  }

  fun getTaskListStatus(referralId: UUID): TaskListStatusResponseDto? {
    val referral = referralRepository.findById(referralId)
      .orElseThrow { NotFoundException("Referral not found for id $referralId") }

    val additionalSupportNeeds = personAdditionalSupportNeedsRepository.findByReferralId(referralId)

    val riskInfo = riskInformationRepository.findByReferralId(referralId)

    val criminogenicNeeds = referralCriminogenicNeedsRepository.findByReferralId(referralId)

    val communityServiceProvider = communityServiceProviderRepository.findByReferralId(referralId)

    val person = personRepository.findById(referral.personId)
      .orElseThrow { NotFoundException("Person not found for referral $referralId") }

    val communityManager = getCommunityManagerFromNDelius(referralId)

    val probationPractitionerDetails = probationPractitionerDetailsRepository.findByReferralId(referralId)
    val offenceSentence = referralOffenceSentenceRepository.findByReferralId(referralId)

    return TaskListStatusResponseDto.from(
      referral,
      person,
      additionalSupportNeeds,
      riskInfo,
      criminogenicNeeds,
      communityServiceProvider,
      communityManager,
      probationPractitionerDetails,
      offenceSentence,
    )
  }

  fun getOffenceSentenceDetails(referralId: UUID, sentenceId: String? = null): OffenceSentenceInfoBffResponseDto {
    val referral = referralRepository.findById(referralId)
      .orElseThrow { NotFoundException("Referral not found for id $referralId") }

    val person = personRepository.findById(referral.personId)
      .orElseThrow { NotFoundException("Person not found for referral $referralId") }

    val crn = getCrnForSentence(person)
      ?: throw ValidationException("Cannot retrieve offence sentence details for a person identified by prison number")

    val saved = referralOffenceSentenceRepository.findByReferralId(referralId)
    if (saved?.sentenceEventId != null) {
      if (sentenceId != null && sentenceId != saved.sentenceEventId.toString()) {
        throw ValidationException("Selected sentence has changed")
      }
      return OffenceSentenceInfoBffResponseDto.from(person, crn, saved)
    }

    val candidates = nDeliusService.getOffenceAndSentenceByCrn(crn)
    if (candidates.size != 1) throw ValidationException("A sentence must be selected for referral $referralId")
    if (sentenceId != null && sentenceId != candidates.single().eventId.toString()) {
      throw ValidationException("Selected sentence is no longer available")
    }
    val preview = ReferralOffenceSentence(
      id = UUID.randomUUID(),
      referral = referral,
      personId = person.id,
      expectedReleaseDate = saved?.expectedReleaseDate,
      hasLicenceConditionsOrZones = saved?.hasLicenceConditionsOrZones,
      licenceConditionsOrZonesDetails = saved?.licenceConditionsOrZonesDetails,
      createdAt = OffsetDateTime.now(),
      createdBy = referral.createdBy,
    )
    selectCandidateSentence(preview, candidates.single())
    return OffenceSentenceInfoBffResponseDto.from(person, crn, preview)
  }

  fun getSentenceCandidates(referralId: UUID): SentenceCandidatesDto {
    val referral = referralRepository.findById(referralId)
      .orElseThrow { NotFoundException("Referral not found for id $referralId") }
    val person = personRepository.findById(referral.personId)
      .orElseThrow { NotFoundException("Person not found for referral $referralId") }
    val crn = getCrnForSentence(person) ?: throw ValidationException("No CRN available for referral $referralId")
    return SentenceCandidatesDto(
      candidates = nDeliusService.getOffenceAndSentenceByCrn(crn).sortedBy { it.eventId }.map(SentenceCandidateDto::from),
      selectedSentenceId = referralOffenceSentenceRepository.findByReferralId(referralId)?.sentenceEventId?.toString(),
    )
  }

  @Transactional
  fun selectSentence(referralId: UUID, userId: UUID, sentenceId: String): OffenceSentenceInfoBffResponseDto {
    val referral = referralRepository.findById(referralId)
      .orElseThrow { NotFoundException("Referral not found for id $referralId") }
    if (referral.submittedEvent != null) throw ValidationException("Cannot change sentence for a submitted referral")
    val person = personRepository.findById(referral.personId)
      .orElseThrow { NotFoundException("Person not found for referral $referralId") }
    val crn = getCrnForSentence(person) ?: throw ValidationException("No CRN available for referral $referralId")
    val selectedId = sentenceId.toLongOrNull() ?: throw ValidationException("Invalid sentence identifier")
    val existing = referralOffenceSentenceRepository.findByReferralId(referralId)
    if (existing?.sentenceEventId == selectedId) return OffenceSentenceInfoBffResponseDto.from(person, crn, existing)
    val candidate = nDeliusService.getOffenceAndSentenceByCrn(crn).find { it.eventId == selectedId }
      ?: throw ValidationException("Selected sentence is no longer available")
    val record = existing ?: ReferralOffenceSentence(
      id = UUID.randomUUID(),
      referral = referral,
      personId = person.id,
      createdAt = OffsetDateTime.now(),
      createdBy = userId,
    )
    selectCandidateSentence(record, candidate)
    record.updatedAt = OffsetDateTime.now()
    record.updatedBy = userId
    return OffenceSentenceInfoBffResponseDto.from(person, crn, referralOffenceSentenceRepository.save(record))
  }

  @Transactional
  fun upsertOffenceSentenceDetails(
    referralId: UUID,
    userId: UUID,
    request: UpdateOffenceSentenceRequest,
  ): OffenceSentenceInfoBffResponseDto {
    val referral = referralRepository.findById(referralId)
      .orElseThrow { NotFoundException("Referral not found for id $referralId") }
    if (referral.submittedEvent != null) throw ValidationException("Cannot change sentence for a submitted referral")

    val person = personRepository.findById(referral.personId)
      .orElseThrow { NotFoundException("Person not found for referral $referralId") }

    val crn = getCrnForSentence(person).orEmpty()

    val validatedRequest = request.validateAndNormalise()

    if (validatedRequest.sentenceId != null) selectSentence(referralId, userId, validatedRequest.sentenceId)
    val record = referralOffenceSentenceRepository.findByReferralId(referralId)
      ?: throw ValidationException("A sentence must be selected for referral $referralId")
    if (record.sentenceEventId == null) throw ValidationException("A sentence must be selected for referral $referralId")
    record.hasLicenceConditionsOrZones = validatedRequest.hasLicenceConditionsOrZones
    record.licenceConditionsOrZonesDetails = validatedRequest.licenceConditionsOrZonesDetails
    record.updatedAt = OffsetDateTime.now()
    record.updatedBy = userId
    return OffenceSentenceInfoBffResponseDto.from(person, crn, referralOffenceSentenceRepository.save(record))
  }

  fun getAdditionalInformationForTheDeliveryPartner(referralId: UUID): AdditionalInformationForTheDeliveryPartnerBffResponseDto {
    val referral = referralRepository.findById(referralId)
      .orElseThrow { NotFoundException("Referral not found for id $referralId") }

    val person = personRepository.findById(referral.personId)
      .orElseThrow { NotFoundException("Person not found for referral $referralId") }
    return AdditionalInformationForTheDeliveryPartnerBffResponseDto.from(person, referral)
  }

  @Transactional
  fun updateAdditionalInformationForTheDeliveryPartner(
    referralId: UUID,
    selection: SelectionDto,
    updatedAt: OffsetDateTime,
  ): AdditionalInformationForTheDeliveryPartnerBffResponseDto {
    val referral = referralRepository.findById(referralId)
      .orElseThrow { NotFoundException("Referral not found for id $referralId") }

    val person = personRepository.findById(referral.personId)
      .orElseThrow { NotFoundException("Person not found for referral $referralId") }

    referral.hasAdditionalInformationForTheDeliveryPartner = selection.toTriState()
    referral.additionalInformationForTheDeliveryPartner = selection.value()
    referral.updatedAt = updatedAt

    referralRepository.save(referral)
    return AdditionalInformationForTheDeliveryPartnerBffResponseDto.from(person, referral)
  }

  fun getCommunityManagerFromNDelius(referralId: UUID): CommunityManagerDto? {
    val referral = referralRepository.findById(referralId)
      .orElseThrow { NotFoundException("Referral not found for id $referralId") }

    val person = personRepository.findById(referral.personId)
      .orElseThrow { NotFoundException("Person not found for referral $referralId") }

    val crn = getCrn(person)
      ?: throw ValidationException("Cannot retrieve Probation Practitioner details for a person identified by prison number")

    return nDeliusService.getCommunityManagerByIdentifier(crn)
  }

  @Transactional
  fun upsertProbationPractitionerDetails(
    referralId: UUID,
    userId: UUID,
    request: UpdateProbationPractitionerDetailsRequest,
  ): ProbationPractitionerDetailsBffResponseDto {
    referralRepository.findById(referralId)
      .orElseThrow { NotFoundException("Referral not found for id $referralId") }

    val existingRecord = probationPractitionerDetailsRepository.findByReferralId(referralId)

    val savedRecord = if (existingRecord == null) {
      probationPractitionerDetailsRepository.save(
        ProbationPractitionerDetails(
          id = UUID.randomUUID(),
          referralId = referralId,
          name = request.name,
          jobRole = request.jobRole,
          emailAddress = request.emailAddress,
          pdu = request.pduId,
          probationOffice = request.probationOfficeId,
          teamPhoneNumber = request.teamPhoneNumber,
          phoneNumber = request.phoneNumber,
          ppDetailsFoundAndCorrect = request.ppDetailsFoundAndCorrect,
          updatedAt = OffsetDateTime.now(),
          updatedBy = userId,
        ),
      )
    } else {
      existingRecord.name = request.name
      existingRecord.jobRole = request.jobRole
      existingRecord.emailAddress = request.emailAddress
      existingRecord.pdu = request.pduId
      existingRecord.probationOffice = request.probationOfficeId
      existingRecord.teamPhoneNumber = request.teamPhoneNumber
      existingRecord.phoneNumber = request.phoneNumber
      existingRecord.ppDetailsFoundAndCorrect = request.ppDetailsFoundAndCorrect
      existingRecord.updatedAt = OffsetDateTime.now()
      existingRecord.updatedBy = userId
      probationPractitionerDetailsRepository.save(existingRecord)
    }

    return buildResponseFromEntity(savedRecord)
  }

  private fun buildResponseFromEntity(entity: ProbationPractitionerDetails): ProbationPractitionerDetailsBffResponseDto {
    val pdu = entity.pdu?.let { pduId ->
      pduRepository.findNameById(pduId)?.let { pduName -> Pdu(id = pduId, name = pduName) }
    }
    val probationOffice = entity.probationOffice?.let { officeId ->
      referenceDataService.getProbationOfficeNameById(officeId)
        ?.let { officeName -> ProbationOfficeSummary(id = officeId, name = officeName) }
    }

    return ProbationPractitionerDetailsBffResponseDto.from(entity, pdu, probationOffice)
  }

  private fun getCrn(person: Person): String? = when (
    val identifier = identifierValidator.validate(person.identifier)
  ) {
    is PersonIdentifier.Crn -> identifier.value
    is PersonIdentifier.PrisonerNumber -> null
  }

  private fun getCrnForSentence(person: Person): String? = when (
    val identifier = identifierValidator.validate(person.identifier)
  ) {
    is PersonIdentifier.Crn -> identifier.value
    is PersonIdentifier.PrisonerNumber -> cprProbationService.getPersonDetails(identifier).person.knownCrns.firstOrNull()
  }

  fun getCheckDraftReferralDetailsPage(referralId: UUID): CheckDraftReferralDetailsBffResponseDto {
    val referral = referralRepository.findById(referralId)
      .orElseThrow { NotFoundException("Referral not found for id $referralId") }
    val person = personRepository.findById(referral.personId)
      .orElseThrow { NotFoundException("Person not found for referral $referralId") }
    val identifier = identifierValidator.validate(person.identifier)
    val cprPerson = cprProbationService.getPersonDetails(identifier)
    val personalDetailsAndCircumstances = nDeliusService.getPersonalDetailsAndCircumstances(cprPerson)
    val communitySupportRiskDto: CommunitySupportRiskDto = riskInformationService.getRoshRisksByReferralId(referralId)
    val nationalities = cprPerson.additionalDetails?.nationalities ?: emptyList()
    val personAdditionalSupportNeeds = personAdditionalSupportNeedsRepository.findByReferralId(referralId)
      ?: throw NotFoundException("Additional support needs not found for referral $referralId")

    val criminogenicNeeds = referralCriminogenicNeedsRepository.findByReferralId(referralId)
      ?: throw NotFoundException("Criminogenic needs not found for referral $referralId")

    val communityServiceProvider = communityServiceProviderRepository.findByReferralId(referralId)
      ?: throw NotFoundException("Community service not found for referral $referralId")

    val offenceSentenceInfo = referralOffenceSentenceRepository.findByReferralId(referralId)
      ?: throw NotFoundException("Offence sentence not found for referral $referralId")

    val ppDetails = getProbationPractitionerDetailsForReferral(referralId)

    return CheckDraftReferralDetailsBffResponseDto.from(
      referral,
      person,
      cprPerson,
      identifier,
      personalDetailsAndCircumstances,
      communitySupportRiskDto,
      nationalities,
      personAdditionalSupportNeeds,
      criminogenicNeeds,
      communityServiceProvider.referenceDataContractArea.area,
      offenceSentenceInfo,
      ppDetails,
    )
  }

  fun getServiceEndDatePage(referralId: UUID): ServiceEndDatePageDto = ServiceEndDatePageDto.from(
    referralRepository.findById(referralId)
      .orElseThrow { NotFoundException("Referral not found for id $referralId") },
  )

  fun getServiceDaysPage(referralId: UUID): ServiceDaysPageDto = ServiceDaysPageDto.from(
    referralRepository.findById(referralId)
      .orElseThrow { NotFoundException("Referral not found for id $referralId") },
  )

  fun getProbationPractitionerDetailsForReferral(referralId: UUID): ProbationPractitionerDetailsBffResponseDto? {
    val probationPractitionerDetails = probationPractitionerDetailsRepository.findByReferralId(referralId)

    if (probationPractitionerDetails != null) {
      return buildResponseFromEntity(probationPractitionerDetails)
    }

    val communityManagerDto = getCommunityManagerFromNDelius(referralId)

    if (communityManagerDto != null) {
      val pdu = communityManagerDto.communityManager?.pdu?.let { pduName ->
        pduRepository.findByName(pduName)?.let { Pdu(id = it.id, name = it.name) }
      }
      val probationOffice = communityManagerDto.communityManager?.officeName?.let { officeName ->
        referenceDataService.getProbationOfficeIdByName(officeName)
          ?.let { officeId -> ProbationOfficeSummary(id = officeId, name = officeName) }
      }
      return ProbationPractitionerDetailsBffResponseDto.from(communityManagerDto, pdu, probationOffice)
    }

    return ProbationPractitionerDetailsBffResponseDto.empty()
  }

  private fun selectCandidateSentence(record: ReferralOffenceSentence, candidate: NDeliusOffenceAndSentenceDto) {
    record.sentenceEventId = candidate.eventId
    record.offence = candidate.offence.description
    record.offenceSubCategory = candidate.offenceSubCategory.description
    record.outcome = candidate.outcome.description
    record.sentenceEndDate = candidate.sentenceEndDate?.toLocalDate()
  }
}
