package com.hiczp.factorio.mcp

import com.hiczp.factorio.mcp.X64Instructions.*

/** Identify the submitted local's inline string by its self-pointer and size initialization. */
internal object ChatActionPayload {
    fun resolve(
        flow: X64ControlFlow,
        frame: SysVLocalArgument,
        submission: Long,
        action: Long,
        size: Long,
        type: Long,
        string: NativeStringLayout,
    ): Long {
        require(string.size in 1..size && string.size <= 256)
        val stores = flow.instructions.filter {
            it.offset in flow.reachable && it.operation == Operation.MOV &&
                it.destination is Memory && it.destination.width == 8 &&
                it.source is Register && it.source.width == 8 && flow.dominates(it.offset, submission)
        }
        val fields = stores.mapNotNull { store ->
            val address = frame.address(store.offset, store.destination as Memory) ?: return@mapNotNull null
            val start = address - string.data
            val offset = start - action
            val source = frame.registers(store.offset)[(store.source as Register).number]
            if (offset !in 0..size - string.size || offset % 8 != 0L ||
                offset < type + 2 || source != start + string.local
            ) return@mapNotNull null
            val length = stores.any {
                frame.address(it.offset, it.destination as Memory) == start + string.length &&
                    flow.dominates(store.offset, it.offset)
            }
            offset.takeIf { length }
        }
        return fields.singleOrNull() ?: error("Missing or ambiguous inline chat string in submitted action")
    }
}
