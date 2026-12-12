package com.shrinkkk.pocketpunch.kit

import android.content.res.AssetManager
import org.json.JSONArray
import org.json.JSONObject

/** Reads the bundled starter kit (assets/starter_kit). Blocking: call off the main thread. */
class StarterKitLoader(private val assets: AssetManager) {
    fun load(): List<KitSlot> {
        val slots = JSONObject(readBytes(MANIFEST).decodeToString()).getJSONArray("slots")
        return List(slots.length()) { parseSlot(slots.getJSONObject(it)) }
    }

    private fun parseSlot(json: JSONObject): KitSlot {
        val index = json.getInt("slot") - 1
        val audio = WavDecoder.decode(readBytes(json.getString("file")))
        return when (val kind = json.getString("kind")) {
            "melodic" -> KitSlot.Melodic(index, audio, json.getInt("rootMidiNote"))
            "drum" -> KitSlot.Drum(index, audio, parseSlices(json.getJSONArray("slices")))
            else -> error("Unknown slot kind: $kind")
        }
    }

    private fun parseSlices(array: JSONArray): List<Slice> = List(array.length()) { i ->
        val slice = array.getJSONObject(i)
        Slice(slice.getString("name"), slice.getInt("start"), slice.getInt("length"))
    }

    private fun readBytes(file: String): ByteArray = assets.open("$DIRECTORY/$file").use { it.readBytes() }

    private companion object {
        const val DIRECTORY = "starter_kit"
        const val MANIFEST = "kit.json"
    }
}
