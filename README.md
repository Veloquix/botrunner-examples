# BotRunner examples

Run a bot that answers incoming BotRunner events using the [BotRunner SDK](https://code.veloquix.com/Veloquix/botrunner-sdk).

| Language | Favorites | Relay chat |
| --- | --- | --- |
| C# | [Basic bot](csharp/basic/) | [Signed-in chat](csharp/relay-chat/) |
| TypeScript | [Basic bot](npm/basic/) | [Signed-in chat](npm/relay-chat/) |
| Python | [Basic bot](python/basic/) | [Signed-in chat](python/relay-chat/) |
| Go | [Basic bot](go/basic/) | [Signed-in chat](go/relay-chat/) |
| Java | [Basic bot](java/basic/) | [Signed-in chat](java/relay-chat/) |

## Running one

Start with Favorites, which asks for a name, favorite color, and favorite animal. Set `BOTRUNNER_ACCOUNT_ID` and `BOTRUNNER_APPLICATION_ID` to your Veloquix account ID and your bot's application ID. Run this with Node.js 20 or later.

```sh
cd npm/basic
npm install
npm run build
npm start
```

The server listens on port 8080 by default. Make `/botrunner` reachable over HTTPS and set `https://your-host/botrunner` as the app's webhook. Connect a channel and start a conversation through it. See [running the examples](Running.md) for the other languages and the prebuilt C# bot.

## Relay chat

Create a **Relay** chat channel for the same BotRunner app. Run the `relay-chat` example with the account and application IDs above and the [Relay settings](Running.md#relay-settings). Open the demo site, sign in as a sample user, then open the widget and say hello. The bot can answer questions about the user's plan and email using the identity supplied by the server.

The widget calls the demo site's `/chat/sessions` route to open a session, then sends and receives messages over a WebSocket to Veloquix. Use your own site's authentication when adapting the sample. See the [chatbot Relay guide](https://code.veloquix.com/Veloquix/chatbot/src/branch/trunk/Relay.md).

[MIT license](LICENSE)
