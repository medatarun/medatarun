---
sidebar_position: 40
---

# Write logs

Medatarun logs with SLF4J. Follow these four rules when you add a log.

1. Put each piece of data in its own field, not in the message text.

   ```kotlin
   logger.atInfo().addKeyValue("reason", "invalid_token").log("auth.rejected")
   ```

2. Use the [OpenTelemetry field names](https://opentelemetry.io/docs/specs/semconv/registry/attributes/) when they exist, such as `user.id` or `error.type`.

3. Don't repeat the user, the IP address or the path of the request. Medatarun already adds them to every log written during a request.

4. Set `redacted = true` on every action parameter that holds a secret. Its value then stays out of the logs and the audit.
