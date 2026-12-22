package com.hiczp.factorio.mcp

import com.hiczp.factorio.mcp.X64Instructions.*

/** Cross-entry action discriminator provenance. Does not prove payload ownership or submission phase. */
internal object ChatActionHeader {
    fun resolve(image: ElfImage, size: Long): Long {
        val destroy = image.symbol("_ZN11InputAction12destroyValueEv")
        val submit = image.symbol("_ZNK6Player15sendToListenersEO11InputAction")
        for (entry in listOf(destroy, submit)) EhFrames(image).function(entry)
        val field = destruction(image.functionBytes(destroy, 4096), size)
        submission(image.functionBytes(submit, 4096), size, field)
        return field
    }

    fun destruction(bytes: BinaryView, size: Long): Long {
        require(size in 2..4096)
        val decoder = X64Instructions(bytes)
        var position = 0L
        repeat(64) {
            val instruction = decoder.decode(position)
            when (instruction.operation) {
                Operation.NOP, Operation.ENDBR -> Unit
                Operation.PUSH -> require(
                    instruction.destination is Register && instruction.destination.width == 8 &&
                            instruction.destination.number != 7
                )

                Operation.MOV -> require(
                    instruction.destination == Register(5, 8) && instruction.source == Register(
                        4,
                        8
                    )
                )

                Operation.MOVZX -> {
                    val memory = instruction.source as? Memory ?: error("Action destructor has no discriminator read")
                    require(
                        memory.base == 7 && !memory.relative && memory.index == null && memory.width == 2 &&
                                memory.displacement in 0..size - 2 && (instruction.destination as? Register)?.width == 4
                    ) {
                        "Action destructor reads a different receiver or discriminator"
                    }
                    return memory.displacement
                }

                else -> error("Unsupported action destructor entry")
            }
            position += instruction.size
        }
        error("Action destructor entry exceeds instruction bound")
    }

    fun submission(bytes: BinaryView, size: Long, field: Long) {
        require(size in 2..4096 && field in 0..size - 2)
        // Indirect tails terminate this point-provenance analysis only. This does not validate their callees or ABI.
        val instructions = X64Instructions(bytes).all(1024).map {
            if (it.operation == Operation.JMP && it.destination !is Immediate)
                it.copy(operation = Operation.RET, destination = null) else it
        }
        val flow = X64ControlFlow(instructions)
        val arguments = SysVArgumentFlow(flow)
        val reads = flow.instructions.filter {
            it.offset in flow.reachable && it.operation == Operation.MOVZX &&
                    arguments.source(it.offset) == SysVArgumentFlow.Read(SysVArgumentFlow.Reference(6, field), 2)
        }
        require(reads.size == 1 && (reads.single().destination as? Register)?.width == 4) {
            "Submission does not read the same type from its original action argument"
        }
    }
}
