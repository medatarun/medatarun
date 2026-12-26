package io.medatarun.actions.internal

import io.medatarun.actions.ports.needs.ActionAuditFailed
import io.medatarun.actions.ports.needs.ActionAuditReceived
import io.medatarun.actions.ports.needs.ActionAuditRecorder
import io.medatarun.actions.ports.needs.ActionAuditRejected
import io.medatarun.actions.ports.needs.ActionAuditSucceeded
import org.slf4j.Logger
import org.slf4j.LoggerFactory

internal class ActionAuditRecorderLogger : ActionAuditRecorder {
    override fun onActionReceived(event: ActionAuditReceived) {
        logger.atInfo()
            .addKeyValue("actorDisplayName", event.actorDisplayName)
            .addKeyValue("group", event.actionGroupKey)
            .addKeyValue("key", event.actionKey)
            .addKeyValue("source", event.source)
            .addKeyValue("actionInstanceId", event.actionInstanceId.value)
            .addKeyValue("actorId", event.actorId?.asString())
            .addKeyValue("payload", event.payloadSerialized)
            .log("action.received")
    }

    override fun onActionRejected(event: ActionAuditRejected) {
        logger.atInfo()
            .addKeyValue("actionInstanceId", event.actionInstanceId.value)
            .addKeyValue("code", event.code)
            .addKeyValue("message", event.message)
            .log("action.rejected")
    }

    override fun onActionSucceeded(event: ActionAuditSucceeded) {
        logger.atInfo()
            .addKeyValue("actionInstanceId", event.actionInstanceId.value)
            .log("action.succeeded")
    }

    override fun onActionFailed(event: ActionAuditFailed) {
        logger.atInfo()
            .addKeyValue("actionInstanceId", event.actionInstanceId.value)
            .addKeyValue("code", event.code)
            .addKeyValue("message", event.message)
            .log("action.failed")
    }

    private companion object {
        private val logger: Logger = LoggerFactory.getLogger(ActionAuditRecorderLogger::class.java)
    }
}
