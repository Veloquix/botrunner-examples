"""A BotRunner sample bot for a relayed web chat.

Answers questions about the account of whoever is chatting. It never asks who that is: the site
vouched for the person when it opened the chat, and they arrive as ``conversation.sender``.
"""

import html
import os
import secrets
from dataclasses import dataclass
from urllib.parse import parse_qs

from fastapi import FastAPI, Request, Response
from fastapi.responses import HTMLResponse, RedirectResponse
from pydantic import BaseModel
from veloquix_botrunner import (
    BotRunner,
    Choice,
    Conversation,
    InvalidAnswerReceived,
    MessageReceived,
    StringAnswerReceived,
)
from veloquix_chatbot_relay import ChatRelay, ChatUser

bot = BotRunner(
    account_id=os.environ["BOTRUNNER_ACCOUNT_ID"],
    application_id=os.environ["BOTRUNNER_APPLICATION_ID"],
)

CHANNEL_ID = os.environ["VELOQUIX_CHANNEL_ID"]

# One relay for the whole server: it keeps the application's token between requests.
relay = ChatRelay(
    endpoint=os.environ["VELOQUIX_ENDPOINT"],
    channel_id=CHANNEL_ID,
    client_id=os.environ["VELOQUIX_CLIENT_ID"],
    client_secret=os.environ["VELOQUIX_CLIENT_SECRET"],
)


async def relay_chat(conversation: Conversation) -> None:
    """Decides what happens next each time BotRunner reports an event."""
    person = conversation.sender

    match conversation.event:
        # The first thing the person writes opens the conversation.
        case MessageReceived() if not person.is_verified:
            conversation.say("signed-out", "This chat is for people who are signed in to the site.")
            conversation.end("close")

        case MessageReceived():
            conversation.say("hello", f"Hi {person.name}. You're signed in, so I already know who you are.")
            ask_what_next(conversation, "What would you like to know?")

        case StringAnswerReceived("plan", question_name="menu"):
            conversation.say("plan", f"You're on the {person.attribute('plan')} plan.")
            ask_what_next(conversation, "Anything else?")

        case StringAnswerReceived("email", question_name="menu"):
            conversation.say("email", f"We have {person.email} on file for you.")
            ask_what_next(conversation, "Anything else?")

        case StringAnswerReceived(question_name="menu"):
            conversation.say("goodbye", f"Goodbye, {person.name}.")
            conversation.end("close")

        case InvalidAnswerReceived(question_name="menu"):
            ask_what_next(conversation, "Sorry, I can only help with these.")


def ask_what_next(conversation: Conversation, question: str) -> None:
    """Shows the three things this bot can do as buttons in the chat."""
    conversation.ask("menu", question).show_choices(
        Choice("plan", "Which plan am I on?"),
        Choice("email", "Which email do you have for me?"),
        Choice("done", "That's all"),
    )


# A stand-in for your website: two people, a sign-in that asks for no password, and one page. Yours
# already has all three. What matters is that the server knows who is signed in.


@dataclass(frozen=True)
class Person:
    id: str
    name: str
    email: str
    plan: str


PEOPLE = [
    Person("u-1042", "Ada Lovelace", "ada@example.com", "Pro"),
    Person("u-2077", "Grace Hopper", "grace@example.com", "Starter"),
]

sessions: dict[str, Person] = {}


def signed_in(request: Request) -> Person | None:
    """Whoever the request's session cookie belongs to, or None."""
    return sessions.get(request.cookies.get("session", ""))


def page(person: Person | None) -> str:
    """The one page. Signed in, it carries the chat; its session route is this server's own."""
    head = '<!doctype html>\n<meta charset="utf-8">\n<title>Relay chat example</title>\n<h1>Relay chat example</h1>\n'
    if person is None:
        buttons = "".join(
            f'  <button name="person" value="{html.escape(p.id)}">{html.escape(p.name)}</button>\n' for p in PEOPLE
        )
        return (
            f"{head}<p>Sign in as one of this site's two people. The chat appears once you have.</p>\n"
            f'<form method="post" action="/sign-in">\n{buttons}</form>\n'
        )
    return (
        f"{head}<p>Signed in as {html.escape(person.name)}.</p>\n"
        '<form method="post" action="/sign-out"><button>Sign out</button></form>\n'
        '<script src="https://cdn.veloquix.com/libraries/chatbot/latest/chatbot.js" async\n'
        f'        data-channel-id="{html.escape(CHANNEL_ID)}"\n'
        '        data-session-url="/chat/sessions"\n'
        '        data-title="Relay chat example"\n'
        '        data-greeting="Say hello to start."></script>\n'
    )


app = FastAPI()

# BotRunner calls this for every turn of the conversation.
app.add_route("/botrunner", bot.asgi(relay_chat), methods=["POST"])


class SessionRequest(BaseModel):
    instanceId: str | None = None


# The chat widget calls this, with the site's cookie, to start a chat or pick one back up. The server
# says who is signed in, and the relay opens the chat with Veloquix in that person's name.
@app.post("/chat/sessions")
def chat_session(asked: SessionRequest, request: Request) -> Response:
    person = signed_in(request)
    if person is None:
        return Response(status_code=401)
    answer = relay.open_session(
        asked.instanceId,
        ChatUser(id=person.id, name=person.name, email=person.email, attributes={"plan": person.plan}),
    )
    # The answer is the key to this person's chat, so nothing should keep a copy of it.
    return Response(
        answer.body,
        status_code=answer.status,
        media_type=answer.content_type,
        headers={"Cache-Control": "no-store"},
    )


# The rest is the stand-in website.
@app.get("/")
def home(request: Request) -> HTMLResponse:
    return HTMLResponse(page(signed_in(request)))


@app.post("/sign-in")
async def sign_in(request: Request) -> RedirectResponse:
    form = parse_qs((await request.body()).decode())
    person = next((p for p in PEOPLE if p.id == form.get("person", [""])[0]), None)
    response = RedirectResponse("/", status_code=303)
    if person is not None:
        session = secrets.token_hex(32)
        sessions[session] = person
        # SameSite keeps other sites from posting to /chat/sessions with this cookie.
        response.set_cookie("session", session, httponly=True, samesite="lax", path="/")
    return response


@app.post("/sign-out")
def sign_out(request: Request) -> RedirectResponse:
    sessions.pop(request.cookies.get("session", ""), None)
    response = RedirectResponse("/", status_code=303)
    response.delete_cookie("session", path="/")
    return response


if __name__ == "__main__":
    import uvicorn

    uvicorn.run(app, host="0.0.0.0", port=int(os.environ.get("PORT", "8080")))
