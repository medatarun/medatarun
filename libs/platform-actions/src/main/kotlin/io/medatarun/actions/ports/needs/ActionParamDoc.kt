package io.medatarun.actions.ports.needs

@Target(AnnotationTarget.PROPERTY)
annotation class ActionParamDoc(
    val name: String,
    /**
     * Description for end users. Can contain Markdown format.
     */
    val description: String = "",
    val order: Int = 0,
    /**
     * True when the value must not be written in logs nor in the audit table (passwords for example).
     */
    val redacted: Boolean = false
)
