package com.stripcheck.app

import android.os.Bundle
import androidx.test.runner.AndroidJUnitRunner

/** Points the app at a server on the device before the app starts. No test talks to Groq or to the agents. */
class TestRunner : AndroidJUnitRunner() {
    override fun onCreate(arguments: Bundle) {
        AppContainer.groqUrl = "http://localhost:$PORT/openai/v1"
        AppContainer.agentsUrl = "http://localhost:$PORT"
        super.onCreate(arguments)
    }

    companion object {
        const val PORT = 8099
    }
}
