package com.hiczp.factorio.mcp

/**
 * Typed semantic boundaries; each consumer still proves the selected body's optimized ABI and data
 * flow.
 */
internal object ControlEntries {
    const val ACTIVE =
        "_ZNK12ControlInput8isActiveEN15ControlContexts4EnumE9NamedBoolI22CheckIsUsedByActionTagES2_I17CheckModifiersTagES2_I17IgnoreBlockingTagE"
    const val VALUE_ACTIVE =
        "_ZNK17ControlInputValue8isActiveEN15ControlContexts4EnumERKS0_RK14ControlOptions9NamedBoolI19ContinuousActionTagES7_I22CheckIsUsedByActionTagES7_I17CheckModifiersTagES7_I17IgnoreBlockingTagE"
    const val TRIGGER = "_ZNK12ControlInput11triggeredByERK5Eventj"
    const val TRIGGERED =
        "_ZNK12ControlInput28triggeredByWithoutSideEffectERK5EventN15ControlContexts4EnumERKS3_RK14ControlOptionsj"
    const val VALUE_TRIGGERED = "_ZNK17ControlInputValue11triggeredByERK5EventN15ControlContexts4EnumERKS3_RK14ControlOptionsj"
    const val MODIFIERS =
        "_ZNK17ControlInputValue14checkModifiersE9NamedBoolI19ContinuousActionTagE"
    const val REQUIRED_MODIFIERS = "_ZNK17ControlInputValue23checkModifiersAreActiveEv"
}
