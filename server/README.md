---
title: StripCheck agents
colorFrom: yellow
colorTo: red
sdk: docker
app_port: 7860
pinned: false
license: mit
short_description: Three agents that compare your words with the strip
---

# StripCheck agents

The AI part of "Say it back" in [StripCheck](https://github.com/arav7781/StripCheck), an Android app. You say how you take a
medicine, in Hindi, English or a mix. The app compares it with what is printed on the strip. This is only the backend: every screen
is in the app.

| Agent | Gets | Does |
| --- | --- | --- |
| Listener | only your words | Finds breaking, crushing, chewing or opening, and quotes your words |
| Reader | only the photo | Copies the printed name, such as "SR", and advice to swallow it whole |
| Doubter | your words and the habits found | Looks for a harmless meaning: "todkar" can also mean pressing the tablet out of the strip |

The Listener and the Reader work at the same time and apart, so neither can find what the other one suggests.
[LangGraph](https://github.com/langchain-ai/langgraph) hands each agent only the fields it may see (`graph.py`), and the tests check this.

**No agent gives a verdict.** Code drops every quote that is not in your words. Fixed rules on the phone then compare the two sides. An
agent can only make the app ask you a question. It can neither give a warning nor take one back. If this server does not
answer, the app uses its own word list.

This is not medical advice. Keep taking prescribed medicine until a doctor or pharmacist advises otherwise.

## What happens to what you send

The server passes it to Groq, which runs the models. It does not store it, and it does not write it to a log. Your network address is held in
memory for a day at most, to limit the number of requests.

## API

`POST /v1/say-back` answers with one line of JSON for each agent, as soon as that agent is done.

```
$ curl -N https://aravsaxena884-consult.hf.space/v1/say-back \
    -H 'Content-Type: application/json' -d '{"words":"Main BP ki goli aadhi todkar leti hoon"}'
{"agent": "listener", "done": true, "habits": [{"habit": "BREAK", "quote": "aadhi todkar"}]}
{"agent": "doubter", "done": true, "doubts": []}
```

| Field | |
| --- | --- |
| `words` | up to 1,200 characters |
| `photo` | the strip as a JPEG in base64, optional |
| `heard` | habits that the phone's own word list found, optional: `[{"habit":"BREAK","quote":"aadhi"}]` |

`POST /v1/transcribe?language=hi` (or `en`) takes a recording as `audio/mp4` and answers `{"text":"..."}`.
`GET /health` answers `{"ready":true}` when the server has its key.

Each caller gets 10 requests a minute and 100 a day.

## Run it

```
pip install -r requirements.txt pytest httpx
pytest                                      # uses a fake model, needs no key
GROQ_API_KEY=... uvicorn app:app --port 7860
```

On Hugging Face the key is a secret of the Space, with the name `GROQ_API_KEY`. It is never in the code.
