"""Who works when, and what each agent may see.

    words ──> Listener ──> Doubter
    photo ──> Reader

The Listener and the Reader work at the same time. LangGraph hands a node only the fields named in its input type, so the
Listener cannot see the strip and the Reader cannot see the words. Neither can find what the other one suggests.
"""

import logging
import operator
from typing import Annotated, TypedDict

from langgraph.graph import END, START, StateGraph

import agents
from agents import Ask, Said

log = logging.getLogger("stripcheck")


class Job(TypedDict, total=False):
    words: str
    photo: str
    heard: list[Said]  # what the phone's own word list found
    habits: list[Said]
    print: dict[str, str]
    doubts: list[str]
    failed: Annotated[list[str], operator.add]  # both can fail in the same moment


class OnlyWords(TypedDict):
    words: str


class OnlyPhoto(TypedDict):
    photo: str


class WordsAndHabits(TypedDict):
    words: str
    heard: list[Said]
    habits: list[Said]


def build(ask: Ask):
    async def listener(seen: OnlyWords) -> dict:
        try:
            return {"habits": await agents.listen(ask, seen["words"])}
        except Exception as problem:
            return failure("listener", problem) | {"habits": []}

    async def reader(seen: OnlyPhoto) -> dict:
        try:
            return {"print": await agents.read(ask, seen["photo"])}
        except Exception as problem:
            return failure("reader", problem)

    async def doubter(seen: WordsAndHabits) -> dict:
        try:
            return {"doubts": await agents.doubt(ask, seen["words"], everything(seen))}
        except Exception as problem:
            return failure("doubter", problem)

    graph = StateGraph(Job)
    graph.add_node("listener", listener, input_schema=OnlyWords)
    graph.add_node("reader", reader, input_schema=OnlyPhoto)
    graph.add_node("doubter", doubter, input_schema=WordsAndHabits)
    graph.add_conditional_edges(START, first, ["listener", "reader"])
    graph.add_conditional_edges("listener", after_listener, ["doubter", END])
    graph.add_edge("reader", END)
    graph.add_edge("doubter", END)
    return graph.compile()


def first(job: Job) -> list[str]:
    return [agent for agent, needs in (("listener", "words"), ("reader", "photo")) if job.get(needs)]


def after_listener(job: WordsAndHabits) -> str:
    return "doubter" if everything(job) else END


def everything(job: WordsAndHabits) -> list[Said]:
    """What the phone heard, and what only the Listener heard."""
    heard = job.get("heard", [])
    return heard + [item for item in job.get("habits", []) if item["habit"] not in {own["habit"] for own in heard}]


def failure(agent: str, problem: Exception) -> dict:
    # The type only: a message could hold what the person said.
    log.warning("%s failed: %s", agent, type(problem).__name__)
    return {"failed": [agent]}
