package com.manhazem.amrai

/** One thing that can answer a chat turn. Gemini on the net, or the model on the phone. */
interface Responder {
    fun respond(system: String, history: List<Msg>): Result<String>
}

class GeminiResponder(
    private val apiKey: String,
    private val modelId: String,
    private val client: GeminiClient = GeminiClient()
) : Responder {
    override fun respond(system: String, history: List<Msg>): Result<String> =
        client.send(apiKey, modelId, system, history)
}
