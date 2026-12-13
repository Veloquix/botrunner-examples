import { randomBytes } from "node:crypto";
import express, { type Request, type Response } from "express";
import { createBotRunner, type Conversation } from "@veloquix/botrunner";
import { botRunnerExpress } from "@veloquix/botrunner-express";
import { ChatRelay } from "@veloquix/chatbot-relay";

const bot = createBotRunner({
  accountId: process.env.BOTRUNNER_ACCOUNT_ID,
  applicationId: process.env.BOTRUNNER_APPLICATION_ID,
});

const channelId = process.env.VELOQUIX_CHANNEL_ID ?? "";

// One relay for the whole server: it keeps the application's token between requests.
const relay = new ChatRelay({
  endpoint: process.env.VELOQUIX_ENDPOINT ?? "",
  channelId,
  clientId: process.env.VELOQUIX_CLIENT_ID,
  clientSecret: process.env.VELOQUIX_CLIENT_SECRET,
});

/**
 * Answers questions about the account of whoever is chatting. It never asks who that is: the site
 * vouched for the person when it opened the chat, and they arrive as `conversation.sender`.
 */
function relayChat(conversation: Conversation): void {
  const event = conversation.event;
  const person = conversation.sender;

  switch (event.type) {
    // The first thing the person writes opens the conversation.
    case "MessageReceived":
      if (!person.isVerified) {
        conversation.say("signed-out", "This chat is for people who are signed in to the site.");
        conversation.end("close");
        break;
      }
      conversation.say("hello", `Hi ${person.name}. You're signed in, so I already know who you are.`);
      askWhatNext(conversation, "What would you like to know?");
      break;

    case "StringAnswerReceived":
      if (event.questionName !== "menu") break;
      if (event.value === "plan") {
        conversation.say("plan", `You're on the ${person.attribute("plan")} plan.`);
        askWhatNext(conversation, "Anything else?");
      } else if (event.value === "email") {
        conversation.say("email", `We have ${person.email} on file for you.`);
        askWhatNext(conversation, "Anything else?");
      } else {
        conversation.say("goodbye", `Goodbye, ${person.name}.`);
        conversation.end("close");
      }
      break;

    case "InvalidAnswerReceived":
      if (event.questionName === "menu") {
        askWhatNext(conversation, "Sorry, I can only help with these.");
      }
      break;
  }
}

/** Shows the three things this bot can do as buttons in the chat. */
function askWhatNext(conversation: Conversation, question: string): void {
  conversation.ask("menu", question).showChoices(
    { value: "plan", label: "Which plan am I on?" },
    { value: "email", label: "Which email do you have for me?" },
    { value: "done", label: "That's all" },
  );
}

// A stand-in for your website: two people, a sign-in that asks for no password, and one page. Yours
// already has all three. What matters is that the server knows who is signed in.

type Person = { id: string; name: string; email: string; plan: string };

const people: Person[] = [
  { id: "u-1042", name: "Ada Lovelace", email: "ada@example.com", plan: "Pro" },
  { id: "u-2077", name: "Grace Hopper", email: "grace@example.com", plan: "Starter" },
];

const sessions = new Map<string, Person>();

function sessionOf(req: Request): string | undefined {
  return /(?:^|;\s*)session=([0-9a-f]+)/.exec(req.headers.cookie ?? "")?.[1];
}

/** Whoever the request's session cookie belongs to, or undefined. */
function signedIn(req: Request): Person | undefined {
  return sessions.get(sessionOf(req) ?? "");
}

function html(text: string): string {
  return text.replace(/[&<>"']/g, (c) => `&#${c.charCodeAt(0)};`);
}

/** The one page. Signed in, it carries the chat; its session route is this server's own. */
function page(person: Person | undefined): string {
  const head = `<!doctype html>
<meta charset="utf-8">
<title>Relay chat example</title>
<h1>Relay chat example</h1>
`;
  if (!person) {
    const buttons = people.map((p) => `  <button name="person" value="${html(p.id)}">${html(p.name)}</button>\n`).join("");
    return `${head}<p>Sign in as one of this site's two people. The chat appears once you have.</p>
<form method="post" action="/sign-in">
${buttons}</form>
`;
  }
  return `${head}<p>Signed in as ${html(person.name)}.</p>
<form method="post" action="/sign-out"><button>Sign out</button></form>
<script src="https://cdn.veloquix.com/libraries/chatbot/latest/chatbot.js" async
        data-channel-id="${html(channelId)}"
        data-session-url="/chat/sessions"
        data-title="Relay chat example"
        data-greeting="Say hello to start."></script>
`;
}

const port = Number(process.env.PORT ?? 8080);
const app = express();

// BotRunner calls this for every turn of the conversation.
app.post("/botrunner", botRunnerExpress(bot, relayChat));

// The chat widget calls this, with the site's cookie, to start a chat or pick one back up. The server
// says who is signed in, and the relay opens the chat with Veloquix in that person's name.
app.post("/chat/sessions", express.json(), async (req: Request, res: Response) => {
  const person = signedIn(req);
  if (!person) {
    res.sendStatus(401);
    return;
  }
  const answer = await relay.openSession(req.body?.instanceId, {
    id: person.id,
    name: person.name,
    email: person.email,
    attributes: { plan: person.plan },
  });
  // The answer is the key to this person's chat, so nothing should keep a copy of it.
  res.set("Cache-Control", "no-store");
  res.status(answer.status).type(answer.contentType).send(answer.body);
});

// The rest is the stand-in website.
app.get("/", (req: Request, res: Response) => {
  res.type("html").send(page(signedIn(req)));
});

app.post("/sign-in", express.urlencoded({ extended: false }), (req: Request, res: Response) => {
  const person = people.find((p) => p.id === req.body?.person);
  if (person) {
    const session = randomBytes(32).toString("hex");
    sessions.set(session, person);
    // SameSite keeps other sites from posting to /chat/sessions with this cookie.
    res.cookie("session", session, { httpOnly: true, sameSite: "lax", path: "/" });
  }
  res.redirect(303, "/");
});

app.post("/sign-out", (req: Request, res: Response) => {
  sessions.delete(sessionOf(req) ?? "");
  res.clearCookie("session", { path: "/" });
  res.redirect(303, "/");
});

app.listen(port, () => console.log(`Listening on :${port}`));
