package com.hiczp.factorio.mcp

import com.hiczp.factorio.mcp.X64Instructions.*

/** The control owns both flag sets even when the binding slots come from a linked control. */
internal data class ControlFlags(val contexts: Long, val options: Long) {
    companion object {
        fun resolve(image: ElfImage, extent: Long): ControlFlags {
            val wrapper = image.symbol(ControlEntries.TRIGGER)
            val check = image.symbol(ControlEntries.TRIGGERED)
            val value = image.symbol(ControlEntries.VALUE_TRIGGERED)
            val frames = EhFrames(image)
            for (entry in listOf(wrapper, check, value)) frames.function(entry)
            return analyze(
                X64ControlFlow.resolve(image, wrapper),
                check.address - wrapper.address,
                X64ControlFlow.resolve(image, check),
                value.address - check.address,
                extent,
            )
        }

        fun analyze(
            wrapper: X64ControlFlow,
            checkTarget: Long,
            check: X64ControlFlow,
            valueTarget: Long,
            extent: Long,
        ): ControlFlags {
            fun X64ControlFlow.calls(target: Long) = instructions.filter {
                it.offset in reachable && it.operation == Operation.CALL && it.destination == Immediate(target)
            }
            val arguments = SysVArgumentFlow(wrapper)
            val call = wrapper.calls(checkTarget).single().offset
            require(arguments.register(call, 7) == SysVArgumentFlow.Reference(7))
            require(arguments.register(call, 6) == SysVArgumentFlow.Reference(6))
            // Cross-check the typed context and option references against the byte arguments
            // actually forwarded to the optimized value checks, for every binding slot.
            val uses = check.calls(valueTarget)
            require(uses.isNotEmpty())
            val scalars = ScalarExpression(check, mapOf(1 to 1L, 8 to 1L))
            fun field(argument: Int): Long {
                val address = checkNotNull(arguments.register(call, argument))
                require(address.argument == 7 && address.offset in 0 until extent)
                for (use in uses) {
                    var flag = scalars.before(use.offset, Register(argument, 1))
                    while (flag is ScalarExpression.Narrow) flag = flag.value
                    require(flag is ScalarExpression.Input &&
                        flag.field == SysVArgumentFlow.Read(SysVArgumentFlow.Reference(argument), 1)) {
                        "Control flag does not come from its original byte reference"
                    }
                }
                return address.offset
            }
            val contexts = field(1)
            val options = field(8)
            require(contexts != options) { "Control context and option flags overlap" }
            return ControlFlags(contexts, options)
        }
    }
}
