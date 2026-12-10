package uk.gov.justice.digital.hmpps.communitysupportapi.service

import jakarta.validation.ValidationException
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import uk.gov.justice.digital.hmpps.communitysupportapi.client.NDeliusClient
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.delius.CommunityManagerDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.delius.NDeliusOffenceAndSentenceDto
import uk.gov.justice.digital.hmpps.communitysupportapi.exception.NotFoundException
import uk.gov.justice.digital.hmpps.communitysupportapi.model.PersonAggregate
import uk.gov.justice.digital.hmpps.communitysupportapi.model.PersonDetailsAndCircumstances
import uk.gov.justice.digital.hmpps.communitysupportapi.model.PersonIdentifier

@Service
class NDeliusService(
  private val nDeliusClient: NDeliusClient,
) {
  companion object {
    private val log = LoggerFactory.getLogger(this::class.java)
  }

  fun getPersonalDetailsAndCircumstancesByIdentifier(identifier: String): PersonDetailsAndCircumstances {
    log.debug("Fetching Circumstances for crn {}", identifier)
    val personalCircumstances = nDeliusClient.getPersonalDetailsAndCircumstancesByCrn(identifier)
    log.debug("Fetching HomeOffice Interest for crn {}", identifier)
    val homeOfficeInterest = nDeliusClient.getHomeOfficeInterestByCrn(identifier)

    return PersonDetailsAndCircumstances.from(personalCircumstances, homeOfficeInterest)
  }

  fun getPersonalDetailsAndCircumstances(cprPerson: PersonAggregate): PersonDetailsAndCircumstances = when (val identifier = cprPerson.person.identifier) {
    is PersonIdentifier.Crn -> getPersonalDetailsAndCircumstancesByIdentifier(identifier.value)

    is PersonIdentifier.PrisonerNumber -> {
      if (cprPerson.person.knownCrns.isNotEmpty()) {
        val crn = cprPerson.person.knownCrns.first()
        getPersonalDetailsAndCircumstancesByIdentifier(crn)
      } else {
        log.warn("No known CRN found for person with prison identifier {}", identifier.value)
        PersonDetailsAndCircumstances()
      }
    }
  }

  fun getCommunityManagerByIdentifier(identifier: String): CommunityManagerDto? {
    log.debug("Fetching Community Manager for crn {}", identifier)
    try {
      return nDeliusClient.getCommunityManagerByCrn(identifier)
    } catch (_: NotFoundException) {
      log.warn("Unable to find community manager for crn {}", identifier)
      return null
    } catch (_: ValidationException) {
      log.warn("Unable to find community manager for crn {}, ValidationException returned", identifier)
      return null
    }
  }

  fun getOffenceAndSentenceByCrn(crn: String): List<NDeliusOffenceAndSentenceDto> = nDeliusClient.getOffenceAndSentence(crn)

  /**
   * An optimistic function to find the most recent offence and sentence data for a person.
   * If we encounter an edge case (e.g. multiple records with some null'd end dates), we throw
   * an error.  If we can find something that resembles the relevant offence, we'll return it.
   */
  fun attemptToFindMostRecentOffenceAndSentenceDataForCrn(crn: String): NDeliusOffenceAndSentenceDto {
    log.debug("Fetching Offence and Sentence for crn {}", crn)
    val offenceAndSentence = nDeliusClient.getOffenceAndSentence(crn)

    when (offenceAndSentence.size) {
      0 -> throw NotFoundException("No offence and sentence data found for crn: $crn")

      1 -> {
        log.debug("Single offence and sentence record found for crn {}", crn)
        return offenceAndSentence.first()
      }

      else -> log.debug("Multiple offence and sentence records found for crn {}", crn)
    }

    // These are best-guess handling of edge cases.  We will need re-evaluate these against real
    // data and business rules.
    if (offenceAndSentence.any { it.sentenceEndDate == null } && offenceAndSentence.any { it.sentenceEndDate != null }) {
      log.debug("Multiple offence and sentence records found for crn {} with mixed sentence end dates", crn)
      throw ValidationException("Multiple offence and sentence records found for crn $crn with mixed sentence end dates")
    } else if (offenceAndSentence.all { it.sentenceEndDate == null }) {
      log.debug("Multiple offence and sentence records found for crn {} with no sentence end dates", crn)
      throw ValidationException("Multiple offence and sentence records found for crn $crn with no sentence end dates")
    }

    return offenceAndSentence.maxBy { it.sentenceEndDate!! }
  }
}
