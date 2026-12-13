"""A BotRunner sample bot.

Asks the caller's name, lets a language model find out their favorite color and animal, reads all
three back, and hangs up.
"""

import os

from fastapi import FastAPI
from veloquix_botrunner import (
    BotRunner,
    CallReceived,
    Conversation,
    ExpectedOutcome,
    Field,
    InvalidAnswerReceived,
    LlmChat,
    LlmComplete,
    Prompt,
    RequestInput,
    StringAnswerReceived,
)

MAX_ATTEMPTS = 3

bot = BotRunner(
    account_id=os.environ["BOTRUNNER_ACCOUNT_ID"],
    application_id=os.environ["BOTRUNNER_APPLICATION_ID"],
)


async def favorites(conversation: Conversation) -> None:
    """Decides what happens next each time BotRunner reports an event."""
    match conversation.event:
        case CallReceived():
            conversation.say("greeting", "Hello, and thanks for calling.")
            ask_name(conversation, "What's your name?")

        case StringAnswerReceived(value, question_name="ask-name"):
            conversation.variables["name"] = value
            ask_favorites(conversation, value)

        case InvalidAnswerReceived(question_name="ask-name"):
            conversation.failures += 1
            if conversation.failures < MAX_ATTEMPTS:
                ask_name(conversation, "Sorry, I didn't catch that. What's your name?")
            else:
                goodbye(conversation, "I'm having trouble hearing you.")

        case LlmComplete(outcome) if outcome and not outcome.is_failure:
            name = conversation.variables.get("name")
            color = outcome.values.get("color")
            animal = outcome.values.get("animal")
            goodbye(conversation, f"So, {name}, your favorite color is {color} and your favorite animal is the {animal}.")

        case LlmComplete():
            goodbye(conversation, "Sorry, I couldn't work out your favorites this time.")


def ask_name(conversation: Conversation, question: str) -> None:
    conversation.ask("ask-name", question).accept_text()


def ask_favorites(conversation: Conversation, name: str) -> None:
    """Hands the call to a language model until it knows both favorites."""
    conversation.add(
        LlmChat(
            name="favorites",
            prompt=Prompt(
                topic="Find out the caller's favorite color and their favorite animal.",
                role=f"A friendly host. The caller's name is {name}; use it. Ask for one thing at a time and keep it brief.",
                tools=[RequestInput()],
                outcomes=[
                    ExpectedOutcome.values(
                        "FAVORITES",
                        "Favorites",
                        "The caller has named both a favorite color and a favorite animal.",
                        Field("color", "The caller's favorite color, as one or two words"),
                        Field("animal", "The caller's favorite animal, singular"),
                    )
                ],
            ),
        )
    )


def goodbye(conversation: Conversation, message: str) -> None:
    conversation.say("summary", message)
    conversation.say("goodbye", "Thanks for calling. Goodbye!")
    conversation.end("hang-up")


app = FastAPI()
app.add_route("/botrunner", bot.asgi(favorites), methods=["POST"])

if __name__ == "__main__":
    import uvicorn

    uvicorn.run(app, host="0.0.0.0", port=int(os.environ.get("PORT", "8080")))
