"""StripCheck's agents over HTTP. Nothing that people send is stored or written to a log."""

import base64
import binascii
import json
import os
import time
from collections import Counter
from contextlib import asynccontextmanager
from ipaddress import ip_address
from typing import Annotated, Literal

from fastapi import Depends, FastAPI, HTTPException, Query, Request
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse, StreamingResponse
from groq import AsyncGroq, GroqError
from pydantic import BaseModel, ConfigDict, Field

import agents
import graph

MAX_BODY = 3_000_000
PER_MINUTE, PER_DAY, ALL_PER_DAY = 10, 100, 1000


class Limits:
    """Keeps one caller, or all of them together, from using up the Groq key. Addresses stay in memory for a day at most."""

    def __init__(self, clock=time.time):
        self.clock, self.day, self.counts = clock, 0, Counter()

    def allow(self, caller: str) -> bool:
        now = int(self.clock())
        if now // 86400 != self.day:
            self.day, self.counts = now // 86400, Counter()
        limits = {"all": ALL_PER_DAY, (caller, "day"): PER_DAY, (caller, now // 60): PER_MINUTE}
        if any(self.counts[key] >= most for key, most in limits.items()):
            return False
        self.counts.update(limits.keys())
        return True


class Heard(BaseModel):
    habit: Literal[agents.HABITS]
    quote: str = Field(max_length=200)


class SayBack(BaseModel):
    model_config = ConfigDict(extra="forbid")

    words: str = Field("", max_length=1200, description="How someone says they take a medicine, in Hindi, English or a mix")
    heard: list[Heard] = Field([], max_length=4, description="What the phone's own word list found in the words")
    photo: str = Field("", max_length=2_800_000, description="A photo of the strip: JPEG, base64")


@asynccontextmanager
async def lifespan(app: FastAPI):
    app.state.limits = Limits()
    # Without a key the server still starts, and every agent answers that it failed. The phone then uses its own word list.
    app.state.groq = AsyncGroq(api_key=os.getenv("GROQ_API_KEY") or "missing", timeout=12, max_retries=1)
    app.state.graph = graph.build(agents.groq_ask(app.state.groq))
    yield


app = FastAPI(title="StripCheck agents", version="1.0", lifespan=lifespan)


@app.exception_handler(RequestValidationError)
async def unclear(_: Request, problem: RequestValidationError):
    # FastAPI's own answer repeats what was sent.
    return JSONResponse({"detail": [{"field": ".".join(map(str, e["loc"])), "problem": e["type"]} for e in problem.errors()]}, 422)


def caller(forwarded: str) -> str:
    """The last public address: Hugging Face adds it. Everything before it can be made up by the caller."""
    for part in reversed(forwarded.split(",")):
        try:
            if ip_address(part.strip()).is_global:
                return part.strip()
        except ValueError:
            break
    return "unknown"


async def fair_use(request: Request):
    size = request.headers.get("content-length", "")
    if not size.isdigit():
        raise HTTPException(411)
    if int(size) > MAX_BODY:
        raise HTTPException(413)
    if not request.app.state.limits.allow(caller(request.headers.get("x-forwarded-for", ""))):
        raise HTTPException(429, "Too many requests")


@app.get("/", include_in_schema=False)
async def about():
    return {"name": "StripCheck agents", "about": "The backend of the StripCheck Android app. It has no pages of its own.", "docs": "/docs"}


@app.get("/health")
async def health():
    """The app calls this when the page opens, because a Space that nobody used for two days has to wake up first."""
    return {"ready": bool(os.getenv("GROQ_API_KEY"))}


@app.post("/v1/say-back", dependencies=[Depends(fair_use)])
async def say_back(ask: SayBack, request: Request):
    """One line of JSON for each agent, sent as soon as that agent is done."""
    job = ask.model_dump()
    job["heard"] = agents.real_quotes(ask.words, job["heard"])
    if not ask.words.strip() and not ask.photo:
        raise HTTPException(422, "Send words, a photo or both")
    if ask.photo and not is_jpeg(ask.photo):
        raise HTTPException(422, "The photo is not a JPEG")

    async def notes():
        async for step in request.app.state.graph.astream(job, stream_mode="updates"):
            for agent, found in step.items():
                found = dict(found or {})
                yield json.dumps({"agent": agent, "done": not found.pop("failed", None), **found}, ensure_ascii=False) + "\n"

    return StreamingResponse(notes(), media_type="application/x-ndjson", headers={"Cache-Control": "no-store", "X-Accel-Buffering": "no"})


@app.post("/v1/transcribe", dependencies=[Depends(fair_use)])
async def transcribe(request: Request, language: Annotated[Literal["hi", "en"], Query()]):
    """Speech to text. The body is the recording itself (audio/mp4), so it never touches the disk."""
    if request.headers.get("content-type") != "audio/mp4":
        raise HTTPException(415)
    recording = await request.body()
    try:
        heard = await request.app.state.groq.audio.transcriptions.create(
            file=("voice.m4a", recording), model=agents.SPEECH, language=language, response_format="json",
        )
    except GroqError:
        raise HTTPException(502, "The speech model did not answer") from None
    return {"text": heard.text.strip()}


def is_jpeg(photo: str) -> bool:
    try:
        return base64.b64decode(photo, validate=True).startswith(b"\xff\xd8\xff")
    except binascii.Error:
        return False
