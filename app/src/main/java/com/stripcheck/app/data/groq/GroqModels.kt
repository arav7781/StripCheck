package com.stripcheck.app.data.groq

/** Model IDs, checked against Groq's docs on 22 December 2026. */
object GroqModels {
    const val CHAT = "openai/gpt-oss-120b"

    /** A preview model, which Groq may remove. The app asks for the model list and reads on the phone alone without it. */
    const val VISION = "qwen/qwen3.8-27b"
    const val SPEECH = "whisper-large-v3-turbo"
}
