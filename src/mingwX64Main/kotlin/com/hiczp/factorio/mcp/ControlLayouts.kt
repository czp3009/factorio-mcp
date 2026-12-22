@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.hiczp.factorio.mcp

import com.hiczp.factorio.mcp.nativebridge.ControlLayout
import com.hiczp.factorio.mcp.nativebridge.FmControl
import kotlinx.cinterop.get
import kotlinx.cinterop.set
import kotlinx.cinterop.toKString

/** All field paths and numeric vocabularies come from the selected executable's PDB. */
internal class ControlLayouts(types: DebugTypes) {
    private val vector = "std::vector<ControlInput *,std::allocator<ControlInput *> >"
    private val config = "SimpleConfigItem<ControlInputValue>"
    private val string = "std::basic_string<char,std::char_traits<char>,std::allocator<char> >"
    private val stringSize = types.aggregateSize(string).also { check(it in 1uL..256uL) }
    private val first =
        types.pointerPath(
            vector,
            "_Mypair",
            "_Myval2",
            "_Myfirst",
            target = "ControlInput",
            indirections = 2,
        )
    private val last =
        types.pointerPath(
            vector,
            "_Mypair",
            "_Myval2",
            "_Mylast",
            target = "ControlInput",
            indirections = 2,
        )
    private val slots =
        listOf(
            "keyboardAndMouseInput1",
            "keyboardAndMouseInput2",
        )
            .map { types.namedMember("ControlInput", it, config, types.aggregateSize(config)) }
    private val key = types.path(config, "key", target = string, bytes = stringSize)
    private val value =
        types.path(
            config,
            "value",
            target = "ControlInputValue",
            bytes = types.aggregateSize("ControlInputValue"),
        )
    private val linked = types.pointerMember("ControlInput", "linkedGameControl", "ControlInput")
    private val custom =
        types.pointerMember("ControlInput", "customInputPrototype", "CustomInputPrototype")
    private val contexts = types.namedMember("ControlInput", "usageContexts", "ControlContexts", 1uL)
    private val options = types.namedMember("ControlInput", "options", "ControlOptions", 1uL)
    private val usage = types.namedMember("ControlInput", "usageType", "ControlUsageType", 4uL)
    private val type =
        types.namedMember("ControlInputValue", "type", "ControlInputValue::Type", 1uL)
    private val code = types.namedMember("ControlInputValue", "scancode", "SDL_Scancode", 4uL)
    private val modifiers = types.byteMember("ControlInputValue", "modifiers", false)
    private val enabled = types.byteMember("CustomInputPrototype", "enabled", true)
    private val spectating =
        types.byteMember("CustomInputPrototype", "enabledWhileSpectating", true)
    private val cutscene = types.byteMember("CustomInputPrototype", "enabledWhileInCutscene", true)
    private val bindingTypes =
        types.enumValues("ControlInputValue::Type").entries.associate { it.value to it.key }
    private val keys =
        types.enumValues("SDL_Scancode").filterKeys {
            it.startsWith("SDL_SCANCODE_") && it !in setOf(
                "SDL_SCANCODE_UNKNOWN", "SDL_SCANCODE_RESERVED", "SDL_SCANCODE_COUNT"
            )
        }.entries.associate {
            it.value to it.key.removePrefix("SDL_SCANCODE_")
        }
    private val wheels =
        types.enumValues("ControlInputValue::MouseWheel").entries.associate {
            it.value to it.key.removePrefix("MouseWheel").lowercase()
        }

    init {
        require(contexts != options) { "Control context and option flags overlap" }
        listOf(
            "mouseButton" to "ControlInputValue::MouseButton",
            "mouseWheel" to "ControlInputValue::MouseWheel",
        )
            .forEach { (member, name) ->
                check(types.namedMember("ControlInputValue", member, name, 4uL) == code) {
                    "Binding union layout changed"
                }
            }
    }

    fun write(target: ControlLayout) {
        target.first = first
        target.last = last
        slots.forEachIndexed { index, offset -> target.slots[index] = offset }
        target.key = key
        target.value = value
        target.linked = linked
        target.custom = custom
        target.contexts = contexts
        target.options = options
        target.usage = usage
        target.type = type
        target.code = code
        target.modifiers = modifiers
        target.enabled = enabled
        target.spectating = spectating
        target.cutscene = cutscene
        target.stringSize = stringSize.toUInt()
    }

    fun read(source: FmControl): ControlSnapshot {
        val mouseNames = listOf("left", "right", "middle", "button_4", "button_5")
        val mouseCodes =
            mouseNames
                .mapIndexed { index, name -> source.mouseCodes[index].toInt() to name }
                .toMap()

        fun bindings(effective: Boolean) =
            slots.indices.map { index ->
                val binding = if (effective) source.effective[index] else source.bindings[index]
                val type = bindingTypes[binding.type.toInt()] ?: "Unknown(${binding.type})"
                val code = binding.code.toInt()
                val flags = binding.modifiers.toInt()
                BindingSnapshot(
                    listOf(
                        "keyboard_mouse_primary",
                        "keyboard_mouse_secondary",
                    )[index],
                    type,
                    when (type) {
                        "Keyboard" -> keys[code]
                        "MouseButton" -> mouseCodes[code]
                        "MouseWheel" -> wheels[code]
                        else -> null
                    },
                    code,
                    binding.modifierExpression
                        .toKString()
                        .split('+')
                        .map { it.trim().lowercase() }
                        .filter { it.isNotEmpty() },
                    flags,
                )
            }
        return ControlSnapshot(
            source.id.toKString(),
            source.linked.toKString().takeIf { it.isNotEmpty() },
            source.bindingOwner.toKString(),
            source.custom != 0,
            if (source.custom != 0) source.enabled != 0 else null,
            if (source.custom != 0) source.spectating != 0 else null,
            if (source.custom != 0) source.cutscene != 0 else null,
            source.contexts,
            source.options,
            source.usage,
            bindings(false),
            bindings(true),
        )
    }
}
