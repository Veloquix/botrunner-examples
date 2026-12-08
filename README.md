# BotRunner examples

Sample bots for the Veloquix BotRunner platform, one per language, built on the
[BotRunner SDK](https://code.veloquix.com/Veloquix/botrunner-sdk).

## Favorites

Every folder holds the same small phone bot, written the way that language would write it:

1. The caller is greeted and asked for their name.
2. A language model takes over and chats with them until it knows their favorite color and their
   favorite animal.
3. The bot reads the name, color and animal back, says goodbye, and hangs up.

It shows the three things most bots are made of: a scripted question (`Ask`), a stretch of
conversation handed to a language model (`LlmChat` with an expected outcome), and state kept
between turns (`Variables`). If the caller cannot be understood three times, or the model cannot
get an answer, the bot apologizes and ends the call.

| Language   | Folder              | Web server            |
|------------|---------------------|-----------------------|
| C#         | [`csharp/`](csharp) | ASP.NET Core          |
| TypeScript | [`npm/`](npm)       | Express               |
| Python     | [`python/`](python) | FastAPI               |
| Go         | [`go/`](go)         | `net/http`            |
| Java       | [`java/`](java)     | the JDK's HTTP server |

## Running one

Each bot reads the same settings from the environment and listens for BotRunner on
`POST /botrunner`:

| Variable                   | Meaning                                   |
|----------------------------|-------------------------------------------|
| `BOTRUNNER_ACCOUNT_ID`     | your Veloquix account id                  |
| `BOTRUNNER_APPLICATION_ID` | the bot's application id                  |
| `PORT`                     | the port to listen on (default `8080`)    |

Calls that do not come from BotRunner for that account and application are refused, so there is
nothing useful to send it by hand: expose the port over HTTPS, give Veloquix
`https://your-host/botrunner` as the bot's webhook, and call the bot's number.

```sh
# C#
cd csharp
dotnet nuget add source https://code.veloquix.com/api/packages/Veloquix/nuget/index.json --name veloquix   # once
ASPNETCORE_URLS=http://+:8080 dotnet run

# TypeScript
cd npm
npm install && npm run build && npm start

# Python
cd python
python -m venv .venv && .venv/bin/pip install -r requirements.txt
.venv/bin/python favorites.py

# Go
cd go
go env -w GOPROXY=https://code.veloquix.com/api/packages/Veloquix/go,https://proxy.golang.org,direct GONOSUMDB=code.veloquix.com   # once
go get code.veloquix.com/veloquix/botrunner-sdk/go@latest
go run .

# Java
cd java
mvn compile exec:java
```

## License

[MIT](LICENSE)
