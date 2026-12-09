import express from "express";
import { createBotRunner, ExpectedOutcome, type Conversation } from "@veloquix/botrunner";
import { botRunnerExpress } from "@veloquix/botrunner-express";

const MAX_ATTEMPTS = 3;

const bot = createBotRunner({
  accountId: process.env.BOTRUNNER_ACCOUNT_ID,
  applicationId: process.env.BOTRUNNER_APPLICATION_ID,
});

/**
 * Asks the caller's name, lets a language model find out their favorite color and animal, reads all
 * three back, and hangs up.
 */
function favorites(conversation: Conversation): void {
  const event = conversation.event;

  switch (event.type) {
    case "CallReceived":
      conversation.say("greeting", "Hello, and thanks for calling.");
      askName(conversation, "What's your name?");
      break;

    case "StringAnswerReceived":
      if (event.questionName === "ask-name") {
        const name = event.value ?? "";
        conversation.variables.set("name", name);
        askFavorites(conversation, name);
      }
      break;

    case "InvalidAnswerReceived":
      if (event.questionName === "ask-name") {
        conversation.failures += 1;
        if (conversation.failures < MAX_ATTEMPTS) {
          askName(conversation, "Sorry, I didn't catch that. What's your name?");
        } else {
          goodbye(conversation, "I'm having trouble hearing you.");
        }
      }
      break;

    case "LLMComplete":
      if (event.outcome && !event.outcome.isFailure) {
        const name = conversation.variables.get("name");
        const { color, animal } = event.outcome.values;
        goodbye(conversation, `So, ${name}, your favorite color is ${color} and your favorite animal is the ${animal}.`);
      } else {
        goodbye(conversation, "Sorry, I couldn't work out your favorites this time.");
      }
      break;
  }
}

function askName(conversation: Conversation, question: string): void {
  conversation.ask("ask-name", question).acceptText();
}

/** Hands the call to a language model until it knows both favorites. */
function askFavorites(conversation: Conversation, name: string): void {
  conversation.add({
    type: "LlmChat",
    name: "favorites",
    prompt: {
      topic: "Find out the caller's favorite color and their favorite animal.",
      role: `A friendly host. The caller's name is ${name}; use it. Ask for one thing at a time and keep it brief.`,
      tools: [{ type: "RequestInput" }],
      outcomes: [
        ExpectedOutcome.values(
          "FAVORITES",
          "Favorites",
          "The caller has named both a favorite color and a favorite animal.",
          { name: "color", description: "The caller's favorite color, as one or two words" },
          { name: "animal", description: "The caller's favorite animal, singular" },
        ),
      ],
    },
  });
}

function goodbye(conversation: Conversation, message: string): void {
  conversation.say("summary", message);
  conversation.say("goodbye", "Thanks for calling. Goodbye!");
  conversation.end("hang-up");
}

const port = Number(process.env.PORT ?? 8080);
const app = express();
app.post("/botrunner", botRunnerExpress(bot, favorites));
app.listen(port, () => console.log(`Listening on :${port}`));
