package uk.gov.justice.digital.hmpps.communitysupportapi.controller

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpMethod.GET
import org.springframework.test.web.reactive.server.expectBody
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.JcsStartBffDto
import uk.gov.justice.digital.hmpps.communitysupportapi.dto.QuestionGroupBffDto
import uk.gov.justice.digital.hmpps.communitysupportapi.integration.IntegrationTestBase
import uk.gov.justice.digital.hmpps.communitysupportapi.integration.ReferralTestSupport

class ReportsControllerIntegrationTest : IntegrationTestBase() {

  @Autowired
  private lateinit var referralHelper: ReferralTestSupport

  @Test
  fun `should return unauthorized without a token`() {
    assertUnauthorized(GET, "/bff/referral/AB1234CD/report/add/jcs")
  }

  @Test
  fun `should return forbidden without the required role`() {
    assertForbiddenNoRole(GET, "/bff/referral/AB1234CD/report/add/jcs")
  }

  @Test
  fun `should return the referral person's first name`() {
    val referral = referralHelper.createReferral()

    webTestClient.get()
      .uri("/bff/referral/${referral.referenceNumber}/report/add/jcs")
      .headers(setAuthorisation())
      .exchange()
      .expectStatus().isOk
      .expectBody<JcsStartBffDto>()
      .consumeWith { response ->
        assertThat(response.responseBody!!.firstName).isEqualTo("John")
      }
  }

  @Test
  fun `should return not found for an unknown referral`() {
    assertNotFound(GET, "/bff/referral/ZZ9999ZZ/report/add/jcs")
  }

  @Test
  fun `should return one stub JCS question with two answers`() {
    val referral = referralHelper.createReferral()

    val group = webTestClient.get()
      .uri("/bff/referral/${referral.referenceNumber}/report/jcs/questions/1")
      .headers(setAuthorisation())
      .exchange()
      .expectStatus().isOk
      .expectBody<QuestionGroupBffDto>()
      .returnResult().responseBody!!

    assertThat(group.groupName).isEqualTo("Social capital statements")
    assertThat(group.ordinal).isEqualTo(1)
    assertThat(group.size).isEqualTo(1)
    assertThat(group.questions).hasSize(1)
    assertThat(group.questions.single().possibleAnswers?.map { it.value }).containsExactly("Yes", "No")
  }
}
