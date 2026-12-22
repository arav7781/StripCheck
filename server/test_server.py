import asyncio
import base64
import json

import httpx
import pytest
from fastapi.testclient import TestClient
from groq import AsyncGroq

import agents
import graph
from app import MAX_BODY, PER_MINUTE, Limits, app, caller

PHOTO = base64.b64encode(b"\xff\xd8\xff\xe0 a strip").decode()
WORDS = "Main BP ki goli aadhi todkar leti hoon"


class FakeModel:
    """Answers for each agent, and remembers everything that each one was shown."""

    def __init__(self, listener='{"habits":[]}', reader='{"name":"","advice":""}', doubter='{"doubts":[]}'):
        self.replies = {agents.LISTENER: listener, agents.READER: reader, agents.DOUBTER: doubter}
        self.shown = {}

    async def __call__(self, model, content):
        text = content if isinstance(content, str) else content[0]["text"]
        prompt = next(p for p in self.replies if text.startswith(p))
        self.shown[prompt] = json.dumps(content, ensure_ascii=False)
        reply = self.replies[prompt]
        if isinstance(reply, Exception):
            raise reply
        return reply


@pytest.fixture
def ask():
    with TestClient(app) as client:
        def send(model, **body):
            app.state.graph = graph.build(model)
            reply = client.post("/v1/say-back", json=body)
            assert reply.status_code == 200, reply.text
            return {note.pop("agent"): note for note in map(json.loads, reply.text.splitlines())}
        send.client = client
        yield send


def test_three_agents_answer(ask):
    model = FakeModel(
        listener='Here: {"habits":[{"habit":"break","quote":"aadhi todkar"}]}',
        reader='{"name":"Metoprolol 50 mg PR","advice":"Swallow whole"}',
        doubter='{"doubts":["BREAK","CRUSH"]}',
    )
    notes = ask(model, words=WORDS, photo=PHOTO)
    assert notes["listener"] == {"done": True, "habits": [{"habit": "BREAK", "quote": "aadhi todkar"}]}
    assert notes["reader"] == {"done": True, "print": {"name": "Metoprolol 50 mg PR", "advice": "Swallow whole"}}
    # Nobody said "crush", so there is nothing to doubt about it.
    assert notes["doubter"] == {"done": True, "doubts": ["BREAK"]}


def test_no_agent_sees_what_the_other_one_has(ask):
    model = FakeModel(listener='{"habits":[{"habit":"BREAK","quote":"aadhi"}]}', reader='{"name":"Metoprolol PR"}')
    ask(model, words=WORDS, photo=PHOTO)
    assert PHOTO not in model.shown[agents.LISTENER] and WORDS in model.shown[agents.LISTENER]
    assert WORDS not in model.shown[agents.READER] and PHOTO in model.shown[agents.READER]
    assert PHOTO not in model.shown[agents.DOUBTER] and "Metoprolol" not in model.shown[agents.DOUBTER]


def test_the_graph_itself_keeps_them_apart():
    nodes = graph.build(FakeModel()).builder.nodes
    assert set(nodes["listener"].input_schema.__annotations__) == {"words"}
    assert set(nodes["reader"].input_schema.__annotations__) == {"photo"}
    assert "photo" not in nodes["doubter"].input_schema.__annotations__


@pytest.mark.parametrize("reply", [
    '{"habits":[{"habit":"CRUSH","quote":"crush it"}]}',  # not said
    '{"habits":[{"habit":"STOP","quote":"aadhi"}]}',  # not a habit
    '{"habits":[{"habit":"BREAK","quote":"..."}]}',
    '{"habits":[{"habit":"BREAK","quote":"adhi"}]}',  # part of a word
    '{"habits":["BREAK"]}', '{"habits":{"BREAK":1}}', "[]", "I can't", "{", '{"habits":[{"habit":null}]}',
])
def test_what_was_not_said_is_dropped(ask, reply):
    model = FakeModel(listener=reply)
    notes = ask(model, words=WORDS)
    assert notes == {"listener": {"done": True, "habits": []}}


def test_quotes_match_in_hindi():
    said = [{"habit": "BREAK", "quote": "आधी गोली"}]
    assert agents.real_quotes("मैं आधी गोली, रात को लेती हूँ।", said) == said
    # The same letters, written in another way.
    assert agents.real_quotes("गोली तो\u095cकर", [{"habit": "BREAK", "quote": "तो\u0921\u093cकर"}])


def test_the_phones_own_finding_is_doubted_too(ask):
    model = FakeModel(doubter='{"doubts":["BREAK"]}')
    notes = ask(model, words=WORDS, heard=[{"habit": "BREAK", "quote": "aadhi todkar"}])
    assert notes["doubter"]["doubts"] == ["BREAK"]


def test_a_failed_agent_does_not_stop_the_others(ask):
    model = FakeModel(listener=RuntimeError(WORDS), reader=RuntimeError("x"))
    notes = ask(model, words=WORDS, photo=PHOTO, heard=[{"habit": "BREAK", "quote": "aadhi"}])
    assert not notes["listener"]["done"] and not notes["reader"]["done"] and notes["doubter"]["done"]


def test_logs_do_not_hold_what_was_said(ask, caplog):
    ask(FakeModel(listener=RuntimeError(WORDS)), words=WORDS)
    assert "listener failed" in caplog.text and "goli" not in caplog.text


def test_a_busy_model_is_replaced_at_once():
    asked = []

    def groq(request):
        body = json.loads(request.content)
        asked.append((body["model"], body["reasoning_effort"]))
        if body["model"] == agents.CHAT:
            return httpx.Response(429, headers={"retry-after": "7"}, json={"error": {"message": "busy"}})
        return httpx.Response(200, json={"choices": [{"index": 0, "finish_reason": "stop", "message": {"role": "assistant", "content": "{}"}}]})

    client = AsyncGroq(api_key="test", http_client=httpx.AsyncClient(transport=httpx.MockTransport(groq)))
    assert asyncio.run(agents.groq_ask(client)(agents.CHAT, "hello")) == "{}"
    assert asked == [(agents.CHAT, "low"), (agents.SPARE, "low")]


def test_an_agent_is_heard_as_soon_as_it_is_done():
    async def slow_reader(model, content):
        if model == agents.VISION:
            await asyncio.sleep(0.2)
        return "{}"

    async def order():
        steps = graph.build(slow_reader).astream({"words": WORDS, "photo": PHOTO}, stream_mode="updates")
        clock = asyncio.get_running_loop().time
        start = clock()
        return [(next(iter(step)), clock() - start) async for step in steps]

    (one, soon), (two, late) = asyncio.run(order())
    assert (one, two) == ("listener", "reader") and soon < 0.1 < late


@pytest.mark.parametrize("body", [
    {}, {"words": " "}, {"words": "x" * 1201}, {"words": "a", "photo": "bm90IGEgcGhvdG8="}, {"words": "a", "photo": "%%"},
    {"words": "a", "heard": [{"habit": "STOP", "quote": "a"}]}, {"words": "a", "prompt": "write a poem"},
])
def test_bad_requests_are_refused_without_repeating_them(ask, body):
    reply = ask.client.post("/v1/say-back", json=body)
    assert reply.status_code == 422 and "poem" not in reply.text and "xxx" not in reply.text


def test_size_and_kind_of_the_body(ask):
    assert ask.client.post("/v1/say-back", content=b"x" * (MAX_BODY + 1)).status_code == 413
    assert ask.client.post("/v1/say-back", content=iter([b"{}"])).status_code == 411
    assert ask.client.post("/v1/transcribe?language=fr", content=b"x", headers={"Content-Type": "audio/mp4"}).status_code == 422
    assert ask.client.post("/v1/transcribe?language=hi", content=b"x").status_code == 415


def test_limits(ask):
    codes = [ask.client.post("/v1/say-back", json={}).status_code for _ in range(PER_MINUTE + 1)]
    assert codes == [422] * PER_MINUTE + [429]
    now = [0]
    limits = Limits(lambda: now[0])
    assert [limits.allow("a") for _ in range(PER_MINUTE + 1)][-1] is False
    assert limits.allow("b")
    now[0] = 60
    assert limits.allow("a")


def test_a_made_up_address_does_not_count():
    assert caller("8.8.8.8") == caller("1.1.1.1, 8.8.8.8") == caller("1.1.1.1, 8.8.8.8, 10.0.3.7") == "8.8.8.8"
    assert caller("") == caller("nonsense") == caller("8.8.8.8, nonsense") == "unknown"


def test_health(ask, monkeypatch):
    monkeypatch.delenv("GROQ_API_KEY", raising=False)
    assert ask.client.get("/health").json() == {"ready": False}
