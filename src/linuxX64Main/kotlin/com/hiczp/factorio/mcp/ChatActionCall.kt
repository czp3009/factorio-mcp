package com.hiczp.factorio.mcp

import com.hiczp.factorio.mcp.X64Instructions.*

/** Derive the action and its owned string from the native console submission and cleanup. */
internal data class ChatActionCall(val type: Int, val size: Long, val discriminator: Long, val payload: Long) {
    companion object {
        private const val CALLBACK =
            "_ZNSt17_Function_handlerIFvvEZN20CommonMapInteraction18toggleConsoleInputEbE3\$_0E9_M_invokeERKSt9_Any_data"
        private const val DESTROY = "_ZN11InputAction12destroyValueEv"
        private const val SEND = "_ZNK6Player15sendToListenersEO11InputAction"

        fun resolve(image: ElfImage, string: NativeStringLayout): ChatActionCall {
            val caller = image.symbol(CALLBACK)
            val destroy = image.symbol(DESTROY)
            val send = image.symbol(SEND)
            EhFrames(image).function(caller)
            val size =
                VectorElementSize.resolve(image, "_ZNSt6vectorI11InputActionSaIS0_EED2Ev", DESTROY)
            return analyze(
                X64ControlFlow.resolve(image, caller),
                size,
                destroy.address - caller.address,
                send.address - caller.address,
                ChatActionHeader.resolve(image, size),
                string,
            )
        }

        fun analyze(
            flow: X64ControlFlow,
            size: Long,
            destroy: Long,
            send: Long,
            discriminator: Long,
            string: NativeStringLayout,
        ): ChatActionCall {
            require(size in 2..4096 && destroy != send && discriminator in 0..size - 2)
            fun calls(target: Long) =
                flow.instructions.filter {
                    it.offset in flow.reachable &&
                        it.operation == Operation.CALL &&
                        it.destination == Immediate(target)
                }

            val submission =
                calls(send).singleOrNull() ?: error("Chat action submission is absent or ambiguous")
            val destruction =
                calls(destroy).singleOrNull()
                    ?: error("Normal chat action destruction is absent or ambiguous")
            val locals = SysVLocalArgument(flow)
            val value = locals.argument(submission.offset, 6, size.toInt())
            require(locals.argument(destruction.offset, 7, size.toInt()) == value) {
                "Chat callback submits and destroys different local actions"
            }
            val pending = ArrayDeque(flow.successors.getValue(submission.offset))
            val visited = mutableSetOf<Long>()
            while (pending.isNotEmpty()) {
                val site = pending.removeFirst()
                if (site == destruction.offset || !visited.add(site)) continue
                require(
                    site != submission.offset && flow.successors.getValue(site).isNotEmpty()
                ) {
                    "Inlined chat action can replay or exit before destruction"
                }
                pending.addAll(flow.successors.getValue(site))
            }
            val type = inlinedType(flow, submission.offset, value, discriminator)
            val payload = ChatActionPayload.resolve(
                flow, locals, submission.offset, value, size, discriminator, string
            )
            return ChatActionCall(type, size, discriminator, payload)
        }

        private fun inlinedType(
            flow: X64ControlFlow,
            submission: Long,
            value: Long,
            field: Long,
        ): Int {
            require(field in 0..4094)
            val prefix = flow.reaching(submission)
            val frame = SysVLocalArgument(prefix)
            val bytes = value + field until value + field + 2
            for (instruction in prefix.instructions.filter { it.offset in prefix.reachable }) {
                if (instruction.offset == submission) continue
                val registers = frame.registers(instruction.offset)
                // The callback can borrow its inline string but must not publish the action header.
                if (instruction.operation == Operation.CALL) {
                    require(
                        listOf(7, 6, 2, 1, 8, 9).none {
                            registers[it]?.let { at -> at <= bytes.last && at >= value } == true
                        }
                    ) {
                        "Inlined chat discriminator is exposed before submission"
                    }
                }
                if (
                    instruction.destination is Memory &&
                        instruction.source is Register &&
                        instruction.operation == Operation.MOV
                ) {
                    val pointer = registers[instruction.source.number]
                    require(pointer == null || pointer !in value..bytes.last) {
                        "Inlined chat discriminator has a saved alias"
                    }
                }
            }
            return bytes
                .mapIndexed { index, location ->
                    val pending = ArrayDeque(prefix.predecessors[submission].orEmpty())
                    val visited = mutableSetOf<Long>()
                    val values = mutableSetOf<Int>()
                    while (pending.isNotEmpty()) {
                        val site = pending.removeFirst()
                        if (!visited.add(site)) continue
                        val instruction = prefix.body.getValue(site)
                        val target = instruction.destination as? Memory
                        val start = target?.let { frame.address(site, it) }
                        if (
                            start != null &&
                                location in start until start + target.width &&
                                instruction.operation !in
                                    setOf(Operation.CMP, Operation.TEST, Operation.LEA)
                        ) {
                            require(
                                instruction.operation == Operation.MOV &&
                                    target.width in setOf(1, 2, 4, 8)
                            )
                            val constant =
                                instruction.source as? Immediate
                                    ?: error("Inlined chat discriminator is not constant")
                            values +=
                                (constant.value ushr ((location - start) * 8).toInt() and 255)
                                    .toInt()
                        } else {
                            require(site != 0L) {
                                "Inlined chat discriminator is not initialized on every path"
                            }
                            pending.addAll(prefix.predecessors[site].orEmpty())
                        }
                    }
                    val byte =
                        values.singleOrNull()
                            ?: error("Inlined chat discriminator is path dependent")
                    byte shl (index * 8)
                }
                .reduce(Int::or)
        }
    }
}
