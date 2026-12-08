package uk.gov.justice.digital.hmpps.communitysupportapi.service

import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Service
import uk.gov.service.notify.NotificationClient

@Service
class NotifyService(
  private val notifyClient: NotificationClient,
  @Value($$"${notify.enabled:true}") private val notifyEnabled: Boolean,
) {
  fun sendEmail(templateId: String, emailAddress: String, personalisation: Map<String, Any>) {
    if (!notifyEnabled) {
      log.info("Notify is disabled, skipping email to template {}", templateId)
      return
    }
    notifyClient.sendEmail(templateId, emailAddress, personalisation, null)
  }

  companion object {
    private val log = LoggerFactory.getLogger(NotifyService::class.java)
  }
}
